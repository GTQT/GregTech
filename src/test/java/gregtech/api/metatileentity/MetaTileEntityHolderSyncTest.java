package gregtech.api.metatileentity;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.registry.MTERegistry;
import gregtech.api.network.INetworkHandler;
import gregtech.api.network.IPacket;
import gregtech.api.network.PacketDataList;
import gregtech.api.util.GTLog;
import gregtech.api.util.world.DummySaveHandler;
import gregtech.core.network.packets.PacketRecoverMTE;
import gregtech.testutil.HeadlessMteTestExtension;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.WorldInfo;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import static gregtech.api.capability.GregtechDataCodes.INITIALIZE_MTE;
import static gregtech.api.capability.GregtechDataCodes.UPDATE_FLUID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

@ExtendWith(HeadlessMteTestExtension.class)
class MetaTileEntityHolderSyncTest {

    private static final ResourceLocation SAMPLE_ID = new ResourceLocation("gt_holder_sync_test", "sync_machine");
    private static final BlockPos POS = new BlockPos(1, 64, 2);
    private static SyncTestMachine sample;
    private Logger previousLogger;
    private INetworkHandler previousNetworkHandler;
    private List<String> errorLogs, warnLogs;
    private List<IPacket> sentPackets;

    @BeforeAll
    static void initRegistry() {
        String modid = SAMPLE_ID.getNamespace();
        MTERegistry reg = GregTechAPI.mteManager.containsKey(modid) ?
                GregTechAPI.mteManager.getRegistry(modid) : GregTechAPI.mteManager.createRegistry(modid);
        sample = (SyncTestMachine) reg.getObjectById(1);
        if (sample == null) { sample = new SyncTestMachine(); reg.register(1, SAMPLE_ID, sample); }
    }

    @BeforeEach
    void captureLogsAndNetwork() {
        previousLogger = GTLog.logger;
        previousNetworkHandler = GregTechAPI.networkHandler;
        errorLogs = new ArrayList<>(); warnLogs = new ArrayList<>(); sentPackets = new ArrayList<>();
        GTLog.logger = mock(Logger.class, inv -> {
            if ("error".equals(inv.getMethod().getName())) errorLogs.add(Arrays.toString(inv.getArguments()));
            else if ("warn".equals(inv.getMethod().getName())) warnLogs.add(Arrays.toString(inv.getArguments()));
            return inv.getMethod().getReturnType() == boolean.class ? Boolean.FALSE : null;
        });
        GregTechAPI.networkHandler = mock(INetworkHandler.class, inv -> {
            if ("sendToServer".equals(inv.getMethod().getName())) sentPackets.add((IPacket) inv.getArgument(0));
            return null;
        });
    }

    @AfterEach
    void restoreGlobals() { GTLog.logger = previousLogger; GregTechAPI.networkHandler = previousNetworkHandler; }

    @Test
    void initializedMteUpdateFluidStillReportsLeftoverBytesViaCheckData() {
        MetaTileEntityHolder holder = clientHolder(new ClientSyncWorld(10L));
        SyncTestMachine mte = new SyncTestMachine();
        holder.setRawMetaTileEntity(mte);
        holder.onDataPacket(null, singlePacket(UPDATE_FLUID, b -> b.writeInt(77)));
        assertTrue(errorLogs.isEmpty());
        assertEquals(77, mte.lastFluidValue);

        holder.onDataPacket(null, singlePacket(UPDATE_FLUID, b -> { b.writeInt(99); b.writeBytes(new byte[37]); }));
        assertEquals(1, errorLogs.size());
        assertTrue(errorLogs.get(0).contains("failed to finish reading receiveCustomData") &&
                errorLogs.get(0).contains(GregtechDataCodes.getNameFor(UPDATE_FLUID)) && errorLogs.get(0).contains("37"));
        assertTrue(sentPackets.isEmpty());
    }

    @Test
    void uninitializedHolderRejectsUpdateFluidAndRateLimitsRecovery() {
        ClientSyncWorld world = new ClientSyncWorld(100L);
        MetaTileEntityHolder holder = clientHolder(world);
        SPacketUpdateTileEntity fluidPkt = singlePacket(UPDATE_FLUID, b -> b.writeBytes(new byte[37]));
        holder.onDataPacket(null, fluidPkt);
        assertTrue(errorLogs.isEmpty());
        assertEquals(1, warnLogs.size());
        assertTrue(warnLogs.get(0).contains(GregtechDataCodes.getNameFor(UPDATE_FLUID)) &&
                warnLogs.get(0).contains("37") && warnLogs.get(0).contains("uninitialized"));
        assertEquals(1, sentPackets.size());
        assertInstanceOf(PacketRecoverMTE.class, sentPackets.get(0));

        holder.onDataPacket(null, fluidPkt);
        world.getWorldInfo().setWorldTotalTime(110L);
        holder.update();
        assertTrue(errorLogs.isEmpty());
        assertEquals(1, sentPackets.size());

        world.getWorldInfo().setWorldTotalTime(120L);
        holder.onDataPacket(null, fluidPkt);
        assertEquals(2, sentPackets.size());
    }

