package gregtech.common.metatileentities.storage;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.cover.Cover;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverHolder;
import gregtech.common.covers.CoverCraftingTable;
import gregtech.common.metatileentities.electric.MetaTileEntityHull;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.common.metatileentities.workbench.IWorkbenchHolder;
import gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench;
import gregtech.common.mui.widget.workbench.CraftingOutputSlot;
import gregtech.common.mui.widget.workbench.InventoryViewHandler;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.registries.IForgeRegistryModifiable;

import com.cleanroommc.modularui.utils.MouseData;
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import com.cleanroommc.modularui.widgets.slot.SlotGroup;
import io.netty.buffer.Unpooled;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.List;

final class WorkbenchLiveClickTestSupport {

    private static final int MOUSE_CLICK = 2;
    private static final ResourceLocation MILK_COOKIE = new ResourceLocation("minecraft", "test63_milk_cookie");
    private static Capability<CoverHolder> prevCoverCap;
    private static boolean coverCapSaved;

    private WorkbenchLiveClickTestSupport() {}

    @SuppressWarnings("unchecked")
    static void initCoverCap() {
        if (!coverCapSaved) { prevCoverCap = GregtechTileCapabilities.CAPABILITY_COVER_HOLDER; coverCapSaved = true; }
        if (GregtechTileCapabilities.CAPABILITY_COVER_HOLDER == null) {
            GregtechTileCapabilities.CAPABILITY_COVER_HOLDER = Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        }
    }

    static void restoreCoverCap() {
        if (coverCapSaved) { GregtechTileCapabilities.CAPABILITY_COVER_HOLDER = prevCoverCap; coverCapSaved = false; }
    }

    static void registerRecipes() {
        initCoverCap();
        register(MILK_COOKIE, new ItemStack(Items.COOKIE), Items.MILK_BUCKET, Items.SUGAR, Items.COAL);
    }

    static void unregisterRecipes() {
        if (ForgeRegistries.RECIPES instanceof IForgeRegistryModifiable<?> mod) mod.remove(MILK_COOKIE);
        restoreCoverCap();
    }

    private static void register(ResourceLocation id, ItemStack output, Item... inputs) {
        if (ForgeRegistries.RECIPES.containsKey(id)) return;
        NonNullList<Ingredient> list = NonNullList.create();
        for (Item item : inputs) list.add(Ingredient.fromItem(item));
        ForgeRegistries.RECIPES.register(new ShapelessRecipes("", output, list).setRegistryName(id));
    }

    static IWorkbenchHolder createHolder(QuantumTestWorld world, BlockPos pos, boolean useCover) {
        if (!useCover) {
            var bench = new MetaTileEntityWorkbench(new ResourceLocation("gregtech", "test63_bench"));
            world.place(pos, bench);
            return bench;
        }
        var host = new CoverHost();
        world.place(pos, host);
        var def = new CoverDefinition(new ResourceLocation("gregtech", "test63_cover"),
                (d, v, s) -> null, ItemStack.EMPTY);
        var cover = new CoverCraftingTable(def, host, EnumFacing.NORTH);
        host.attached = cover;
        return cover;
    }

    static void detachCover(IWorkbenchHolder holder) {
        ((CoverHost) ((CoverCraftingTable) holder).getCoverableView()).attached = null;
    }

    static void setGrid(IWorkbenchHolder holder, Item... inputs) {
        var grid = holder.getCraftingGrid();
        for (int i = 0; i < grid.getSlots(); i++) grid.setStackInSlot(i, i < inputs.length ? new ItemStack(inputs[i]) : ItemStack.EMPTY);
        holder.getCraftingRecipeLogic().updateCurrentRecipe();
    }

