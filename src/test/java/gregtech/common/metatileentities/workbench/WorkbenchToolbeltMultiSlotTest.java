package gregtech.common.metatileentities.workbench;

import gregtech.api.capability.impl.GTFluidHandlerItemStack;
import gregtech.api.items.toolitem.ItemGTTool;
import gregtech.api.items.toolitem.ItemGTToolbelt;
import gregtech.api.items.toolitem.ToolDefinitionBuilder;
import gregtech.common.crafting.GTShapedOreRecipe;
import gregtech.common.crafting.GTShapelessOreRecipe;
import gregtech.common.metatileentities.workbench.CraftingChainSolver.ChainStep;
import gregtech.common.metatileentities.workbench.CraftingRecipeMemory.MemorizedRecipe;
import gregtech.testutil.RecipeUnitTestFixtures;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.INBTSerializable;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.oredict.OreIngredient;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import java.util.Collections;
import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.logicWithCached;
import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.matrixOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchToolbeltMultiSlotTest {

    private static Capability<IItemHandler> prevItemCap; private static Capability<IFluidHandlerItem> prevFluidCap;
    static TestToolItem hammerItem, fileItem; static TestToolbeltItem beltItem;
    private static Item fluidCellItem; private static Fluid testWater;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void setUpClass() {
        Bootstrap.register();
        prevItemCap = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
        if (prevItemCap == null) CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        prevFluidCap = CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
        if (prevFluidCap == null) CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY = Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        testWater = RecipeUnitTestFixtures.testFluid("gt64c_c_water");
        hammerItem = new TestToolItem("gt64c_c_hammer", 2, "hammer"); fileItem = new TestToolItem("gt64c_c_file", 4, "file");
        beltItem = new TestToolbeltItem();
        fluidCellItem = new Item() {
            { setMaxStackSize(16); }
            @Override public boolean hasContainerItem(@NotNull ItemStack s) { return true; }
            @Override public ICapabilityProvider initCapabilities(@NotNull ItemStack s, @Nullable NBTTagCompound n) { return new GTFluidHandlerItemStack(s, 4_000); }
        };
    }

    @AfterAll
    static void tearDownClass() { CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = prevItemCap; CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY = prevFluidCap; }

    @Test
    void fluidShapelessRecipeAlignsMultiBeltHammerFileAndDrainsWater() {
        ItemStack water1k = cell(1_000);
        IRecipe recipe = new GTShapelessOreRecipe(false, new ResourceLocation("gregtech", "gt64c_fluid_shapeless"),
                new ItemStack(Items.PAPER), toolIng(hammerItem, "gt64c_c_h"), toolIng(fileItem, "gt64c_c_f"), water1k);
        ItemStackHandler inv = new ItemStackHandler(4);
        inv.setStackInSlot(0, belt(tool(hammerItem, 511), tool(hammerItem, 0), tool(fileItem, 0)));
        inv.setStackInSlot(1, belt(tool(hammerItem, 511), tool(hammerItem, 0), tool(fileItem, 0)));
        inv.setStackInSlot(2, cell(2_000));
        CraftingRecipeLogic logic = logicWithRecipe(inv, matrixOf(tool(hammerItem, 0), tool(fileItem, 0), water1k), recipe);

        assertEquals(Items.PAPER, logic.consumeRecipeItemsWithAcceptance(null, null, null).getItem());
        ItemStack b0 = inv.getStackInSlot(0), b1 = inv.getStackInSlot(1);
        assertEquals(511, beltItem.getToolInSlot(b0, 0).getItemDamage());
        assertEquals(511, beltItem.getToolInSlot(b1, 0).getItemDamage());
        int totalHammerDmg = beltItem.getToolInSlot(b0, 1).getItemDamage() + beltItem.getToolInSlot(b1, 1).getItemDamage();
        int totalFileDmg = beltItem.getToolInSlot(b0, 2).getItemDamage() + beltItem.getToolInSlot(b1, 2).getItemDamage();
        assertEquals(2, totalHammerDmg, "Total hammer damage across both belts");
        assertEquals(4, totalFileDmg, "Total file damage across both belts");
        FluidStack rem = inv.getStackInSlot(2).getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)
                .drain(Integer.MAX_VALUE, false);
        assertEquals(1_000, rem.amount);
    }

    @Test
    void publicFindSubstituteSkipsExhaustedBeltAndClearsTransientState() {
        OreIngredient hammerIng = toolIng(hammerItem, "gt64c_c_h");
        IRecipe recipe = new GTShapedOreRecipe(false, new ResourceLocation("gregtech", "gt64c_c_sub"),
                new ItemStack(Blocks.COBBLESTONE), "H", "S", 'H', hammerIng, 'S', new ItemStack(Blocks.STONE));
        ItemStackHandler inv = new ItemStackHandler(4);
        inv.setStackInSlot(0, belt(tool(hammerItem, 511), tool(hammerItem, 511)));
        inv.setStackInSlot(1, belt(tool(hammerItem, 511), tool(hammerItem, 0)));
        inv.setStackInSlot(2, new ItemStack(Blocks.STONE, 1));
        CraftingRecipeLogic logic = logicWithRecipe(inv,
                matrixOf(tool(hammerItem, 0), ItemStack.EMPTY, ItemStack.EMPTY, new ItemStack(Blocks.STONE)), recipe);
        logic.detectAndSendChanges(false);

        ItemStack sub = logic.findSubstitute(0, tool(hammerItem, 0));
        assertFalse(sub.isEmpty(), "Expected eligible second belt");
        assertEquals(beltItem, sub.getItem());
        assertEquals(1, beltItem.getSelectedSlot(sub));
        assertEquals(-1, beltItem.getSelectedSlot(inv.getStackInSlot(0)));
        assertEquals(-1, beltItem.getSelectedSlot(inv.getStackInSlot(1)));
        assertTrue(ItemGTToolbelt.checkIngredientAgainstToolbelt(sub, hammerIng));
        assertEquals(0, beltItem.getSelectedSlot(sub), "Returned substitute must not leak craftingFilter");
    }

    static CraftingRecipeLogic logicWithRecipe(ItemStackHandler inv, ItemStackHandler grid, IRecipe recipe) {
        CraftingRecipeLogic logic = logicWithCached(inv, grid, recipe);
        logic.executeChainStep(new ChainStep(MemorizedRecipe.createVirtual(
                CraftingRecipeLogic.wrapHandler(new ItemStackHandler(9)), ItemStack.EMPTY), null, 1), null);
        return logic;
    }

    static OreIngredient toolIng(Item item, String name) {
        return new OreIngredient(name) {
            @Override public boolean apply(@Nullable ItemStack in) {
                return in != null && (ItemGTToolbelt.checkIngredientAgainstToolbelt(in, this) || in.getItem() == item);
            }
        };
    }

    static ItemStack tool(TestToolItem item, int dmg) {
        ItemStack s = new ItemStack(item); s.setItemDamage(dmg); return s;
    }

    static ItemStack belt(ItemStack... tools) {
        ItemStack b = new ItemStack(beltItem);
        IItemHandler cap = b.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        for (int i = 0; i < tools.length; i++) cap.insertItem(i, tools[i], false);
        return b;
    }

    private static ItemStack cell(int mb) {
        ItemStack s = new ItemStack(fluidCellItem);
        s.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null).fill(new FluidStack(testWater, mb), true);
        return s;
    }

    static final class TestToolbeltItem extends ItemGTToolbelt {
        TestToolbeltItem() { super("minecraft", "gt64c_c_belt", () -> ItemStack.EMPTY); }
        @Override public boolean isDamaged(@NotNull ItemStack s) { return false; }
        @Override public int getDamage(@NotNull ItemStack s) { return 0; }
        @Override public int getMaxDamage(@NotNull ItemStack s) { return 0; }
        @Override public ICapabilityProvider initCapabilities(@NotNull ItemStack s, NBTTagCompound nbt) { return new TestBeltProvider(); }
    }

    private static final class TestBeltProvider implements ICapabilityProvider, INBTSerializable<NBTTagCompound> {
        private final ItemGTToolbelt.ToolStackHandler h = new ItemGTToolbelt.ToolStackHandler(4) {
            @Override public boolean isItemValid(int slot, @NotNull ItemStack st) { return true; }
        };
        @Override public boolean hasCapability(@NotNull Capability<?> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY; }
        @SuppressWarnings("unchecked") @Override public <T> T getCapability(@NotNull Capability<T> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? (T) h : null; }
        @Override public NBTTagCompound serializeNBT() {
            NBTTagCompound t = new NBTTagCompound(); t.setInteger("Sel", h.getSelectedSlot());
            for (int i = 0; i < h.getSlots(); i++) {
                ItemStack s = h.getStackInSlot(i);
                t.setInteger("K" + i, s.isEmpty() ? 0 : (s.getItem() == hammerItem ? 1 : 2));
                t.setInteger("D" + i, s.isEmpty() ? -1 : s.getItemDamage());
            }
            return t;
        }
        @Override public void deserializeNBT(NBTTagCompound n) {
            h.setSelectedSlot(n.hasKey("Sel") ? n.getInteger("Sel") : -1);
            for (int i = 0; i < h.getSlots(); i++) {
                int k = n.getInteger("K" + i), d = n.getInteger("D" + i);
                h.setStackInSlot(i, k == 0 ? ItemStack.EMPTY : tool(k == 1 ? hammerItem : fileItem, d));
            }
        }
    }

    static final class TestToolItem extends ItemGTTool {
        private final int cost;
        TestToolItem(String id, int cost, String cls) {
            super("minecraft", id, -1, new ToolDefinitionBuilder().crafting().damagePerCraftingAction(cost).build(),
                    null, false, Collections.singleton(cls), null, Collections.emptyList(), () -> ItemStack.EMPTY);
            this.cost = cost;
        }
        @Override public boolean hasContainerItem(@NotNull ItemStack s) { return true; }
        @Override public @NotNull ItemStack getContainerItem(@NotNull ItemStack s) { int n = getDamage(s) + cost; return n > 511 ? ItemStack.EMPTY : tool(this, n); }
        @Override public int getMaxDamage(@NotNull ItemStack s) { return 511; }
        @Override public int getDamage(@NotNull ItemStack s) { return s.hasTagCompound() ? s.getTagCompound().getInteger("Damage") : 0; }
        @Override public void setDamage(@NotNull ItemStack s, int d) { s.setTagCompound(s.hasTagCompound() ? s.getTagCompound() : new NBTTagCompound()); s.getTagCompound().setInteger("Damage", d); }
    }
}