    @Test
    void recoveryThrottleResetsOnUnloadInvalidateAndInitialization() {
        MetaTileEntityHolder holder = clientHolder(new ClientSyncWorld(50L));
        SPacketUpdateTileEntity fluidPkt = singlePacket(UPDATE_FLUID, b -> b.writeInt(12));
        holder.onDataPacket(null, fluidPkt); holder.onDataPacket(null, fluidPkt);
        assertEquals(1, sentPackets.size());
        holder.onChunkUnload(); holder.onDataPacket(null, fluidPkt);
        assertEquals(2, sentPackets.size());
        holder.invalidate(); holder.onDataPacket(null, fluidPkt);
        assertEquals(2, sentPackets.size());
        holder.validate(); holder.onDataPacket(null, fluidPkt);
        assertEquals(3, sentPackets.size());
        holder.onDataPacket(null, singlePacket(INITIALIZE_MTE, MetaTileEntityHolderSyncTest::writeInitPayload));
        holder.onDataPacket(null, singlePacket(UPDATE_FLUID, b -> b.writeInt(88)));
        assertTrue(errorLogs.isEmpty());
        assertEquals(3, sentPackets.size());
        assertEquals(88, ((SyncTestMachine) holder.getMetaTileEntity()).lastFluidValue);
    }

    @Test
    void sameBatchUpdateFluidAndInitializeMteResolvesWithoutRecoveryOrReplay() {
        MetaTileEntityHolder holder = clientHolder(new ClientSyncWorld(0L));
        PacketDataList batch = new PacketDataList();
        addEntry(batch, UPDATE_FLUID, b -> b.writeInt(111));
        addEntry(batch, INITIALIZE_MTE, MetaTileEntityHolderSyncTest::writeInitPayload);
        addEntry(batch, UPDATE_FLUID, b -> b.writeInt(222));
        holder.onDataPacket(null, packetOf(batch));
        assertTrue(errorLogs.isEmpty()); assertEquals(1, warnLogs.size()); assertTrue(sentPackets.isEmpty());
        SyncTestMachine mte = assertInstanceOf(SyncTestMachine.class, holder.getMetaTileEntity());
        assertEquals(42, mte.syncedValue); assertEquals(1, mte.receivedFluidUpdates); assertEquals(222, mte.lastFluidValue);
    }

    private static MetaTileEntityHolder clientHolder(World world) {
        MetaTileEntityHolder holder = new MetaTileEntityHolder();
        holder.setWorld(world); holder.setPos(POS); return holder;
    }

    private static void writeInitPayload(PacketBuffer buf) {
        buf.writeVarInt(sample.getRegistry().getNetworkId());
        buf.writeVarInt(sample.getRegistry().getIdByObjectName(SAMPLE_ID));
        new SyncTestMachine().writeInitialSyncData(buf);
    }

    private static SPacketUpdateTileEntity singlePacket(int id, Consumer<PacketBuffer> w) {
        PacketDataList list = new PacketDataList(); addEntry(list, id, w); return packetOf(list);
    }
    private static void addEntry(PacketDataList list, int id, Consumer<PacketBuffer> w) {
        ByteBuf buf = Unpooled.buffer(); w.accept(new PacketBuffer(buf));
        list.add(id, Arrays.copyOfRange(buf.array(), 0, buf.writerIndex()));
    }
    private static SPacketUpdateTileEntity packetOf(PacketDataList list) {
        NBTTagCompound tag = new NBTTagCompound(); tag.setTag("d", list.dumpToNbt());
        return new SPacketUpdateTileEntity(POS, 0, tag);
    }

    private static final class SyncTestMachine extends MetaTileEntity {
        private int syncedValue, receivedFluidUpdates, lastFluidValue;
        private SyncTestMachine() { super(SAMPLE_ID); }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity h) { return new SyncTestMachine(); }
        @Override public void writeInitialSyncData(@NotNull PacketBuffer b) { super.writeInitialSyncData(b); b.writeVarInt(42); }
        @Override public void receiveInitialSyncData(@NotNull PacketBuffer b) { super.receiveInitialSyncData(b); syncedValue = b.readVarInt(); }
        @Override public void receiveCustomData(int id, @NotNull PacketBuffer b) {
            super.receiveCustomData(id, b); if (id == UPDATE_FLUID) { receivedFluidUpdates++; lastFluidValue = b.readInt(); }
        }
    }

    private static final class ClientSyncWorld extends World {
        private ClientSyncWorld(long totalTime) {
            super(new DummySaveHandler(), new WorldInfo(new NBTTagCompound()), new WorldProviderSurface(), new Profiler(), true);
            getWorldInfo().setWorldTotalTime(totalTime);
        }
        @Override public void markBlockRangeForRenderUpdate(int x1, int y1, int z1, int x2, int y2, int z2) {}
        @Override protected IChunkProvider createChunkProvider() { throw new UnsupportedOperationException(); }
        @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return false; }
    }
}
