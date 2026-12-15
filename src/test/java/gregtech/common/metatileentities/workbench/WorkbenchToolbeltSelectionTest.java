package gregtech.common.metatileentities.workbench;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.impl.GTFluidHandlerItemStack;
import gregtech.api.items.toolitem.ItemGTTool;
import gregtech.api.items.toolitem.ItemGTToolbelt;
import gregtech.api.items.toolitem.ToolDefinitionBuilder;
import gregtech.api.network.INetworkHandler;
import gregtech.common.crafting.GTShapedOreRecipe;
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

class WorkbenchToolbeltSelectionTest {

    private static Capability<IItemHandler> prevItemCap; private static Capability<IFluidHandlerItem> prevFluidCap;
    private static TestHammerItem hammerItem; private static TestToolbeltItem beltItem;
    private static Item fluidCellItem; private static Fluid testWater;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void setUpClass() {
        Bootstrap.register();
        prevItemCap = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
        if (prevItemCap == null) CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        prevFluidCap = CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
        if (prevFluidCap == null) CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY = Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        testWater = RecipeUnitTestFixtures.testFluid("gt64c_water");
        hammerItem = new TestHammerItem(); beltItem = new TestToolbeltItem();
        fluidCellItem = new Item() {
            { setMaxStackSize(16); }
            @Override public boolean hasContainerItem(@NotNull ItemStack s) { return true; }
            @Override public ICapabilityProvider initCapabilities(@NotNull ItemStack s, @Nullable NBTTagCompound n) { return new GTFluidHandlerItemStack(s, 4_000); }
        };
    }

    @AfterAll
    static void tearDownClass() { CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = prevItemCap; CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY = prevFluidCap; }

    @Test
    void normalCraftingAndDirectToolLookupStayIsolatedFromWorkbenchFilter() {
        OreIngredient oreIng = hammerIngredient();
        ItemStack original = belt(511, 0), normalCopy = original.copy();
        assertTrue(ItemGTToolbelt.checkIngredientAgainstToolbelt(normalCopy, oreIng));
        assertEquals(0, beltItem.getSelectedSlot(normalCopy));
        assertTrue(beltItem.supportsTool(normalCopy, hammer(511)));

        ItemStack wbCopy = original.copy();
        beltItem.configureCraftingSelection(wbCopy, t -> CraftingRecipeLogic.hasSufficientToolDurability(t, 1), true);
        assertTrue(ItemGTToolbelt.checkIngredientAgainstToolbelt(wbCopy, oreIng));
        assertEquals(1, beltItem.getSelectedSlot(wbCopy)); assertEquals(-1, beltItem.getSelectedSlot(original));
        ItemStack recopied = wbCopy.copy();
        assertTrue(ItemGTToolbelt.checkIngredientAgainstToolbelt(recopied, oreIng));
        assertEquals(0, beltItem.getSelectedSlot(recopied));
        beltItem.configureCraftingSelection(ItemStack.EMPTY, t -> false, true);
    }

