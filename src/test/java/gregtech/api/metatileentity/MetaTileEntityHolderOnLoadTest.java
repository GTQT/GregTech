package gregtech.api.metatileentity;

import gregtech.api.GregTechAPI;
import gregtech.api.block.machines.BlockMachine;
import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.registry.MTERegistry;
import gregtech.api.sound.ISoundManager;
import gregtech.api.util.TaskScheduler;
import gregtech.api.util.world.DummySaveHandler;
import gregtech.testutil.HeadlessMteTestExtension;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.event.world.WorldEvent;
import io.netty.buffer.Unpooled;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

@ExtendWith(HeadlessMteTestExtension.class)
class MetaTileEntityHolderOnLoadTest {

    private static final ResourceLocation SAMPLE_ID = new ResourceLocation("gt_holder_onload_test", "tracking_machine");
    private static BlockMachine machineBlock;
    private static TrackingMachine sample;
    private TrackingWorld world;

    @BeforeAll
    static void initRegistry() {
        machineBlock = new BlockMachine();
        String modid = SAMPLE_ID.getNamespace();
        MTERegistry registry = GregTechAPI.mteManager.containsKey(modid) ?
                GregTechAPI.mteManager.getRegistry(modid) : GregTechAPI.mteManager.createRegistry(modid);
        sample = (TrackingMachine) registry.getObjectById(1);
        if (sample == null) {
            sample = new TrackingMachine();
            registry.register(1, SAMPLE_ID, sample);
        }
    }

    @AfterEach
    void cleanupWorld() {
        if (world != null && !world.isRemote) TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
    }

    @Test
    void freshServerSetMetaTileEntityDoesNotCallOnLoadPrematurely() {
        MetaTileEntityHolder holder = holderIn(false);
        TrackingMachine placed = (TrackingMachine) holder.setMetaTileEntity(sample, tag("fresh"), null);
        assertEquals(0, placed.onLoadCount);
        assertEquals("fresh", placed.loadedTag);
        assertNull(TaskScheduler.get(world));
        assertEquals(Arrays.asList("readFromNBT", "writeInitialSyncData", "notifyBlockUpdate", "neighborChanged"),
                world.events);
    }

    @Test
    void replacingServerHolderCallsOnLoadAfterInitAndBeforeNeighborChanged() {
        MetaTileEntityHolder holder = holderIn(false);
        holder.onLoad();
        NBTTagCompound blockTag = new NBTTagCompound();
        blockTag.setString("MetaId", SAMPLE_ID.toString());
        blockTag.setTag("MetaTileEntity", tag("picked"));
        holder.readFromNBT(blockTag);
        TrackingMachine first = (TrackingMachine) holder.getMetaTileEntity();
        assertEquals(0, first.onLoadCount);
        world.events.clear();

        TrackingMachine replacement = (TrackingMachine) holder.setMetaTileEntity(sample, tag("copied"), null);
        assertFalse(first.isValid());
        assertTrue(replacement.isValid());
        assertEquals(1, replacement.onLoadCount);
        assertEquals("copied", replacement.tagAtLoad);
        assertNotNull(TaskScheduler.get(world));
        assertEquals(Arrays.asList("readFromNBT", "writeInitialSyncData", "notifyBlockUpdate", "onLoad",
                "neighborChanged"), world.events);
    }

    @Test
    void clientFreshInitDoesNotCallOnLoadPrematurely() {
        MetaTileEntityHolder holder = holderIn(true);
        holder.receiveCustomData(GregtechDataCodes.INITIALIZE_MTE, initPacketBuffer());
        TrackingMachine placed = (TrackingMachine) holder.getMetaTileEntity();
        assertEquals(0, placed.onLoadCount);
        assertEquals(42, placed.syncedValue);
        assertNull(holder.getUpdatePacket());
        assertEquals(Arrays.asList("receiveInitialSyncData", "scheduleRenderUpdate"), world.events);
    }

    @Test
    void clientReplacementInitDoesNotCallOnLoadAndPreservesSyncedState() {
        MetaTileEntityHolder holder = holderIn(true);
        TrackingMachine initial = new TrackingMachine();
        ISoundManager previousSoundManager = GregTechAPI.soundManager;
        try {
            GregTechAPI.soundManager = mock(ISoundManager.class);
            holder.setRawMetaTileEntity(initial);
            holder.receiveCustomData(GregtechDataCodes.INITIALIZE_MTE, initPacketBuffer());
            TrackingMachine replacement = (TrackingMachine) holder.getMetaTileEntity();
            assertFalse(initial.isValid());
            assertTrue(replacement.isValid());
            assertEquals(0, replacement.onLoadCount);
            assertEquals(42, replacement.syncedValue);
            assertNull(holder.getUpdatePacket());
            assertEquals(Arrays.asList("receiveInitialSyncData", "scheduleRenderUpdate"), world.events);
        } finally {
            GregTechAPI.soundManager = previousSoundManager;
        }
    }

    private MetaTileEntityHolder holderIn(boolean remote) {
        world = new TrackingWorld(remote);
        MetaTileEntityHolder holder = new MetaTileEntityHolder();
        holder.setWorld(world);
        holder.setPos(BlockPos.ORIGIN);
        return holder;
    }

    private static NBTTagCompound tag(String value) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("Tag", value);
        return tag;
    }

    private static PacketBuffer initPacketBuffer() {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        buf.writeVarInt(sample.getRegistry().getNetworkId());
        buf.writeVarInt(sample.getRegistry().getIdByObjectName(SAMPLE_ID));
        new TrackingMachine().writeInitialSyncData(buf);
        return buf;
    }

    private static final class TrackingMachine extends MetaTileEntity {
        private String loadedTag = "", tagAtLoad = "";
        private int syncedValue, onLoadCount;

        private TrackingMachine() { super(SAMPLE_ID); }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity h) { return new TrackingMachine(); }
        @Override public void readFromNBT(NBTTagCompound data) {
            super.readFromNBT(data);
            loadedTag = data.getString("Tag");
            record("readFromNBT");
        }
        @Override public void writeInitialSyncData(@NotNull PacketBuffer buf) {
            super.writeInitialSyncData(buf);
            buf.writeVarInt(42);
            record("writeInitialSyncData");
        }
        @Override public void receiveInitialSyncData(@NotNull PacketBuffer buf) {
            super.receiveInitialSyncData(buf);
            syncedValue = buf.readVarInt();
            record("receiveInitialSyncData");
        }
        @Override public void onLoad() {
            super.onLoad();
            onLoadCount++;
            tagAtLoad = loadedTag;
            record("onLoad");
        }
        private void record(String event) { if (getWorld() instanceof TrackingWorld tw) tw.events.add(event); }
    }

    private static final class TrackingWorld extends World {
        private final List<String> events = new ArrayList<>();
        private TrackingWorld(boolean remote) {
            super(new DummySaveHandler(), new WorldInfo(new NBTTagCompound()), new WorldProviderSurface(),
                    new Profiler(), remote);
        }
        @Override public IBlockState getBlockState(BlockPos pos) { return machineBlock.getDefaultState(); }
        @Override public void notifyBlockUpdate(BlockPos p, IBlockState o, IBlockState n, int f) { events.add("notifyBlockUpdate"); }
        @Override public void neighborChanged(BlockPos p, Block b, BlockPos f) { events.add("neighborChanged"); }
        @Override public void markBlockRangeForRenderUpdate(int x1, int y1, int z1, int x2, int y2, int z2) { events.add("scheduleRenderUpdate"); }
        @Override protected IChunkProvider createChunkProvider() { throw new UnsupportedOperationException(); }
        @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return false; }
    }
}
