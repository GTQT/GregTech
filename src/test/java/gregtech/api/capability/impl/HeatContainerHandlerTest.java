package gregtech.api.capability.impl;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IHeatable;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.common.pipelike.heat.net.HeatNet;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import net.minecraftforge.common.capabilities.Capability;
import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class HeatContainerHandlerTest {

    private Capability<IHeatable> prevHeatCap;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void initCaps() {
        prevHeatCap = GregtechCapabilities.CAPABILITY_HEAT_CONTAINER;
        GregtechCapabilities.CAPABILITY_HEAT_CONTAINER = mock(Capability.class, CALLS_REAL_METHODS);
    }

    @AfterEach
    void restoreCaps() {
        GregtechCapabilities.CAPABILITY_HEAT_CONTAINER = prevHeatCap;
    }

    @Test
    void factoriesCapabilityAndNbtRoundTripClampInvalidValues() {
        StubMte mte = new StubMte();
        HeatContainerHandler receiver = HeatContainerHandler.receiverContainer(mte, 1000L, 800, 100L);
        assertEquals("HeatContainerHandler", receiver.getName());
        assertSame(receiver, receiver.getCapability(GregtechCapabilities.CAPABILITY_HEAT_CONTAINER));
        assertNull(receiver.getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER));
        assertTrue(receiver.canAcceptHeat());
        assertFalse(receiver.canOutputHeat());

        NBTTagCompound corrupt = new NBTTagCompound();
        corrupt.setLong("MaxHeatCapacity", -10L);
        corrupt.setLong("HeatStored", 500L);
        corrupt.setInteger("MaxTemperature", 900);
        corrupt.setInteger("Temperature", 50);
        receiver.deserializeNBT(corrupt);
        assertEquals(0L, receiver.getHeatCapacity());
        assertEquals(0L, receiver.getHeatStored());
        assertEquals(HeatContainerHandler.AMBIENT_TEMPERATURE, receiver.getTemperature());
        assertEquals(900, receiver.getMaxTemperature());
    }

    @Test
    void changeHeatSaturatesWithoutWrappingAndTransferMixesTemperature() {
        StubMte mte = new StubMte();
        HeatContainerHandler handler = HeatContainerHandler.receiverContainer(mte, 1000L, 2000, 500L);
        handler.setHeatStored(400L);
        handler.setTemperature(300);

        assertEquals(500L, handler.transferHeat(800L, 700));
        assertEquals(900L, handler.getHeatStored());
        assertEquals(900L, handler.getHeatCanBeExtracted());
        assertEquals(522, handler.getTemperature());
        assertEquals(0L, handler.transferHeat(500L, 700));
        assertEquals(100L, handler.changeHeat(Long.MAX_VALUE));
        assertEquals(1000L, handler.getHeatStored());
        assertFalse(handler.canAcceptHeat());
        assertEquals(1000L, handler.getHeatCapacity());
        assertEquals(-1000L, handler.changeHeat(Long.MIN_VALUE));
        assertEquals(0L, handler.getHeatStored());
        assertFalse(handler.canOutputHeat());
        assertEquals(1000L, handler.getHeatCanBeInserted());
        assertEquals(0L, handler.getHeatCanBeExtracted());
    }

    @Test
    void temperaturesClampAndOverheatedTransfersAreRejectedWithoutExplosions() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        StubMte mte = new StubMte();
        world.placeMte(new BlockPos(0, 64, 0), mte, true);
        HeatContainerHandler lowCap = HeatContainerHandler.receiverContainer(mte, 1000L, 200, 100L);
        assertEquals(293, lowCap.getMaxTemperature());
        assertEquals(1L, lowCap.transferHeat(1L, 293));
        HeatContainerHandler handler = HeatContainerHandler.receiverContainer(mte, 1000L, 1000, 100L);
        handler.setTemperature(100);
        assertEquals(293, handler.getTemperature());
        handler.setTemperature(1150);
        assertEquals(1000, handler.getTemperature());
        handler.setTemperature(1200);
        assertEquals(1000, handler.getTemperature());
        assertEquals(0, mte.explosions);
        handler.setMaxTemperature(999);
        assertEquals(999, handler.getTemperature());
        handler.setMaxTemperature(500);
        assertEquals(500, handler.getTemperature());
        assertEquals(0, mte.explosions);
        assertEquals(0L, handler.transferHeat(1L, 501));
        assertEquals(501, handler.getLastOverheatAttemptTemperature());
        assertEquals(0L, handler.getHeatStored());
        assertEquals(100L, handler.transferHeat(100L, 500));
        assertEquals(0, mte.explosions);
        assertTrue(mte.dirtyCalls >= 1);
    }

    @Test
    void updatePushesHeatToNeighborAndRespectsSideConditions() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        StubMte mte = new StubMte();
        BlockPos pos = new BlockPos(0, 64, 0);
        world.placeMte(pos, mte, true);
        IHeatable neighbor = mock(IHeatable.class);
        when(neighbor.canAcceptHeat()).thenReturn(true);
        when(neighbor.transferHeat(80L, 600)).thenReturn(60L);
        world.putTile(pos.offset(EnumFacing.NORTH),
                new LongDistanceTestWorld.CapTile<>(GregtechCapabilities.CAPABILITY_HEAT_CONTAINER, neighbor), true);
        HeatContainerHandler emitter = HeatContainerHandler.emitterContainer(mte, 500L, 1000, 80L);
        emitter.setSideOutputCondition(side -> side == EnumFacing.NORTH);
        emitter.setSideInputCondition(side -> side == EnumFacing.SOUTH);
        emitter.setHeatStored(100L);
        emitter.setTemperature(600);
        mte.timer = 1L;
        emitter.update();
        HeatNet.settleWorld(world);
        assertEquals(40L, emitter.getHeatStored());
        assertEquals(0L, emitter.getOutputPerSec());
        mte.timer = 20L;
        emitter.update();
        assertEquals(100L, emitter.getInputPerSec());
        assertEquals(60L, emitter.getOutputPerSec());
        assertFalse(emitter.canAcceptHeat(EnumFacing.NORTH));
        assertTrue(emitter.canOutputHeat(EnumFacing.NORTH));
        assertFalse(emitter.canOutputHeat(EnumFacing.SOUTH));
        assertTrue(emitter.toString().contains("HeatContainerHandler"));
    }

    @Test
    void directRejectionWarnsBothEndsWithoutBlockingCoolerHeatOrRefreshingOldWarnings() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        world.getWorldInfo().setWorldTotalTime(10L);
        StubMte mte = new StubMte();
        BlockPos pos = new BlockPos(4, 64, 4);
        world.placeMte(pos, mte, true);
        HeatContainerHandler source = HeatContainerHandler.emitterContainer(mte, 100, 873, 80);
        HeatContainerHandler sink = HeatContainerHandler.receiverContainer(new StubMte(), 100, 673, 80);
        world.putTile(pos.up(), new LongDistanceTestWorld.CapTile<>(GregtechCapabilities.CAPABILITY_HEAT_CONTAINER,
                sink), true);
        source.setHeatStored(80);
        source.setTemperature(873);
        source.update();
        HeatNet.settleWorld(world);
        assertEquals(80L, source.getHeatStored());
        assertTrue(source.getOverheatWarning().isOutput());
        assertEquals(673, source.getOverheatWarning().getLimitTemperature());
        assertEquals(873, sink.getOverheatWarning().getSourceTemperature());
        assertTrue(sink.getOverheatWarning().isActive(0));
        world.getWorldInfo().setWorldTotalTime(11L);
        source.setTemperature(473);
        source.update();
        HeatNet.settleWorld(world);
        assertEquals(80L, sink.getHeatStored());
        assertTrue(source.getOverheatWarning().isActive(49));
        assertFalse(source.getOverheatWarning().isActive(50));
    }

    private static final class StubMte extends MetaTileEntity {
        int explosions, dirtyCalls;
        long timer = 1L;
        StubMte() { super(new ResourceLocation("gregtech", "test_heat_handler_mte")); }
        @Override public void markDirty() { dirtyCalls++; }
        @Override public long getOffsetTimer() { return timer; }
        @Override public void doExplosion(float power) { explosions++; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity h) { return this; }
        @Override public Pair<TextureAtlasSprite, Integer> getParticleTexture() { return null; }
        @Override public void renderMetaTileEntity(CCRenderState r, Matrix4 t, IVertexOperation[] p) {}
        @Override protected boolean openGUIOnRightClick() { return false; }
    }
}
