package gregtech.api.mui.sync;

import gregtech.api.capability.impl.GTFluidHandlerItemStack;
import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.DimensionType;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import com.cleanroommc.modularui.api.IPacketWriter;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.io.IOException;
import java.util.AbstractMap.SimpleImmutableEntry;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map.Entry;
import java.util.UUID;

import static gregtech.api.mui.sync.GTFluidSyncHandler.LOCK_FLUID;
import static gregtech.api.mui.sync.GTFluidSyncHandler.TRY_CLICK_CONTAINER;
import static gregtech.api.mui.sync.GTFluidSyncHandler.UPDATE_TANK;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTFluidSyncHandlerCursorPacketTest {

    private static final int CURSOR_SYNC = -1;
    private static IModuleManager previousModuleManager;
    private static Item cellItem;

    @BeforeAll
    static void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        ResourceLocation key = new ResourceLocation("minecraft", "test_fluid_cell_cursor_packet");
        Item existing = ForgeRegistries.ITEMS.getValue(key);
        if (existing != null) { cellItem = existing; return; }
        cellItem = new Item() { @Override public ICapabilityProvider initCapabilities(ItemStack s, NBTTagCompound n) {
            return new ICapabilityProvider() {
                @Override public boolean hasCapability(Capability<?> c, EnumFacing f) { return c == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY; }
                @SuppressWarnings("unchecked") @Override public <T> T getCapability(Capability<T> c, EnumFacing f) { return c == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY ? (T) new GTFluidHandlerItemStack(s, 1000) : null; }
            };
        } }.setRegistryName(key);
        ForgeRegistries.ITEMS.register(cellItem);
    }

    @AfterAll
    static void tearDown() { RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager); }

    @Test
    void fullInventoryDrainWithTwoEmptyCellsSendsCursorAndTankSyncOnly() {
        SyncEndpoint server = new SyncEndpoint(false, false, 1000, FluidRegistry.WATER, cell(null, 2));
        SyncEndpoint client = new SyncEndpoint(true, false, 1000, FluidRegistry.WATER, cell(null, 2));
        server.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(0, server.tank.getFluidAmount());
        assertEquals(1, server.player.capturedDrops.size());
        assertEquals(0, server.player.capturedDrops.get(0).pickupDelay);
        ItemStack spilled = server.player.capturedDrops.get(0).getItem();
        assertEquals(1, spilled.getCount());
        assertEquals(1000, FluidUtil.getFluidContained(spilled).amount);
        assertEquals(1, server.player.inventory.getItemStack().getCount());
        assertNull(FluidUtil.getFluidContained(server.player.inventory.getItemStack()));
        assertEquals(Arrays.asList(CURSOR_SYNC, UPDATE_TANK), packetIds(server.emitted));
        replayPackets(server.emitted, client);
        assertEquals(0, client.setCursorCalls);
        assertEquals(0, client.tank.getFluidAmount());
        assertTrue(client.player.capturedDrops.isEmpty());
        assertTrue(ItemStack.areItemStacksEqual(server.player.inventory.getItemStack(), client.player.inventory.getItemStack()));
    }

    @Test
    void twoClickPipelinedSlotSwapPreservesServerCursorWithoutClientBounce() {
        SyncEndpoint server = new SyncEndpoint(false, false, 0, null, cell(FluidRegistry.WATER, 2));
        SyncEndpoint client = new SyncEndpoint(true, false, 0, null, ItemStack.EMPTY);
        server.player.inventory.mainInventory.set(0, ItemStack.EMPTY);
        server.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(1));
        assertEquals(Arrays.asList(LOCK_FLUID, CURSOR_SYNC, UPDATE_TANK), packetIds(server.emitted));
        ItemStack swappedSlot = server.player.inventory.mainInventory.get(0);
        assertNull(FluidUtil.getFluidContained(swappedSlot));
        server.player.inventory.mainInventory.set(0, server.player.inventory.getItemStack());
        server.syncManager.setCursorItem(swappedSlot);
        replayPackets(server.emitted, client);
        assertEquals(0, client.setCursorCalls);
        assertEquals(1000, client.tank.getFluidAmount());
        assertEquals(1, server.player.inventory.getItemStack().getCount());
        assertNull(FluidUtil.getFluidContained(server.player.inventory.getItemStack()));
        assertTrue(ItemStack.areItemStacksEqual(server.player.inventory.getItemStack(), client.player.inventory.getItemStack()));
    }

    @Test
    void partialFillAndCreativeAndRejectedMismatchEmitExpectedPacketsOnly() {
        SyncEndpoint rejected = new SyncEndpoint(false, false, 1000, FluidRegistry.WATER, cell(FluidRegistry.LAVA, 2));
        rejected.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertTrue(packetIds(rejected.emitted).isEmpty());
        SyncEndpoint server = new SyncEndpoint(false, false, 3000, FluidRegistry.WATER, cell(FluidRegistry.WATER, 2));
        SyncEndpoint client = new SyncEndpoint(true, false, 3000, FluidRegistry.WATER, cell(FluidRegistry.WATER, 2));
        server.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(4000, server.tank.getFluidAmount());
        assertEquals(1, server.player.capturedDrops.size());
        assertNull(FluidUtil.getFluidContained(server.player.capturedDrops.get(0).getItem()));
        assertEquals(Arrays.asList(LOCK_FLUID, CURSOR_SYNC, UPDATE_TANK), packetIds(server.emitted));
        replayPackets(server.emitted, client);
        assertEquals(0, client.setCursorCalls);
        assertEquals(4000, client.tank.getFluidAmount());
        assertTrue(ItemStack.areItemStacksEqual(server.player.inventory.getItemStack(), client.player.inventory.getItemStack()));
        SyncEndpoint creative = new SyncEndpoint(false, true, 0, null, cell(FluidRegistry.WATER, 2));
        creative.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(1));
        assertTrue(creative.player.capturedDrops.isEmpty());
        assertEquals(Arrays.asList(LOCK_FLUID, CURSOR_SYNC, UPDATE_TANK), packetIds(creative.emitted));
    }

    private static List<Integer> packetIds(List<Entry<Integer, byte[]>> packets) {
        List<Integer> ids = new ArrayList<>(packets.size());
        for (Entry<Integer, byte[]> packet : packets) ids.add(packet.getKey());
        return ids;
    }
    private static void replayPackets(List<Entry<Integer, byte[]>> packets, SyncEndpoint client) {
        for (Entry<Integer, byte[]> packet : packets) {
            PacketBuffer buf = new PacketBuffer(Unpooled.wrappedBuffer(packet.getValue()));
            if (packet.getKey() == CURSOR_SYNC) {
                try { client.player.inventory.setItemStack(buf.readItemStack()); } catch (IOException e) { throw new IllegalStateException(e); }
            } else client.handler.readOnClient(packet.getKey(), buf);
        }
    }
    private static ItemStack cell(Fluid fluid, int count) {
        ItemStack stack = new ItemStack(cellItem, 1);
        if (fluid != null) FluidUtil.getFluidHandler(stack).fill(new FluidStack(fluid, 1000), true);
        stack.setCount(count); return stack;
    }
    private static PacketBuffer mouseBuf(int mouseButton) { PacketBuffer b = new PacketBuffer(Unpooled.buffer()); b.writeVarInt(mouseButton); b.writeByte(0); return b; }
    private static EntityPlayer fullPlayer(boolean remote, boolean creative) {
        WorldInfo info = new WorldInfo(new WorldSettings(0L, creative ? GameType.CREATIVE : GameType.SURVIVAL, false, false, WorldType.FLAT), "t");
        WorldProvider provider = new WorldProvider() { @Override public DimensionType getDimensionType() { return DimensionType.OVERWORLD; } @Override public BlockPos getSpawnPoint() { return BlockPos.ORIGIN; } };
        World world = new World(null, info, provider, new Profiler(), remote) { @Override protected IChunkProvider createChunkProvider() { return null; } @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return false; } };
        EntityPlayer p = new EntityPlayer(world, new GameProfile(new UUID(0L, 1L), "t")) { @Override public boolean isSpectator() { return false; } @Override public boolean isCreative() { return creative; } };
        p.capabilities.isCreativeMode = creative; p.captureDrops = true;
        for (int i = 0; i < p.inventory.mainInventory.size(); i++) p.inventory.mainInventory.set(i, new ItemStack(Items.APPLE));
        return p;
    }
    private static final class SyncEndpoint {
        final FluidTank tank = new FluidTank(4000);
        final EntityPlayer player;
        final PanelSyncManager syncManager = Mockito.mock(PanelSyncManager.class);
        final List<Entry<Integer, byte[]>> emitted = new ArrayList<>();
        boolean locked; FluidStack lockedFluid; int setCursorCalls;
        final GTFluidSyncHandler handler = new GTFluidSyncHandler(tank) {
            @Override protected void sendClientPacket(int id, IPacketWriter writer) { emitted.add(encode(id, writer)); }
            @Override protected void playSound(FluidStack fluid, boolean fill) {}
        };
        SyncEndpoint(boolean client, boolean creative, int amount, Fluid locked, ItemStack cursor) {
            player = fullPlayer(client, creative); player.inventory.setItemStack(cursor);
            if (amount > 0 && locked != null) tank.setFluid(new FluidStack(locked, amount));
            if (locked != null) { this.locked = true; this.lockedFluid = new FluidStack(locked, 1); }
            handler.handleLocking(() -> lockedFluid, s -> { this.locked = s != null; this.lockedFluid = s; }, v -> { this.locked = v; if (!v) this.lockedFluid = null; }, () -> this.locked);
            handler.init("fluid:0", syncManager);
            Mockito.when(syncManager.isClient()).thenReturn(client); Mockito.when(syncManager.getPlayer()).thenReturn(player);
            Mockito.when(syncManager.getCursorItem()).thenAnswer(inv -> player.inventory.getItemStack());
            Mockito.doAnswer(inv -> { ItemStack s = inv.getArgument(0); setCursorCalls++; player.inventory.setItemStack(s); if (!client) emitted.add(encode(CURSOR_SYNC, b -> b.writeItemStack(s))); return null; }).when(syncManager).setCursorItem(Mockito.any());
        }
        private static Entry<Integer, byte[]> encode(int id, IPacketWriter writer) {
            PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
            try { writer.write(buf); } catch (IOException e) { throw new IllegalStateException(e); }
            byte[] bytes = new byte[buf.readableBytes()]; buf.readBytes(bytes);
            return new SimpleImmutableEntry<>(id, bytes);
        }
    }
}