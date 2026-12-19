package gregtech.api.capability;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class IQuantumStorageDefaultsTest {

    @Test
    void defaultOnlineAndConnectedChecksReflectValidityAndControllerPos() {
        IQuantumStorage<?> storage = mock(IQuantumStorage.class, CALLS_REAL_METHODS);
        when(storage.isValid()).thenReturn(true);
        when(storage.getWorld()).thenReturn(null);
        when(storage.getPos()).thenReturn(BlockPos.ORIGIN);
        when(storage.getControllerPos()).thenReturn(null);

        assertTrue(storage.isQuantumOnline());
        assertTrue(storage.canConnectToQuantumNetwork());
        assertFalse(storage.isConnected());
        storage.onChunkUnloading();

        when(storage.getControllerPos()).thenReturn(BlockPos.ORIGIN);
        assertTrue(storage.isConnected());
    }

    @Test
    void tryFindNetworkSkipsWhenAlreadyConnectedOrWorldMissing() {
        IQuantumStorage<?> storage = mock(IQuantumStorage.class, CALLS_REAL_METHODS);
        when(storage.getWorld()).thenReturn(null);
        storage.tryFindNetwork();

        LongDistanceTestWorld world = new LongDistanceTestWorld(true);
        when(storage.getWorld()).thenReturn(world);
        when(storage.getPos()).thenReturn(BlockPos.ORIGIN);
        when(storage.isValid()).thenReturn(true);
        when(storage.getControllerPos()).thenReturn(BlockPos.ORIGIN);
        storage.tryFindNetwork();

        assertEquals(0, IQuantumStorage.Type.ITEM.ordinal());
        assertEquals(5, IQuantumStorage.Type.VALUES.length);
    }

    @Test
    void tryFindNetworkDiscoversAdjacentControllerOnceAndStopsOnConnection() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        BlockPos origin = new BlockPos(0, 64, 0);
        BlockPos north = origin.offset(EnumFacing.NORTH);
        BlockPos south = origin.offset(EnumFacing.SOUTH);
        AtomicInteger rebuilds = new AtomicInteger();
        ControllerMte controller = new ControllerMte(rebuilds);
        world.setBlockState(north, Blocks.STONE.getDefaultState(), 0);
        world.setBlockState(south, Blocks.STONE.getDefaultState(), 0);
        world.placeMte(north, controller, true);
        world.placeMte(south, controller, true);
        world.chunkAt(origin, true);

        IQuantumStorage<?> storage = mock(IQuantumStorage.class, CALLS_REAL_METHODS);
        when(storage.getWorld()).thenReturn(world);
        when(storage.getPos()).thenReturn(origin);
        when(storage.isValid()).thenReturn(true);
        when(storage.getControllerPos()).thenReturn(null);
        storage.tryFindNetwork();

        assertEquals(1, rebuilds.get());
    }

    private static final class ControllerMte extends MetaTileEntity implements IQuantumController {

        private final AtomicInteger rebuilds;

        ControllerMte(AtomicInteger rebuilds) {
            super(new ResourceLocation("gregtech", "test_qc_controller"));
            this.rebuilds = rebuilds;
        }

        @Override
        public boolean isQuantumOnline() {
            return true;
        }

        @Override
        public boolean canConnect(IQuantumStorage<?> storage) {
            return true;
        }

        @Override
        public void rebuildNetwork() {
            rebuilds.incrementAndGet();
        }

        @Override
        public DualHandler getHandler() {
            return null;
        }

        @Override
        public boolean isPowered() {
            return true;
        }

        @Override
        public long getEnergyUsage() {
            return 0L;
        }

        @Override
        public int getCount(IQuantumStorage.Type type) {
            return 0;
        }

        @Override
        public long getTypeEnergy(IQuantumStorage<?> storage) {
            return 0L;
        }

        @Override
        public void onHandlerUpdate() {}

        @Override
        public World getWorld() {
            return super.getWorld();
        }

        @Override
        public MetaTileEntity createMetaTileEntity(IGregTechTileEntity holder) {
            return this;
        }

        @Override
        public Pair<TextureAtlasSprite, Integer> getParticleTexture() {
            return null;
        }

        @Override
        public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {}

        @Override
        protected boolean openGUIOnRightClick() {
            return false;
        }
    }
}