    static void setStickGrid(IWorkbenchHolder holder) {
        var grid = holder.getCraftingGrid();
        for (int i = 0; i < grid.getSlots(); i++) grid.setStackInSlot(i, ItemStack.EMPTY);
        grid.setStackInSlot(0, new ItemStack(Blocks.PLANKS));
        grid.setStackInSlot(3, new ItemStack(Blocks.PLANKS));
        holder.getCraftingRecipeLogic().updateCurrentRecipe();
    }

    static void fillInventory(IItemHandlerModifiable handler, int fromSlot, ItemStack filler) {
        for (int i = fromSlot; i < handler.getSlots(); i++) handler.setStackInSlot(i, filler.copy());
    }

    static void fillPlayerInventory(EntityPlayer player, int skipSlot) {
        for (int i = 0; i < player.inventory.mainInventory.size(); i++)
            player.inventory.setInventorySlotContents(i, i == skipSlot ? ItemStack.EMPTY : new ItemStack(Blocks.STONE, 64));
    }

    static int countItem(IItemHandler handler, Item item) {
        int total = 0;
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (!stack.isEmpty() && stack.getItem() == item) total += stack.getCount();
        }
        return total;
    }

    static ClickSession openSession(IWorkbenchHolder holder, boolean withConnectedShift) {
        EntityPlayer player = ItemHandlerTestSupport.createMinimalPlayer();
        holder.refreshInventoryCache();
        holder.getCraftingRecipeLogic().updateCurrentRecipe();

        List<SlotGroup> groups = new ArrayList<>();
        if (withConnectedShift) {
            var view = new InventoryViewHandler(holder::getConnectedInventory, 16, 4);
            var connectedGroup = new SlotGroup("connected_inventory", 4, 100, true);
            for (int i = 0; i < 16; i++) new ModularSlot(view, i).slotGroup(connectedGroup);
            groups.add(connectedGroup);
        }

        PanelSyncManager sync = Mockito.mock(PanelSyncManager.class);
        Mockito.when(sync.getPlayer()).thenReturn(player);
        Mockito.when(sync.getSlotGroups()).thenReturn(groups);
        Mockito.doAnswer(inv -> {
            player.inventory.setItemStack(((ItemStack) inv.getArgument(0)).copy());
            return null;
        }).when(sync).setCursorItem(Mockito.any());

        IntSyncValue amount = new IntSyncValue(holder::getItemsCrafted, holder::setItemsCrafted);
        amount.init("amount", sync);
        return new ClickSession(holder, player, OutputSlotBridge.create(amount, holder, sync));
    }

    static final class ClickSession {
        final IWorkbenchHolder holder;
        final EntityPlayer player;
        private final OutputSlotBridge.ServerHandler handler;

        ClickSession(IWorkbenchHolder holder, EntityPlayer player, OutputSlotBridge.ServerHandler handler) {
            this.holder = holder; this.player = player; this.handler = handler;
        }

        void click(boolean shift) {
            PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
            try {
                new MouseData(Side.CLIENT, 0, shift, false, false).writeToPacket(buf);
                handler.readOnServer(MOUSE_CLICK, buf);
            } finally { buf.release(); }
        }
    }

    private static final class CoverHost extends MetaTileEntityHull {
        Cover attached;
        CoverHost() { super(new ResourceLocation("gregtech", "test63_hull"), 0); }
        @Override public Cover getCoverAtSide(EnumFacing side) { return side == EnumFacing.NORTH ? attached : null; }
    }

    private static final class OutputSlotBridge extends CraftingOutputSlot {
        private OutputSlotBridge(IntSyncValue amount, IWorkbenchHolder holder) { super(amount, holder); }
        static ServerHandler create(IntSyncValue amount, IWorkbenchHolder holder, PanelSyncManager sync) {
            var sh = new ServerHandler(amount, holder);
            sh.init("output", sync);
            return sh;
        }
        private static final class ServerHandler extends CraftingSlotSH {
            ServerHandler(IntSyncValue amount, IWorkbenchHolder holder) { super(amount, holder); }
        }
    }
}
