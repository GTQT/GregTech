package gregtech.common.metatileentities.storage;

import gregtech.api.GregTechAPI;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.metatileentity.registry.MTEManager;
import gregtech.api.metatileentity.registry.MTERegistry;
import gregtech.api.util.TaskScheduler;
import gregtech.api.util.world.DummyChunkProvider;
import gregtech.api.util.world.DummySaveHandler;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.event.world.WorldEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumStorageNetworkLifecycleTest {

    private static final BlockPos CONTROLLER_POS = new BlockPos(15, 64, 1);
    private static final BlockPos BRIDGE_POS = CONTROLLER_POS.north();
    private static final BlockPos PROXY_POS = BRIDGE_POS.east();
    private static final ResourceLocation CONTROLLER_ID = new ResourceLocation("gregtech", "test_quantum_controller");
    private static final ResourceLocation PROXY_ID = new ResourceLocation("gregtech", "test_quantum_proxy");
    private final QuantumWorld world = new QuantumWorld();
    private final MetaTileEntityQuantumStorageController controller = new MetaTileEntityQuantumStorageController(
            CONTROLLER_ID);
    private final MetaTileEntityQuantumProxy proxy = new MetaTileEntityQuantumProxy(PROXY_ID);

    @AfterEach
    void unloadWorld() {
        TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
    }

    @Test
    void replacementSkipsPersistedStorageInAnUnloadedChunk() {
        var holder = placeNetwork();
        assertTrue(controller.containsStorage(PROXY_POS));
        world.proxyChunkLoaded = false;
        assertNull(controller.getStorage(PROXY_POS));

        replaceFromNbt(holder, controller.writeToNBT(new NBTTagCompound()));
        var replacement = (MetaTileEntityQuantumStorageController) holder.getMetaTileEntity();
        assertNotSame(controller, replacement);
        assertTrue(replacement.containsStorage(BRIDGE_POS));
        assertFalse(replacement.containsStorage(PROXY_POS));
    }

    @Test
    void reloadedProxyDisconnectsFromAnUnrelatedControllerAtTheSamePosition() {
        var holder = placeNetwork();
        var staleNeighbor = new MetaTileEntityQuantumProxy(PROXY_ID);
        world.place(PROXY_POS.east(), staleNeighbor);
        controller.rebuildNetwork();
        NBTTagCompound savedProxy = proxy.writeToNBT(new NBTTagCompound());
        assertSame(controller, proxy.getQuantumController());

        world.proxyChunkLoaded = false;
        world.tiles.remove(BRIDGE_POS).invalidate();
        replaceFromNbt(holder, new NBTTagCompound());
        var replacement = (MetaTileEntityQuantumStorageController) holder.getMetaTileEntity();
        assertFalse(replacement.containsStorage(PROXY_POS));
        var reloaded = reloadProxy(savedProxy);
        assertFalse(reloaded.isConnected());
        assertNull(reloaded.getQuantumController());
        assertTrue(staleNeighbor.isConnected());
        assertFalse(replacement.containsStorage(PROXY_POS));
    }

    @Test
    void reloadedProxyRejoinsTheReplacementThroughAnIntactBridge() {
        var holder = placeNetwork();
        NBTTagCompound savedProxy = proxy.writeToNBT(new NBTTagCompound());
        assertSame(controller, proxy.getQuantumController());

        world.proxyChunkLoaded = false;
        replaceFromNbt(holder, new NBTTagCompound());
        var replacement = (MetaTileEntityQuantumStorageController) holder.getMetaTileEntity();
        assertTrue(replacement.containsStorage(BRIDGE_POS));
        assertFalse(replacement.containsStorage(PROXY_POS));
        var reloaded = reloadProxy(savedProxy);
        assertTrue(replacement.containsStorage(PROXY_POS));
        assertSame(replacement, reloaded.getQuantumController());
    }

    private Holder placeNetwork() {
        Holder holder = world.place(CONTROLLER_POS, controller);
        world.place(BRIDGE_POS, new MetaTileEntityQuantumExtender(
                new ResourceLocation("gregtech", "test_quantum_bridge")));
        world.place(PROXY_POS, proxy);
        controller.rebuildNetwork();
        return holder;
    }

    private MetaTileEntityQuantumProxy reloadProxy(NBTTagCompound data) {
        world.proxyChunkLoaded = true;
        var reloaded = new MetaTileEntityQuantumProxy(PROXY_ID);
        Holder holder = world.place(PROXY_POS, reloaded);
        reloaded.readFromNBT(data);
        holder.onLoad();
        return reloaded;
    }

    private static void replaceFromNbt(Holder holder, NBTTagCompound controllerData) {
        MTEManager previous = GregTechAPI.mteManager;
        MTEManager manager = mock(MTEManager.class, withSettings().mockMaker("mock-maker-inline"));
        MTERegistry registry = new MTERegistry("gregtech", 1);
        registry.register(0, CONTROLLER_ID, new MetaTileEntityQuantumStorageController(CONTROLLER_ID));
        when(manager.getRegistry("gregtech")).thenReturn(registry);
        NBTTagCompound data = new NBTTagCompound();
        data.setInteger("x", CONTROLLER_POS.getX());
        data.setInteger("y", CONTROLLER_POS.getY());
        data.setInteger("z", CONTROLLER_POS.getZ());
        data.setString("MetaId", CONTROLLER_ID.toString());
        data.setTag("MetaTileEntity", controllerData);
        try {
            GregTechAPI.mteManager = manager;
            holder.readFromNBT(data);
        } finally {
            GregTechAPI.mteManager = previous;
        }
    }

    private static final class Holder extends MetaTileEntityHolder {
        private Holder(World world, BlockPos pos, MetaTileEntity machine) {
            setWorld(world);
            setPos(pos);
            setRawMetaTileEntity(machine);
        }
        @Override
        public void markAsDirty() {}
    }

    private static final class QuantumWorld extends World {
        private final Map<BlockPos, Holder> tiles = new HashMap<>();
        private boolean proxyChunkLoaded = true;
        private QuantumWorld() {
            super(new DummySaveHandler(), new WorldInfo(new NBTTagCompound()), new WorldProviderSurface(),
                    new Profiler(), false);
            chunkProvider = createChunkProvider();
        }
        private Holder place(BlockPos pos, MetaTileEntity machine) {
            Holder holder = new Holder(this, pos, machine);
            Holder previous = tiles.put(pos, holder);
            if (previous != null) previous.invalidate();
            return holder;
        }
        @Override
        protected DummyChunkProvider createChunkProvider() {
            return new DummyChunkProvider(this) {
                @Override
                public Chunk getLoadedChunk(int x, int z) {
                    return isChunkLoaded(x, z, false) ? provideChunk(x, z) : null;
                }
            };
        }
        @Override
        protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) {
            return z == 0 && (x == 0 || x == 1 && proxyChunkLoaded);
        }

        @Override
        public Holder getTileEntity(BlockPos pos) {
            assertTrue(isBlockLoaded(pos, false), () -> "Tile lookup in an unloaded chunk at " + pos);
            return tiles.get(pos);
        }

        @Override
        public IBlockState getBlockState(BlockPos pos) {
            assertTrue(isBlockLoaded(pos, false), () -> "Block lookup in an unloaded chunk at " + pos);
            return tiles.containsKey(pos) ? Blocks.STONE.getDefaultState() : Blocks.AIR.getDefaultState();
        }
    }
}
