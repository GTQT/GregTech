package gregtech.common.metatileentities.storage;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.util.TaskScheduler;
import gregtech.api.util.world.DummyChunkProvider;
import gregtech.api.util.world.DummySaveHandler;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityEnergyHatch;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import org.mockito.Mockito;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

final class QuantumStorageTestHarness {

    private QuantumStorageTestHarness() {}

    static MetaTileEntityQuantumStorageController newController() {
        return new MetaTileEntityQuantumStorageController(new ResourceLocation("gregtech", "test_quantum_controller"));
    }
    static MetaTileEntityQuantumChest newChest() {
        return new MetaTileEntityQuantumChest(new ResourceLocation("gregtech", "test_quantum_chest"), 1, 100_000L);
    }
    static MetaTileEntityQuantumTank newTank() {
        return new MetaTileEntityQuantumTank(new ResourceLocation("gregtech", "test_quantum_tank"), 1, 100_000);
    }
    static MetaTileEntityQuantumMultiTank newMultiTank() {
        return new MetaTileEntityQuantumMultiTank(new ResourceLocation("gregtech", "test_quantum_multi_tank"), 1, 100_000);
    }
    static MetaTileEntityQuantumProxy newProxy() {
        return new MetaTileEntityQuantumProxy(new ResourceLocation("gregtech", "test_quantum_proxy"));
    }
    static MetaTileEntityQuantumExtender newExtender() {
        return new MetaTileEntityQuantumExtender(new ResourceLocation("gregtech", "test_quantum_extender"));
    }

    static MetaTileEntityEnergyHatch newEnergyHatch(long initialEu) {
        MetaTileEntityEnergyHatch hatch = new MetaTileEntityEnergyHatch(
                new ResourceLocation("gregtech", "test_energy_hatch"), 1, 2, false);
        hatch.getEnergyContainer().setEnergyStored(initialEu);
        return hatch;
    }

    static final class TestHolder extends MetaTileEntityHolder {
        private long timer;
        void setTimer(long timer) { this.timer = timer; }
        @Override public long getOffsetTimer() { return timer; }
        void replace(MetaTileEntity next) { setRawMetaTileEntity(next); }
    }

    static final class QuantumTestWorld extends World implements AutoCloseable {

        private final Map<BlockPos, TileEntity> tiles = new HashMap<>();
        private final Map<BlockPos, IBlockState> states = new HashMap<>();
        private final Set<Long> loadedChunks = new HashSet<>();
        private final Capability<IItemHandler> prevItemCap;
        private final Capability<IFluidHandler> prevFluidCap;
        private final Capability<IEnergyContainer> prevEnergyCap;
        private boolean capsInstalled;
        int getTileEntityCalls;
        boolean failOnUnloadedAccess;
        private final Map<BlockPos, Integer> dirtyCounts = new HashMap<>();

        @SuppressWarnings("unchecked")
        QuantumTestWorld() {
            super(new DummySaveHandler(), new WorldInfo(new NBTTagCompound()), new WorldProviderSurface(),
                    new Profiler(), false);
            this.mapStorage = new MapStorage(null);
            this.chunkProvider = createChunkProvider();
            this.prevItemCap = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
            this.prevFluidCap = CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY;
            this.prevEnergyCap = GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER;
            if (CapabilityItemHandler.ITEM_HANDLER_CAPABILITY == null)
                CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
            if (CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY == null)
                CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
            if (GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER == null)
                GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER = Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
            this.capsInstalled = true;
        }

        @Override protected DummyChunkProvider createChunkProvider() { return new DummyChunkProvider(this); }
        @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return loadedChunks.contains(ChunkPos.asLong(x, z)); }

        @Override
        public TileEntity getTileEntity(BlockPos pos) {
            checkLoaded(pos);
            getTileEntityCalls++;
            return tiles.get(pos);
        }

        @Override
        public IBlockState getBlockState(BlockPos pos) {
            checkLoaded(pos);
            return states.getOrDefault(pos, Blocks.AIR.getDefaultState());
        }

        @Override
        public void markChunkDirty(BlockPos pos, TileEntity unusedTileEntity) {
            if (pos != null) dirtyCounts.merge(pos.toImmutable(), 1, Integer::sum);
        }
        @Override public void notifyBlockUpdate(BlockPos pos, IBlockState oldState, IBlockState newState, int flags) {}

        private void checkLoaded(BlockPos pos) {
            if (failOnUnloadedAccess && !loadedChunks.contains(ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4))) {
                throw new AssertionError("Accessed unloaded chunk at " + pos);
            }
        }

        int dirtyCount(BlockPos pos) { return dirtyCounts.getOrDefault(pos.toImmutable(), 0); }
        void resetDirtyCounts() { dirtyCounts.clear(); }

        void setChunkLoaded(int cx, int cz, boolean loaded) {
            long key = ChunkPos.asLong(cx, cz);
            if (loaded) loadedChunks.add(key); else loadedChunks.remove(key);
        }

        void setState(BlockPos pos, IBlockState state) {
            setChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4, true);
            states.put(pos.toImmutable(), state);
        }

        TestHolder place(BlockPos pos, MetaTileEntity machine) {
            BlockPos immutable = pos.toImmutable();
            setChunkLoaded(immutable.getX() >> 4, immutable.getZ() >> 4, true);
            TestHolder holder = new TestHolder();
            holder.setWorld(this);
            holder.setPos(immutable);
            holder.replace(machine);
            tiles.put(immutable, holder);
            states.put(immutable, Blocks.STONE.getDefaultState());
            return holder;
        }

        Chunk snapshotChunk(int cx, int cz) {
            Chunk chunk = new Chunk(this, cx, cz);
            for (Map.Entry<BlockPos, TileEntity> entry : tiles.entrySet()) {
                BlockPos p = entry.getKey();
                if ((p.getX() >> 4) == cx && (p.getZ() >> 4) == cz) chunk.getTileEntityMap().put(p, entry.getValue());
            }
            return chunk;
        }

        void removeTile(BlockPos pos) { tiles.remove(pos); states.remove(pos); }
        void evictChunk(int cx, int cz) {
            setChunkLoaded(cx, cz, false);
            tiles.keySet().removeIf(p -> (p.getX() >> 4) == cx && (p.getZ() >> 4) == cz);
            states.keySet().removeIf(p -> (p.getX() >> 4) == cx && (p.getZ() >> 4) == cz);
        }
        void fireChunkUnload(int cx, int cz) { QuantumControllerRegistry.onChunkUnload(new ChunkEvent.Unload(snapshotChunk(cx, cz))); }
        void fireChunkLoad(int cx, int cz) {
            setChunkLoaded(cx, cz, true);
            QuantumControllerRegistry.onChunkLoad(new ChunkEvent.Load(snapshotChunk(cx, cz)));
        }

        void cleanup() {
            QuantumControllerRegistry.onWorldUnload(new WorldEvent.Unload(this));
            TaskScheduler.onWorldUnload(new WorldEvent.Unload(this));
            if (capsInstalled) {
                capsInstalled = false;
                CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = prevItemCap;
                CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = prevFluidCap;
                GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER = prevEnergyCap;
            }
        }

        @Override public void close() { cleanup(); }
    }
}
