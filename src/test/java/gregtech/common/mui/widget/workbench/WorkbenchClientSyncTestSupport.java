package gregtech.common.mui.widget.workbench;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.cover.Cover;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverHolder;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.common.covers.CoverCraftingTable;
import gregtech.common.metatileentities.electric.MetaTileEntityHull;
import gregtech.common.metatileentities.workbench.IWorkbenchHolder;
import gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.ItemSlotSH;
import com.cleanroommc.modularui.value.sync.ModularSyncManager;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.StringSyncValue;
import com.cleanroommc.modularui.widgets.slot.SlotGroup;
import io.netty.buffer.Unpooled;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

final class WorkbenchClientSyncTestSupport {

    private static Capability<IItemHandler> prevItemCap;
    private static Capability<CoverHolder> prevCoverCap;
    private static boolean capsSaved;

    private WorkbenchClientSyncTestSupport() {}

    @SuppressWarnings("unchecked")
    static void initCaps() {
        if (!capsSaved) {
            prevItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
            prevCoverCap = GregtechTileCapabilities.CAPABILITY_COVER_HOLDER;
            capsSaved = true;
        }
        if (GregtechTileCapabilities.CAPABILITY_COVER_HOLDER == null)
            GregtechTileCapabilities.CAPABILITY_COVER_HOLDER = Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
    }

    static void restoreCaps() {
        if (capsSaved) {
            GregtechTileCapabilities.CAPABILITY_COVER_HOLDER = prevCoverCap;
            ItemHandlerTestSupport.restoreItemHandlerCapability(prevItemCap);
            capsSaved = false;
        }
    }

    static SyncFixture openUiFixture(IWorkbenchHolder holder, boolean isClient, AtomicInteger forceSyncs) {
        PanelSyncManager probe = new PanelSyncManager(new ModularSyncManager(isClient), true);
        WorkbenchUI.createInventoryPage(holder, probe);
        var sync = (InventoryViewSyncHandler) probe.findSyncHandlerNullable("inventory_view", 0);
        var search = (StringSyncValue) probe.findSyncHandlerNullable("inventory_search", 0);
        InventoryViewHandler view = sync.getViewHandler();
        ModularSyncManager msm = new ModularSyncManager(isClient);
        PanelSyncManager psm = new PanelSyncManager(msm, true);
        SlotGroup group = new SlotGroup("connected_inventory", 8, true);
        psm.registerSlotGroup(group);
        psm.syncValue("inventory_view", sync);
        List<Integer> forcedSlots = new ArrayList<>();
        InventoryViewSlot[] slots = new InventoryViewSlot[48];
        for (int i = 0; i < 48; i++) {
            int slotIndex = i;
            slots[i] = (InventoryViewSlot) new InventoryViewSlot(view, i).slotGroup(group);
            psm.syncValue("vslot_" + i, new ItemSlotSH(slots[i]) {
                @Override public void forceSyncItem() {
                    forceSyncs.incrementAndGet(); forcedSlots.add(slotIndex); super.forceSyncItem();
                }
            });
        }
        new ModularContainer().construct(ItemHandlerTestSupport.createMinimalPlayer(), msm, new UISettings(), "main", null);
        msm.onOpen();
        return new SyncFixture(msm, view, sync, search, slots, forcedSlots);
    }

    static void deliverSyncView(InventoryViewSyncHandler sync, int backing, int rows, int scroll, int[] mapping) {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try { sync.writeSyncView(buf, backing, rows, scroll, mapping); sync.readOnClient(2, buf); } finally { buf.release(); }
    }

