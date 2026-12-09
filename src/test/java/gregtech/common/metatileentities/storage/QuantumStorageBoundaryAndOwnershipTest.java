package gregtech.common.metatileentities.storage;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.util.TaskScheduler;
import gregtech.api.util.world.DummyChunkProvider;
import gregtech.api.util.world.DummySaveHandler;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.event.world.WorldEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.CONTROLLER;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.EAST;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.chest;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.controller;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.hatch;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.id;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumStorageBoundaryAndOwnershipTest {

    private final TestWorld world = new TestWorld();

    @AfterEach
    void disposeWorld() {
        world.dispose();
    }

    @Test
    void disconnectionSkipsTheLampWhosePowerCheckWouldCrossIntoAnUnloadedChunk() {
        BlockPos proxyPos = new BlockPos(14, 64, 16);
        BlockPos lampPos = proxyPos.east();
        var owner = world.place(proxyPos.north(2), controller());
        world.place(proxyPos.north(), new MetaTileEntityQuantumExtender(id("bridge")));
        var proxy = world.place(proxyPos, new MetaTileEntityQuantumProxy(id("proxy")));
        world.states.put(lampPos, Blocks.REDSTONE_LAMP.getDefaultState());
        owner.rebuildNetwork();
        assertSame(owner, proxy.getQuantumController());
        world.notifications.clear();
        proxy.setDisconnected();
        assertFalse(world.notifications.contains(lampPos));
        assertTrue(world.notifications.contains(proxyPos.west()));
    }

    @Test
    void offlineOwnershipPreventsTakeoverAndReloadCannotReclaimAReplacedChest() {
        var first = world.place(CONTROLLER, controller());
        var second = world.place(EAST.east(), controller());
        var chest = world.place(EAST, chest());
        world.place(CONTROLLER.up(), hatch()).getTypeValue().insertEnergy(2000);
        first.update();
        assertSame(first, chest.getQuantumController());
        var cached = first.getHandler().getItemDelegate();
        assertTrue(cached.getSlots() > 0);

        world.unload(CONTROLLER);
        assertTrue(first.isValid());
        assertEquals(0, cached.getSlots());
        second.rebuildNetwork();
        assertNull(second.getStorage(EAST));
        assertEquals(CONTROLLER, chest.getControllerPos());

        world.remove(EAST);
        var replacement = world.place(EAST, chest());
        second.rebuildNetwork();
        assertSame(second, replacement.getQuantumController());
        var restored = world.reload(CONTROLLER, controller(), first.writeToNBT(new NBTTagCompound()));
        restored.onMemberLoaded(EAST, replacement);
        assertNull(restored.getStorage(EAST));
        assertSame(replacement, second.getStorage(EAST));
        assertSame(second, replacement.getQuantumController());
    }

    static final class TestWorld extends World {
        final Set<BlockPos> notifications = new HashSet<>();
        final Map<BlockPos, IBlockState> states = new HashMap<>();
        private final Set<ChunkPos> loaded = new HashSet<>();
        private final Map<BlockPos, Holder> tiles = new HashMap<>();

        TestWorld() {
            super(new DummySaveHandler(), new WorldInfo(new NBTTagCompound()), new WorldProviderSurface(),
                    new Profiler(), false);
            chunkProvider = createChunkProvider();
        }

        <T extends MetaTileEntity> T place(BlockPos pos, T machine) {
            loaded.add(new ChunkPos(pos));
            tiles.put(pos, new Holder(this, pos, machine));
            return machine;
        }

        <T extends MetaTileEntity> T reload(BlockPos pos, T machine, NBTTagCompound saved) {
            place(pos, machine).readFromNBT(saved);
            tiles.get(pos).onLoad();
            return machine;
        }
        void unload(BlockPos pos) {
            ChunkPos chunk = new ChunkPos(pos);
            tiles.entrySet().removeIf(entry -> {
                if (!chunk.equals(new ChunkPos(entry.getKey()))) return false;
                entry.getValue().onChunkUnload();
                return true;
            });
            loaded.remove(chunk);
        }

        Runnable deferUnload(BlockPos pos) {
            loaded.remove(new ChunkPos(pos));
            return tiles.remove(pos)::onChunkUnload;
        }

        void tick(BlockPos pos, int ticks) {
            Holder holder = tiles.get(pos);
            for (int tick = 0; tick < ticks; tick++) {
                holder.ticks++;
                holder.getMetaTileEntity().update();
            }
        }

        void remove(BlockPos pos) { tiles.remove(pos).getMetaTileEntity().onRemoval(); }
        void dispose() { TaskScheduler.onWorldUnload(new WorldEvent.Unload(this)); }

        @Override
        protected DummyChunkProvider createChunkProvider() {
            return new DummyChunkProvider(this) {
                @Override
                public Chunk getLoadedChunk(int x, int z) { return isChunkLoaded(x, z, false) ? provideChunk(x, z) : null; }
                @Override
                public Chunk provideChunk(int x, int z) {
                    assertTrue(isChunkLoaded(x, z, false), () -> "Chunk accessed while unloaded: " + x + ", " + z);
                    return super.provideChunk(x, z);
                }
            };
        }

        @Override
        protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) {
            return loaded.contains(new ChunkPos(x, z));
        }

        @Override
        public Holder getTileEntity(BlockPos pos) {
            assertTrue(isBlockLoaded(pos, false), () -> "Tile looked up while unloaded: " + pos);
            return tiles.get(pos);
        }

        @Override
        public IBlockState getBlockState(BlockPos pos) {
            assertTrue(isBlockLoaded(pos, false), () -> "Block looked up while unloaded: " + pos);
            return states.getOrDefault(pos, tiles.containsKey(pos) ? Blocks.STONE.getDefaultState() : Blocks.AIR.getDefaultState());
        }

        @Override
        public void neighborChanged(BlockPos pos, Block block, BlockPos fromPos) {
            notifications.add(pos);
            if (getBlockState(pos).getBlock() == Blocks.REDSTONE_LAMP) super.neighborChanged(pos, block, fromPos);
        }
    }

    private static final class Holder extends MetaTileEntityHolder {
        private long ticks;

        Holder(World world, BlockPos pos, MetaTileEntity machine) {
            setWorld(world);
            setPos(pos);
            setRawMetaTileEntity(machine);
        }

        @Override
        public void markAsDirty() {}

        @Override
        public long getOffsetTimer() { return ticks; }
    }
}
