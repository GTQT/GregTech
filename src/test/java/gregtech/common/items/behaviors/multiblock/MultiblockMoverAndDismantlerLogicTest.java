package gregtech.common.items.behaviors.multiblock;

import gregtech.api.metatileentity.multiblock.MultiblockDismantler;
import gregtech.common.items.behaviors.multiblock.mover.MoverSessionManager;
import gregtech.common.items.behaviors.multiblock.mover.MoverTransform;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MultiblockMoverAndDismantlerLogicTest {

    @Test
    void prepareRemovalOrder_excludesControllerAndCopiesMutablePositions() {
        BlockPos controller = new BlockPos(10, 64, 10);
        BlockPos casingA = new BlockPos(11, 64, 10);
        BlockPos.MutableBlockPos mutableCasingB = new BlockPos.MutableBlockPos(10, 65, 10);
        Set<BlockPos> raw = new LinkedHashSet<>(Arrays.asList(controller, casingA, mutableCasingB));

        List<BlockPos> order = MultiblockDismantler.prepareRemovalOrder(raw, controller);
        mutableCasingB.setPos(99, 99, 99);

        assertEquals(Arrays.asList(casingA, new BlockPos(10, 65, 10)), order);
    }

    @Test
    void prepareRemovalOrder_returnsEmptyWhenOnlyControllerPresent() {
        BlockPos controller = new BlockPos(1, 2, 3);
        Set<BlockPos> onlyController = Collections.singleton(controller);

        assertTrue(MultiblockDismantler.prepareRemovalOrder(onlyController, controller).isEmpty());
        assertTrue(MultiblockDismantler.prepareRemovalOrder(Collections.emptySet(), controller).isEmpty());
    }

    @Test
    void isWithinWorldHeight_checksInclusiveLowerAndExclusiveUpperBound() {
        assertFalse(MoverTransform.isWithinWorldHeight(-1, 256));
        assertTrue(MoverTransform.isWithinWorldHeight(0, 256));
        assertTrue(MoverTransform.isWithinWorldHeight(255, 256));
        assertFalse(MoverTransform.isWithinWorldHeight(256, 256));
    }

    @Test
    void bindingTag_roundTripsLegacySessionSchemaAndPreservesOtherTags() {
        UUID sessionId = UUID.randomUUID();
        BlockPos controller = new BlockPos(-12, 70, 34);
        NBTTagCompound root = new NBTTagCompound();
        root.setInteger("KeepMe", 42);

        MoverSessionManager.writeBindingTag(root, sessionId, -1, controller);
        assertEquals(sessionId, MoverSessionManager.readBoundSessionId(root));

        NBTTagCompound sessionTag = root.getCompoundTag(MultiblockToolNbt.SESSION);
        assertEquals(-1, sessionTag.getInteger("Dimension"));
        assertEquals(controller, BlockPos.fromLong(sessionTag.getLong("Controller")));

        assertFalse(MoverSessionManager.clearBindingTag(root));
        assertNull(MoverSessionManager.readBoundSessionId(root));
        assertEquals(42, root.getInteger("KeepMe"));
    }

    @Test
    void bindingTag_clearReportsEmptyRootWhenSessionWasOnlyKey() {
        NBTTagCompound root = new NBTTagCompound();
        MoverSessionManager.writeBindingTag(root, UUID.randomUUID(), 0, BlockPos.ORIGIN);

        assertTrue(MoverSessionManager.clearBindingTag(root));
        assertTrue(root.isEmpty());
    }

    @Test
    void toolMode_cyclesOrderAndPreservesLegacyMetadataDefault() {
        assertEquals(MultiblockToolMode.REMOVE, MultiblockToolMode.PROJECT.next());
        assertEquals(MultiblockToolMode.MOVE, MultiblockToolMode.REMOVE.next());
        assertEquals(MultiblockToolMode.PROJECT, MultiblockToolMode.MOVE.next());

        assertEquals(MultiblockToolMode.REMOVE, MultiblockToolMode.defaultForMetadata(1005));
        assertEquals(MultiblockToolMode.PROJECT, MultiblockToolMode.defaultForMetadata(1008));
    }
}
