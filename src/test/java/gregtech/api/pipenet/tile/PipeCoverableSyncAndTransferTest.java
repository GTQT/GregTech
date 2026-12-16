package gregtech.api.pipenet.tile;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.cover.Cover;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.pipenet.tile.PipeCoverableImplementationTest.DummyType;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

class PipeCoverableSyncAndTransferTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void transferDataCopiesCoverNbtAndServerUpdateTicksOnlyOnServer() {
        PipeCoverableImplementation src = new PipeCoverableImplementation(PipeCoverableImplementationTest.mockHolder(
                new QueuedUnloadTestWorld(true), BlockPos.ORIGIN, DummyType.HALF, new AtomicInteger(), new AtomicInteger()));
        PipeCoverableImplementation dst = new PipeCoverableImplementation(PipeCoverableImplementationTest.mockHolder(
                new QueuedUnloadTestWorld(false), BlockPos.ORIGIN, DummyType.HALF, new AtomicInteger(), new AtomicInteger()));

        AtomicInteger ticked = new AtomicInteger(), nbtVal = new AtomicInteger();
        Cover cloned = Mockito.mock(Cover.class, Mockito.withSettings().extraInterfaces(ITickable.class));
        doAnswer(inv -> { ticked.incrementAndGet(); return null; }).when((ITickable) cloned).update();
        doAnswer(inv -> { nbtVal.set(((NBTTagCompound) inv.getArgument(0)).getInteger("k")); return null; })
                .when(cloned).readFromNBT(any(NBTTagCompound.class));
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech:test_cov"),
                (d, v, s) -> cloned, ItemStack.EMPTY);
        Cover original = Mockito.mock(Cover.class);
        when(original.getDefinition()).thenReturn(def);
        doAnswer(inv -> { ((NBTTagCompound) inv.getArgument(0)).setInteger("k", 5); return null; })
                .when(original).writeToNBT(any(NBTTagCompound.class));

        src.addCover(EnumFacing.EAST, original);
        src.transferDataTo(dst);
        assertSame(cloned, dst.getCoverAtSide(EnumFacing.EAST));
        assertEquals(5, nbtVal.get());

        NBTTagCompound covNbt = new NBTTagCompound();
        src.writeToNBT(covNbt);
        assertTrue(covNbt.hasKey("Covers"));
        dst.update();
        src.update();
        assertEquals(1, ticked.get());
    }

    @Test
    void readCustomDataDispatchesCoverPacketsAndRemovesCoverWithRenderUpdate() {
        AtomicInteger renderUpdates = new AtomicInteger(), customReadId = new AtomicInteger();
        IPipeTile<DummyType, String> holder = PipeCoverableImplementationTest.mockHolder(
                new QueuedUnloadTestWorld(true), BlockPos.ORIGIN, DummyType.HALF, new AtomicInteger(), new AtomicInteger());
        doAnswer(inv -> { renderUpdates.incrementAndGet(); return null; }).when(holder).scheduleChunkForRenderUpdate();
        PipeCoverableImplementation impl = new PipeCoverableImplementation(holder);
        Cover cover = Mockito.mock(Cover.class);
        doAnswer(inv -> { customReadId.set(inv.getArgument(0)); return null; })
                .when(cover).readCustomData(eq(77), any(PacketBuffer.class));
        impl.addCover(EnumFacing.EAST, cover);

        PacketBuffer updateBuf = new PacketBuffer(Unpooled.buffer());
        updateBuf.writeByte(EnumFacing.EAST.getIndex());
        updateBuf.writeVarInt(77);
        impl.readCustomData(GregtechDataCodes.UPDATE_COVER_DATA_PIPE, updateBuf);
        assertEquals(77, customReadId.get());

        PacketBuffer missingBuf = new PacketBuffer(Unpooled.buffer());
        missingBuf.writeByte(EnumFacing.WEST.getIndex());
        missingBuf.writeVarInt(99);
        impl.readCustomData(GregtechDataCodes.UPDATE_COVER_DATA_PIPE, missingBuf);

        PacketBuffer removeBuf = new PacketBuffer(Unpooled.buffer());
        removeBuf.writeByte(EnumFacing.EAST.getIndex());
        impl.readCustomData(GregtechDataCodes.COVER_REMOVED_PIPE, removeBuf);
        assertNull(impl.getCoverAtSide(EnumFacing.EAST));
        assertEquals(1, renderUpdates.get());
    }
}
