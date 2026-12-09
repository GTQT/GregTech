package gregtech.common.mui.widget.workbench;

import gregtech.api.GregTechAPI;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.metatileentity.registry.MTEManager;
import gregtech.common.covers.CoverCraftingTable;
import gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.SPacketSetSlot;
import net.minecraft.network.play.server.SPacketWindowItems;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import com.cleanroommc.modularui.screen.ModularContainer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchPipelinedSyncAndChunkBorderTest {

    private static Capability<IItemHandler> previousItemCap;
    private static boolean[] previousNeaState;
    private static MTEManager previousMteManager;

    @BeforeAll
    static void bootstrap() {
        previousItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
        previousNeaState = WorkbenchTestHarness.disableNeaModCheck();
        previousMteManager = GregTechAPI.mteManager;
        if (GregTechAPI.mteManager == null) GregTechAPI.mteManager = MTEManager.getInstance();
    }

    @AfterAll
    static void tearDown() {
        GregTechAPI.mteManager = previousMteManager;
        WorkbenchTestHarness.restoreNeaModCheck(previousNeaState);
        ItemHandlerTestSupport.restoreItemHandlerCapability(previousItemCap);
    }

    @Test
    void twoAndThreeClickPipelinedPickupsConvergeClientAndServer() {
        SyncPair two = new SyncPair(10);
        two.clickBoth(0, 1);
        two.deliver();
        assertTrue(two.player.inventory.getItemStack().isEmpty());
        assertTrue(two.clientPlayer.inventory.getItemStack().isEmpty());
        assertEquals(10, two.clientPlayer.inventory.getStackInSlot(0).getCount());
        assertTrue(two.client.getSlot(0).getStack().isEmpty());
        SyncPair three = new SyncPair(7);
        three.player.inventory.setInventorySlotContents(1, new ItemStack(Items.IRON_INGOT, 16));
        three.clientPlayer.inventory.setInventorySlotContents(1, new ItemStack(Items.IRON_INGOT, 16));
        three.clickBoth(0, 1, 2);
        three.deliver();
        assertEquals(Items.IRON_INGOT, three.clientPlayer.inventory.getItemStack().getItem());
        assertEquals(16, three.clientPlayer.inventory.getItemStack().getCount());
        assertEquals(7, three.clientPlayer.inventory.getStackInSlot(0).getCount());
        assertTrue(three.clientPlayer.inventory.getStackInSlot(1).isEmpty());
    }

    @Test
    void interleavedDelayedPacketGhostPlacementHealsOnSubsequentPickup() {
        SyncPair s = new SyncPair(7);
        s.clientClick(0, 1);
        s.server.slotClick(0, 0, ClickType.PICKUP, s.player);
        s.deliver();
        s.clientClick(2);
        s.server.slotClick(1, 0, ClickType.PICKUP, s.player);
        s.server.slotClick(2, 0, ClickType.PICKUP, s.player);
        s.deliver();
        assertTrue(s.clientPlayer.inventory.getItemStack().isEmpty());
        assertEquals(7, s.clientPlayer.inventory.getStackInSlot(0).getCount());
        assertTrue(s.clientPlayer.inventory.getStackInSlot(1).isEmpty());
    }

    @Test
    void postArmedSwapThrowAndDropOutsideEmitAuthoritativeSync() {
        SyncPair s = new SyncPair(10).arm();
        s.player.inventory.setInventorySlotContents(0, new ItemStack(Items.EMERALD, 3));
        s.player.inventory.setInventorySlotContents(1, new ItemStack(Items.GOLD_INGOT, 4));
        s.player.inventory.setItemStack(ItemStack.EMPTY);
        s.server.slotClick(1, 0, ClickType.THROW, s.player);
        assertEquals(2, s.packets.size());
        assertEquals(2, ((SPacketSetSlot) s.packets.get(0)).getStack().getCount());
        s.packets.clear();
        s.player.inventory.setItemStack(new ItemStack(Items.EMERALD, 5));
        s.server.slotClick(-999, 0, ClickType.PICKUP, s.player);
        assertEquals(1, s.packets.size());
        assertTrue(((SPacketSetSlot) s.packets.get(0)).getStack().isEmpty());
        s.packets.clear();
        s.server.slotClick(1, 1, ClickType.SWAP, s.player);
        assertTrue(s.packets.stream().anyMatch(SPacketWindowItems.class::isInstance));
        assertTrue(s.packets.stream().anyMatch(p -> p instanceof SPacketSetSlot x && x.getWindowId() == -1));
        assertEquals(Items.GOLD_INGOT, s.player.inventory.getStackInSlot(0).getItem());
    }

    @Test
    void postArmedNonViewQuickCraftAndCloneEmitAuthoritativeSync() {
        SyncPair s = new SyncPair(10).arm();
        s.player.inventory.setItemStack(new ItemStack(Items.EMERALD, 4));
        s.server.slotClick(-999, 0, ClickType.QUICK_CRAFT, s.player);
        s.server.slotClick(1, 1, ClickType.QUICK_CRAFT, s.player);
        s.server.slotClick(2, 1, ClickType.QUICK_CRAFT, s.player);
        s.server.slotClick(-999, 2, ClickType.QUICK_CRAFT, s.player);
        assertTrue(s.packets.stream().anyMatch(SPacketWindowItems.class::isInstance));
        assertTrue(s.packets.stream().anyMatch(p -> p instanceof SPacketSetSlot x && x.getWindowId() == -1));
        s.packets.clear();
        s.player.capabilities.isCreativeMode = true;
        s.player.inventory.setItemStack(ItemStack.EMPTY);
        s.server.slotClick(1, 0, ClickType.CLONE, s.player);
        assertEquals(1, s.packets.size());
        assertEquals(-1, ((SPacketSetSlot) s.packets.get(0)).getWindowId());
        assertEquals(Items.EMERALD, ((SPacketSetSlot) s.packets.get(0)).getStack().getItem());
    }

    @Test
    void chunkBorderWorkbenchAndCoverSkipUnloadedNeighborWithoutGetTileEntity() {
        BlockPos center = new BlockPos(15, 64, 0);
        World borderWorld = chunkBorderWorld(center.west());
        MetaTileEntityWorkbench wb = new MetaTileEntityWorkbench(new ResourceLocation("gregtech", "wb_border"));
        new MetaTileEntityHolder() {
            { setWorld(borderWorld); setPos(center); setRawMetaTileEntity(wb); }
            @Override public @NotNull Block getBlockType() { return Blocks.AIR; }
            @Override public int getBlockMetadata() { return 0; }
        };
        wb.getAvailableHandlers();
        assertEquals(27, wb.getConnectedInventory().getSlots());
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "ct_border"), (d, v, s) -> null, ItemStack.EMPTY);
        CoverableView view = Mockito.mock(CoverableView.class);
        Mockito.when(view.getWorld()).thenReturn(borderWorld);
        Mockito.when(view.getPos()).thenReturn(center);
        CoverCraftingTable cover = new CoverCraftingTable(def, view, EnumFacing.NORTH);
        cover.getAvailableHandlers();
        assertEquals(27, cover.getConnectedInventory().getSlots());
    }

    private static final class SyncPair {
        final List<Packet<?>> packets = new ArrayList<>();
        final EntityPlayerMP player = WorkbenchTestHarness.createServerPlayer(packets, false);
        final EntityPlayer clientPlayer = ItemHandlerTestSupport.createMinimalPlayer();
        final WorkbenchContainer server;
        final ModularContainer client;
        SyncPair(int diamonds) {
            this.server = WorkbenchTestHarness.createContainer(player, WorkbenchTestHarness.viewSlot(new ItemHandlerTestSupport.OversizedChestStub(Items.DIAMOND, diamonds)));
            this.client = WorkbenchTestHarness.clientMirror(clientPlayer, diamonds);
        }
        SyncPair arm() { server.slotClick(0, 0, ClickType.PICKUP, player); packets.clear(); return this; }
        void clientClick(int... slots) { for (int id : slots) client.slotClick(id, 0, ClickType.PICKUP, clientPlayer); }
        void clickBoth(int... slots) { clientClick(slots); for (int id : slots) server.slotClick(id, 0, ClickType.PICKUP, player); }
        void deliver() { WorkbenchTestHarness.applyPackets(client, clientPlayer.inventory, packets); packets.clear(); }
    }

    private static World chunkBorderWorld(BlockPos loadedPos) {
        EntityPlayer c = ItemHandlerTestSupport.createMinimalPlayer();
        IItemHandler h = new ItemStackHandler(27);
        TileEntity chest = new TileEntity() {
            @Override public boolean hasCapability(@NotNull Capability<?> cap, @Nullable EnumFacing f) { return cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY; }
            @SuppressWarnings("unchecked") @Nullable @Override public <T> T getCapability(@NotNull Capability<T> cap, @Nullable EnumFacing f) {
                return cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? (T) h : null;
            }
        };
        return new World(null, c.world.getWorldInfo(), c.world.provider, c.world.profiler, false) {
            @Override protected IChunkProvider createChunkProvider() { return null; }
            @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return x == 0 && z == 0; }
            @Override public TileEntity getTileEntity(@NotNull BlockPos p) {
                if ((p.getX() >> 4) != 0 || (p.getZ() >> 4) != 0) throw new AssertionError("Unloaded: " + p);
                return loadedPos.equals(p) ? chest : null;
            }
        };
    }
}