    @Test
    void fluidRecipeGetRemainingItemsRematchKeepsEligibleToolbeltSlot() {
        ItemStack water1k = cell(1_000);
        IRecipe recipe = new GTShapedOreRecipe(false, new ResourceLocation("gregtech", "gt64c_fluid_belt"),
                new ItemStack(Items.PAPER), "HF", 'H', hammerIngredient(), 'F', water1k);
        ItemStackHandler inv = new ItemStackHandler(4); inv.setStackInSlot(0, belt(511, 0)); inv.setStackInSlot(1, cell(2_000));
        CraftingRecipeLogic logic = logicWithRecipe(inv, matrixOf(hammer(0), water1k), recipe);
        assertEquals(Items.PAPER, logic.consumeRecipeItemsWithAcceptance(null, null, null).getItem());
        ItemStack returnedBelt = inv.getStackInSlot(0);
        assertEquals(511, beltItem.getToolInSlot(returnedBelt, 0).getItemDamage());
        assertEquals(2, beltItem.getToolInSlot(returnedBelt, 1).getItemDamage());
        FluidStack remFluid = inv.getStackInSlot(1).getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null).drain(Integer.MAX_VALUE, false);
        assertEquals(1_000, remFluid.amount);
        ItemStack postCraft = returnedBelt.copy();
        assertTrue(ItemGTToolbelt.checkIngredientAgainstToolbelt(postCraft, hammerIngredient()));
        assertEquals(0, beltItem.getSelectedSlot(postCraft));
    }

    @Test
    void previewAndSubstituteEmitNoSelectionPacketsAndPreserveSourceBelt() {
        INetworkHandler prevNet = GregTechAPI.networkHandler, mockNet = Mockito.mock(INetworkHandler.class);
        GregTechAPI.networkHandler = mockNet;
        try {
            ItemStackHandler inv = new ItemStackHandler(4); inv.setStackInSlot(0, belt(511, 0)); inv.setStackInSlot(1, new ItemStack(Blocks.STONE, 2));
            CraftingRecipeLogic logic = cobbleLogic(inv, "gt64c_cobble");
            logic.updateSlotMap(0, 0); logic.detectAndSendChanges(false);
            assertTrue(logic.canCraftDirectlyInstead());
            ItemStack sub = logic.findSubstitute(0, hammer(0));
            assertEquals(beltItem, sub.getItem()); assertEquals(1, beltItem.getSelectedSlot(sub));
            assertTrue(ItemGTToolbelt.checkIngredientAgainstToolbelt(sub, hammerIngredient()));
            assertEquals(0, beltItem.getSelectedSlot(sub));
            assertEquals(-1, beltItem.getSelectedSlot(inv.getStackInSlot(0)));
            assertEquals(511, beltItem.getToolInSlot(inv.getStackInSlot(0), 0).getItemDamage());
            assertEquals(0, beltItem.getToolInSlot(inv.getStackInSlot(0), 1).getItemDamage());
            Mockito.verifyNoInteractions(mockNet);
        } finally { GregTechAPI.networkHandler = prevNet; }
    }

    @Test
    void nonTxSubstituteRejectsExhaustedBeltWithoutMutatingSource() {
        ItemStackHandler inv = new ItemStackHandler(4); inv.setStackInSlot(0, belt(511, 511)); inv.setStackInSlot(1, new ItemStack(Blocks.STONE, 1));
        CraftingRecipeLogic logic = cobbleLogic(inv, "gt64c_exhausted");
        logic.detectAndSendChanges(false);
        assertTrue(logic.findSubstitute(0, hammer(0)).isEmpty()); assertFalse(logic.canCraftDirectlyInstead());
        assertEquals(-1, beltItem.getSelectedSlot(inv.getStackInSlot(0)));
    }

    private static CraftingRecipeLogic cobbleLogic(ItemStackHandler inv, String id) {
        IRecipe r = new GTShapedOreRecipe(false, new ResourceLocation("gregtech", id),
                new ItemStack(Blocks.COBBLESTONE), "H", "S", 'H', hammerIngredient(), 'S', new ItemStack(Blocks.STONE));
        return logicWithRecipe(inv, matrixOf(hammer(0), ItemStack.EMPTY, ItemStack.EMPTY, new ItemStack(Blocks.STONE)), r);
    }

    private static CraftingRecipeLogic logicWithRecipe(ItemStackHandler inv, ItemStackHandler grid, IRecipe recipe) {
        CraftingRecipeLogic logic = logicWithCached(inv, grid, recipe);
        logic.executeChainStep(new ChainStep(MemorizedRecipe.createVirtual(
                CraftingRecipeLogic.wrapHandler(new ItemStackHandler(9)), ItemStack.EMPTY), null, 1), null);
        return logic;
    }

    private static OreIngredient hammerIngredient() {
        return new OreIngredient("gt64c_hammer") {
            @Override public boolean apply(@Nullable ItemStack in) { return in != null && (ItemGTToolbelt.checkIngredientAgainstToolbelt(in, this) || in.getItem() == hammerItem); }
        };
    }

    private static ItemStack hammer(int dmg) { ItemStack s = new ItemStack(hammerItem); s.setItemDamage(dmg); return s; }
    private static ItemStack belt(int d0, int d1) {
        ItemStack b = new ItemStack(beltItem); IItemHandler c = b.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        c.insertItem(0, hammer(d0), false); c.insertItem(1, hammer(d1), false); return b;
    }
    private static ItemStack cell(int mb) {
        ItemStack s = new ItemStack(fluidCellItem);
        s.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null).fill(new FluidStack(testWater, mb), true); return s;
    }

    private static final class TestToolbeltItem extends ItemGTToolbelt {
        TestToolbeltItem() { super("minecraft", "gt64c_belt", () -> ItemStack.EMPTY); }
        @Override public boolean isDamaged(@NotNull ItemStack s) { return false; }
        @Override public int getDamage(@NotNull ItemStack s) { return 0; }
        @Override public int getMaxDamage(@NotNull ItemStack s) { return 0; }
        @Override public ICapabilityProvider initCapabilities(@NotNull ItemStack s, NBTTagCompound nbt) { return new TestBeltProvider(); }
    }

    private static final class TestBeltProvider implements ICapabilityProvider, INBTSerializable<NBTTagCompound> {
        private final ItemGTToolbelt.ToolStackHandler handler = new ItemGTToolbelt.ToolStackHandler(4) {
            @Override public boolean isItemValid(int slot, @NotNull ItemStack st) { return true; }
        };
        @Override public boolean hasCapability(@NotNull Capability<?> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY; }
        @SuppressWarnings("unchecked") @Override public <T> T getCapability(@NotNull Capability<T> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? (T) handler : null; }
        @Override public NBTTagCompound serializeNBT() {
            NBTTagCompound t = new NBTTagCompound(); t.setInteger("Sel", handler.getSelectedSlot());
            for (int i = 0; i < handler.getSlots(); i++) { ItemStack s = handler.getStackInSlot(i); t.setInteger("D" + i, s.isEmpty() ? -1 : s.getItemDamage()); }
            return t;
        }
        @Override public void deserializeNBT(NBTTagCompound n) {
            handler.setSelectedSlot(n.hasKey("Sel") ? n.getInteger("Sel") : -1);
            for (int i = 0; i < handler.getSlots(); i++) { int d = n.hasKey("D" + i) ? n.getInteger("D" + i) : -1; handler.setStackInSlot(i, d < 0 ? ItemStack.EMPTY : hammer(d)); }
        }
    }

    private static final class TestHammerItem extends ItemGTTool {
        TestHammerItem() { super("minecraft", "gt64c_hammer", -1, new ToolDefinitionBuilder().crafting().damagePerCraftingAction(2).build(), null, false, Collections.singleton("hammer"), null, Collections.emptyList(), () -> ItemStack.EMPTY); }
        @Override public boolean hasContainerItem(@NotNull ItemStack s) { return true; }
        @Override public @NotNull ItemStack getContainerItem(@NotNull ItemStack s) { int n = getDamage(s) + 2; return n > 511 ? ItemStack.EMPTY : hammer(n); }
        @Override public int getMaxDamage(@NotNull ItemStack s) { return 511; }
        @Override public int getDamage(@NotNull ItemStack s) { return s.hasTagCompound() ? s.getTagCompound().getInteger("Damage") : 0; }
        @Override public void setDamage(@NotNull ItemStack s, int d) { s.setTagCompound(s.hasTagCompound() ? s.getTagCompound() : new NBTTagCompound()); s.getTagCompound().setInteger("Damage", d); }
    }
}
