package gregtech.api.capability.impl;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.ILaserContainer;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class LaserContainerHandlerTest {

    private Capability<ILaserContainer> prevLaserCap;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void initCaps() {
        prevLaserCap = GregtechTileCapabilities.CAPABILITY_LASER;
        GregtechTileCapabilities.CAPABILITY_LASER = mock(Capability.class, CALLS_REAL_METHODS);
    }

    @AfterEach
    void restoreCaps() {
        GregtechTileCapabilities.CAPABILITY_LASER = prevLaserCap;
    }

    @Test
    void factoriesAndCapabilityExposeOnlyLaserCapability() {
        StubMte mte = new StubMte();
        LaserContainerHandler emitter = LaserContainerHandler.emitterContainer(mte, 1000L, 512L, 4L);
        LaserContainerHandler receiver = LaserContainerHandler.receiverContainer(mte, 1000L, 512L, 4L);

        assertSame(emitter, emitter.getCapability(GregtechTileCapabilities.CAPABILITY_LASER));
        assertNull(emitter.getCapability(GregtechTileCapabilities.CAPABILITY_WORKABLE));
        assertEquals(512L, emitter.getOutputVoltage());
        assertEquals(4L, receiver.getInputAmperage());
        assertTrue(emitter.toString().contains("LaserContainerHandler"));
    }

    @Test
    void updateSkipsUnloadedCrossChunkNeighborWithoutForceLoading() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        StubMte mte = new StubMte();
        BlockPos pos = new BlockPos(15, 64, 0);
        BlockPos crossChunkEast = pos.offset(EnumFacing.EAST);
        world.placeMte(pos, mte, true);
        world.forbidGetTileEntityInChunk(crossChunkEast);

        LaserContainerHandler emitter = LaserContainerHandler.emitterContainer(mte, 10_000L, 512L, 4L);
        emitter.setSideOutputCondition(side -> side == EnumFacing.EAST);
        emitter.setEnergyStored(4096L);
        emitter.update();

        assertEquals(4096L, emitter.getEnergyStored());
    }

    @Test
    void updateTransfersLaserEnergyAndClampsOverReturningReceiver() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        StubMte mte = new StubMte();
        BlockPos pos = new BlockPos(0, 64, 0);
        world.placeMte(pos, mte, true);
        ILaserContainer target = mock(ILaserContainer.class);
        when(target.inputsEnergy(EnumFacing.SOUTH)).thenReturn(true);
        when(target.acceptEnergyFromNetwork(EnumFacing.SOUTH, 512L, 2L)).thenReturn(5L);
        world.putTile(pos.offset(EnumFacing.NORTH),
                new LongDistanceTestWorld.CapTile<>(GregtechTileCapabilities.CAPABILITY_LASER, target), true);

        LaserContainerHandler emitter = LaserContainerHandler.emitterContainer(mte, 10_000L, 512L, 2L);
        emitter.setSideOutputCondition(side -> side == EnumFacing.NORTH);
        emitter.setEnergyStored(2048L);
        emitter.update();

        assertEquals(1024L, emitter.getEnergyStored());
    }

    private static final class StubMte extends MetaTileEntity {
        StubMte() { super(new ResourceLocation("gregtech", "test_laser_handler_mte")); }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity h) { return this; }
        @Override public Pair<TextureAtlasSprite, Integer> getParticleTexture() { return null; }
        @Override public void renderMetaTileEntity(CCRenderState r, Matrix4 t, IVertexOperation[] p) {}
        @Override protected boolean openGUIOnRightClick() { return false; }
    }
}
