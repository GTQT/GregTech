package gregtech.api.pipenet.tile;

import gregtech.api.cover.Cover;
import gregtech.api.pipenet.block.IPipeType;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

class PipeCoverableImplementationTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    @SuppressWarnings("unchecked")
    void holderDelegationPlateThicknessAndValidityWork() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld(true);
        BlockPos pos = new BlockPos(2, 3, 4);
        TileEntity here = new TileEntity() {}, east = new TileEntity() {};
        world.putTile(pos, here);
        world.putTile(pos.east(), east);
        AtomicInteger dirty = new AtomicInteger(), updates = new AtomicInteger();
        IPipeTile<DummyType, String> holder = mockHolder(world, pos, DummyType.NARROW, dirty, updates);
        when(holder.getNeighbor(EnumFacing.EAST)).thenReturn(east);
        when(holder.getTickTimer()).thenReturn(99L);
        when(holder.isValidTile()).thenReturn(true, false);
        when(holder.canPlaceCoverOnSide(EnumFacing.UP)).thenReturn(true);
        Capability<String> cap = Mockito.mock(Capability.class);
        when(holder.getCapabilityInternal(cap, EnumFacing.UP)).thenReturn("ok");

        PipeCoverableImplementation impl = new PipeCoverableImplementation(holder);
        assertEquals(0.0625, impl.getCoverPlateThickness(), 1e-6);
        assertFalse(impl.shouldRenderCoverBackSides() || impl.canPlaceCoverOnSide(EnumFacing.DOWN));
        assertTrue(impl.canPlaceCoverOnSide(EnumFacing.UP) && impl.acceptsCovers() && !impl.hasAnyCover());
        assertSame(here, impl.getTileEntityHere());
        assertSame(east, impl.getNeighbor(EnumFacing.EAST));
        assertEquals(99L, impl.getOffsetTimer());
        assertTrue(impl.isValid());
        assertFalse(impl.isValid());
        assertEquals("ok", impl.getCapability(cap, EnumFacing.UP));
        impl.markDirty();
        impl.notifyBlockUpdate();
        assertEquals(1, dirty.get());
        assertEquals(1, updates.get());
    }

    @Test
    void addRemoveAndTickingHandoffDropCoverNotifyAndDisconnectConditionally() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld(true);
        AtomicInteger dirty = new AtomicInteger(), updates = new AtomicInteger(), disconnects = new AtomicInteger();
        IPipeTile<DummyType, String> nonTick = mockHolder(world, BlockPos.ORIGIN, DummyType.HALF, dirty, updates);
        IPipeTile<DummyType, String> tick = mockHolder(world, BlockPos.ORIGIN, DummyType.HALF, dirty, updates);
        PipeCoverableImplementation tickImpl = new PipeCoverableImplementation(tick);
        when(nonTick.setSupportsTicking()).thenReturn(tick);
        when(tick.supportsTicking()).thenReturn(true);
        when(tick.getCoverableImplementation()).thenReturn(tickImpl);
        doAnswer(inv -> { disconnects.incrementAndGet(); return null; })
                .when(tick).setConnection(any(EnumFacing.class), eq(false), eq(false));

        AtomicBoolean removed = new AtomicBoolean();
        Cover autoCover = Mockito.mock(Cover.class, Mockito.withSettings().extraInterfaces(ITickable.class));
        when(autoCover.getDrops()).thenReturn(Collections.emptyList());
        when(autoCover.shouldAutoConnectToPipes()).thenReturn(true);
        doAnswer(inv -> { removed.set(true); return null; }).when(autoCover).onRemoval();
        Cover manualCover = Mockito.mock(Cover.class);
        when(manualCover.getDrops()).thenReturn(Collections.emptyList());

        new PipeCoverableImplementation(nonTick).addCover(EnumFacing.NORTH, autoCover);
        tickImpl.addCover(EnumFacing.SOUTH, manualCover);
        tickImpl.removeCover(EnumFacing.EAST);
        tickImpl.removeCover(EnumFacing.NORTH);
        tickImpl.removeCover(EnumFacing.SOUTH);
        assertTrue(removed.get() && disconnects.get() == 1);
        assertEquals(4, dirty.get());
        assertEquals(4, updates.get());
        assertNull(tickImpl.getCoverAtSide(EnumFacing.NORTH));
    }

    @Test
    void redstoneInputSignalsOutputMaxAndSixCoverCapacityWork() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld(true);
        BlockPos pos = new BlockPos(8, 4, 8);
        world.putState(pos.east(), Blocks.REDSTONE_BLOCK.getDefaultState());
        PipeCoverableImplementation impl = new PipeCoverableImplementation(
                mockHolder(world, pos, DummyType.HALF, new AtomicInteger(), new AtomicInteger()));
        AtomicInteger notifiedSignal = new AtomicInteger();

        for (EnumFacing side : EnumFacing.VALUES) {
            Cover cover = Mockito.mock(Cover.class);
            when(cover.canConnectRedstone()).thenReturn(side == EnumFacing.DOWN);
            when(cover.getRedstoneSignalOutput()).thenReturn(side == EnumFacing.WEST ? 13 : side.getIndex());
            if (side == EnumFacing.EAST) {
                doAnswer(inv -> { notifiedSignal.set(inv.getArgument(0)); return null; })
                        .when(cover).onRedstoneInputSignalChange(anyInt());
            }
            impl.addCover(side, cover);
        }
        impl.updateInputRedstoneSignals();
        assertEquals(15, notifiedSignal.get());
        assertEquals(0, impl.getInputRedstoneSignal(EnumFacing.EAST, false));
        assertEquals(15, impl.getInputRedstoneSignal(EnumFacing.EAST, true));
        assertFalse(impl.acceptsCovers());
        assertTrue(impl.canConnectRedstone(null));
        assertEquals(13, impl.getOutputRedstoneSignal(null));
        assertEquals(13, impl.getOutputRedstoneSignal(EnumFacing.WEST));
    }

    @SuppressWarnings("unchecked")
    static IPipeTile<DummyType, String> mockHolder(QueuedUnloadTestWorld world, BlockPos pos, DummyType type,
                                                   AtomicInteger dirty, AtomicInteger updates) {
        IPipeTile<DummyType, String> holder = Mockito.mock(IPipeTile.class);
        when(holder.getPipeWorld()).thenReturn(world);
        when(holder.getPipePos()).thenReturn(pos);
        when(holder.getPipeType()).thenReturn(type);
        doAnswer(inv -> { dirty.incrementAndGet(); return null; }).when(holder).markAsDirty();
        doAnswer(inv -> { updates.incrementAndGet(); return null; }).when(holder).notifyBlockUpdate();
        return holder;
    }

    enum DummyType implements IPipeType<String> {
        HALF(0.5F), NARROW(0.875F);
        private final float t;
        DummyType(float t) { this.t = t; }
        @Override public String getName() { return name(); }
        @Override public float getThickness() { return t; }
        @Override public String modifyProperties(String b) { return b; }
        @Override public boolean isPaintable() { return false; }
    }
}