    static void deliverTeResize(IWorkbenchHolder holder, int size) {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            buf.writeVarInt(size);
            if (holder instanceof MetaTileEntityWorkbench wb) wb.receiveCustomData(GregtechDataCodes.UPDATE_CLIENT_HANDLER, buf);
            else if (holder instanceof CoverCraftingTable ct) ct.readCustomData(GregtechDataCodes.UPDATE_CLIENT_HANDLER, buf);
        } finally { buf.release(); }
    }

    static int[] linearMapping(int start, int total) {
        int[] mapping = new int[48];
        for (int i = 0; i < 48; i++) mapping[i] = start + i < total ? start + i : -1;
        return mapping;
    }

    static IWorkbenchHolder newClientHolder(boolean useCover) {
        if (!useCover) {
            var wb = new MetaTileEntityWorkbench(new ResourceLocation("gregtech", "test63_auth_wb"));
            wb.resizeClientConnectedInventory(0);
            return wb;
        }
        var def = new CoverDefinition(new ResourceLocation("gregtech", "test63_auth_ct"),
                (d, v, s) -> null, ItemStack.EMPTY);
        return new CoverCraftingTable(def, Mockito.mock(CoverHolder.class), EnumFacing.NORTH);
    }

    static IWorkbenchHolder placeServerHolder(World world, Map<BlockPos, TileEntity> tiles, boolean useCover) {
        TestHolder te = new TestHolder(world);
        tiles.put(BlockPos.ORIGIN, te);
        if (!useCover) {
            var wb = new MetaTileEntityWorkbench(new ResourceLocation("gregtech", "test63_auth_swb"));
            te.attach(wb);
            return wb;
        }
        CoverHost host = new CoverHost();
        te.attach(host);
        var def = new CoverDefinition(new ResourceLocation("gregtech", "test63_auth_sct"),
                (d, v, s) -> null, ItemStack.EMPTY);
        var cover = new CoverCraftingTable(def, host, EnumFacing.NORTH);
        host.attached = cover;
        return cover;
    }

    static World simpleWorld(Map<BlockPos, TileEntity> tiles) {
        EntityPlayer carrier = ItemHandlerTestSupport.createMinimalPlayer();
        return new World(null, carrier.world.getWorldInfo(), carrier.world.provider, carrier.world.profiler, false) {
            @Override protected IChunkProvider createChunkProvider() { return null; }
            @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return true; }
            @Override public TileEntity getTileEntity(@NotNull BlockPos pos) { return tiles.get(pos); }
        };
    }

    static TileEntity chestTile(IItemHandler handler) {
        return new TileEntity() {
            @Override public boolean hasCapability(@NotNull Capability<?> c, @Nullable EnumFacing f) {
                return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
            }
            @SuppressWarnings("unchecked") @Nullable @Override
            public <T> T getCapability(@NotNull Capability<T> c, @Nullable EnumFacing f) {
                return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? (T) handler : null;
            }
        };
    }

    static final class SyncFixture {
        final ModularSyncManager msm; final InventoryViewHandler view; final InventoryViewSyncHandler sync;
        final StringSyncValue search; final InventoryViewSlot[] slots; final List<Integer> forcedSlots;
        SyncFixture(ModularSyncManager msm, InventoryViewHandler view, InventoryViewSyncHandler sync,
                    StringSyncValue search, InventoryViewSlot[] slots, List<Integer> forcedSlots) {
            this.msm = msm; this.view = view; this.sync = sync;
            this.search = search; this.slots = slots; this.forcedSlots = forcedSlots;
        }
        void close() { msm.onClose(); msm.dispose(); }
    }

    private static final class CoverHost extends MetaTileEntityHull {
        Cover attached;
        CoverHost() { super(new ResourceLocation("gregtech", "test63_auth_hull"), 0); }
        @Override public Cover getCoverAtSide(EnumFacing side) { return side == EnumFacing.NORTH ? attached : null; }
    }

    private static final class TestHolder extends MetaTileEntityHolder {
        TestHolder(World world) { setWorld(world); setPos(BlockPos.ORIGIN); }
        void attach(MetaTileEntity mte) { setRawMetaTileEntity(mte); }
        @Override public @NotNull Block getBlockType() { return Blocks.AIR; }
        @Override public int getBlockMetadata() { return 0; }
    }
}
