package gregtech.api.metatileentity;

import gregtech.api.GregTechAPI;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.metatileentity.multiblock.MultiblockWorldData;
import gregtech.api.pattern.casing.DeclarativePatternBuilder;
import gregtech.api.pattern.element.Elements;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.sound.ISoundManager;
import gregtech.api.util.world.DummySaveHandler;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityRotorHolder;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.WorldInfo;

import it.unimi.dsi.fastutil.longs.LongSets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

@ExtendWith(HeadlessMteTestExtension.class)
class MetaTileEntityHolderReplacementTest {

    @Test
    void replacesTheClientMachineAndStopsItsSound() {
        ReplacementWorld world = new ReplacementWorld(true);
        TrackingMachine previous = new TrackingMachine();
        TrackingMachine replacement = new TrackingMachine();
        MetaTileEntityHolder holder = world.place(BlockPos.ORIGIN, previous);
        ISoundManager previousSoundManager = GregTechAPI.soundManager;
        ISoundManager soundManager = mock(ISoundManager.class);
        try {
            GregTechAPI.soundManager = soundManager;
            holder.setRawMetaTileEntity(previous);
            assertTrue(previous.isValid());

            holder.setRawMetaTileEntity(replacement);

            verify(soundManager).stopTileSound(BlockPos.ORIGIN);
            assertSame(holder, previous.holderAtInvalidation);
            assertFalse(previous.removed);
            assertFalse(previous.isValid());
            assertNull(previous.getHolder());
            assertTrue(replacement.isValid());
        } finally {
            GregTechAPI.soundManager = previousSoundManager;
        }
    }

    @Test
    void formedReplacementReleasesTheNonShareablePart() {
        ReplacementWorld world = new ReplacementWorld(false);
        MetaTileEntityRotorHolder part = new MetaTileEntityRotorHolder(
                new ResourceLocation("gregtech", "replacement_test_part"), 0);
        TestController previous = new TestController(part);
        TestController replacement = new TestController(part);
        BlockPos controllerPos = new BlockPos(0, 64, 0);
        world.place(controllerPos.up(), part);
        MetaTileEntityHolder holder = world.place(controllerPos, previous);
        MultiblockWorldData worldData = MultiblockWorldData.get(world);
        try {
            previous.checkStructurePattern();
            assertTrue(previous.isStructureFormed());
            assertSame(previous, part.getController());
            worldData.registerMultiblock(previous, LongSets.singleton(controllerPos.up().toLong()));
            assertTrue(worldData.isRegistered(previous));

            holder.setRawMetaTileEntity(replacement);
            assertFalse(previous.isStructureFormed());
            assertFalse(previous.isValid());
            assertFalse(worldData.isRegistered(previous));
            assertTrue(previous.getMultiblockParts().isEmpty());
            assertNull(part.getController());
            replacement.checkStructurePattern();
            assertTrue(replacement.isStructureFormed());
            assertSame(replacement, part.getController());
        } finally {
            MultiblockWorldData.remove(world);
        }
    }

    private static final class TrackingMachine extends MetaTileEntity {

        private IGregTechTileEntity holderAtInvalidation;
        private boolean removed;

        private TrackingMachine() {
            super(new ResourceLocation("gregtech", "replacement_test_machine"));
        }

        @Override
        public MetaTileEntity createMetaTileEntity(IGregTechTileEntity holder) {
            return new TrackingMachine();
        }

        @Override
        public void invalidate() {
            holderAtInvalidation = getHolder();
            super.invalidate();
        }

        @Override
        public void onRemoval() {
            removed = true;
        }
    }

    private static final class TestController extends MultiblockControllerBase {

        private final MetaTileEntityRotorHolder part;

        private TestController(MetaTileEntityRotorHolder part) {
            super(new ResourceLocation("gregtech", "replacement_test_controller"));
            this.part = part;
        }

        @Override
        public MetaTileEntity createMetaTileEntity(IGregTechTileEntity holder) {
            return new TestController(part);
        }

        @Override
        protected void updateFormedValid() {}

        @Override
        protected StructureDefinition<?> createStructureDefinition() {
            return DeclarativePatternBuilder.start()
                    .aisle("S", "P")
                    .self('S', TestController.class)
                    .where('P', Elements.metaTileEntities(part))
                    .buildStructureDefinition();
        }
    }

    private static final class ReplacementWorld extends World {

        private final Map<BlockPos, TileEntity> tiles = new HashMap<>();

        private ReplacementWorld(boolean remote) {
            super(new DummySaveHandler(),
                    new WorldInfo(new WorldSettings(0L, GameType.SURVIVAL, false, false, WorldType.DEFAULT), "replacement"),
                    new WorldProviderSurface(), new Profiler(), remote);
        }

        private MetaTileEntityHolder place(BlockPos pos, MetaTileEntity machine) {
            MetaTileEntityHolder holder = new MetaTileEntityHolder();
            holder.setWorld(this);
            holder.setPos(pos);
            holder.setRawMetaTileEntity(machine);
            tiles.put(pos, holder);
            return holder;
        }

        @Override
        public TileEntity getTileEntity(BlockPos pos) {
            return tiles.get(pos);
        }

        @Override
        public IBlockState getBlockState(BlockPos pos) {
            return Blocks.STONE.getDefaultState();
        }

        @Override
        protected IChunkProvider createChunkProvider() {
            throw new UnsupportedOperationException();
        }

        @Override
        protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) {
            return true;
        }
    }
}
