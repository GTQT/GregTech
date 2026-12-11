package gregtech.api.metatileentity.multiblock;

import net.minecraft.network.PacketBuffer;

import com.cleanroommc.modularui.value.sync.IntSyncValue;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MultiblockSyncAuthorityTest {

    @Test
    void multiMapValidatorAcceptsOnlyInBoundsIndices() {
        assertFalse(MultiMapMultiblockController.isValidRecipeMapIndex(-1, 3));
        assertFalse(MultiMapMultiblockController.isValidRecipeMapIndex(Integer.MIN_VALUE, 3));
        assertTrue(MultiMapMultiblockController.isValidRecipeMapIndex(0, 3));
        assertTrue(MultiMapMultiblockController.isValidRecipeMapIndex(2, 3));
        assertFalse(MultiMapMultiblockController.isValidRecipeMapIndex(3, 3));
        assertFalse(MultiMapMultiblockController.isValidRecipeMapIndex(99, 3));
        assertFalse(MultiMapMultiblockController.isValidRecipeMapIndex(0, 0));
    }

    @Test
    void multiMapClampFallsBackToZeroOnOutOfBoundsOrEmptyMaps() {
        assertEquals(0, MultiMapMultiblockController.clampRecipeMapIndex(-5, 4));
        assertEquals(0, MultiMapMultiblockController.clampRecipeMapIndex(0, 4));
        assertEquals(3, MultiMapMultiblockController.clampRecipeMapIndex(3, 4));
        assertEquals(0, MultiMapMultiblockController.clampRecipeMapIndex(4, 4));
        assertEquals(0, MultiMapMultiblockController.clampRecipeMapIndex(Integer.MAX_VALUE, 4));
        assertEquals(0, MultiMapMultiblockController.clampRecipeMapIndex(2, 0));
    }

    @Test
    void multiMapSwitchGuardBlocksActiveWorkableZeroDeltaAndResyncsRejectedC2S() throws IOException {
        assertTrue(MultiMapMultiblockController.canSwitchRecipeMapIndex(1, 0, 3, false));
        assertFalse(MultiMapMultiblockController.canSwitchRecipeMapIndex(0, 0, 3, false));
        assertFalse(MultiMapMultiblockController.canSwitchRecipeMapIndex(1, 0, 3, true));
        assertFalse(MultiMapMultiblockController.canSwitchRecipeMapIndex(3, 0, 3, false));

        AtomicInteger authoritativeIndex = new AtomicInteger(0);
        AtomicInteger sideEffects = new AtomicInteger(0);
        IntSyncValue serverSync = new IntSyncValue(authoritativeIndex::get, requested -> {
            if (MultiMapMultiblockController.canSwitchRecipeMapIndex(requested, authoritativeIndex.get(), 3, true)) {
                authoritativeIndex.set(requested);
                sideEffects.incrementAndGet();
            }
        });
        PacketBuffer forgedSwitch = new PacketBuffer(Unpooled.buffer());
        forgedSwitch.writeVarInt(2);
        serverSync.readOnServer(0, forgedSwitch);

        assertEquals(0, authoritativeIndex.get());
        assertEquals(0, sideEffects.get());
        assertTrue(serverSync.updateCacheFromSource(false));
        assertEquals(0, serverSync.getIntValue());
    }
}
