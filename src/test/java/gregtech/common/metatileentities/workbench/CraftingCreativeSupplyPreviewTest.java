package gregtech.common.metatileentities.workbench;

import gregtech.api.items.toolitem.ItemGTToolbelt;
import gregtech.common.metatileentities.workbench.CraftingChainSolver.ChainResult;

import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.crafting.IShapedRecipe;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.oredict.OreIngredient;
import net.minecraftforge.registries.IForgeRegistryEntry;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;

import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.logicWithCached;
import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.matrixOf;
import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.shapeless;
import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.stepOf;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CraftingCreativeSupplyPreviewTest {

    private static Capability<IItemHandler> prevItemCap;
    private static TestBelt beltItem;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
        prevItemCap = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
        if (prevItemCap == null) {
            CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        }
        beltItem = new TestBelt();
    }

    @AfterAll
    static void tearDown() {
        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = prevItemCap;
    }

    @Test
    void creativeSupply64IsNotMarkedMissingInPreviewAndNormalControlsStayAccurate() {
        ItemStack oak = new ItemStack(Blocks.PLANKS, 1, 0);
        ItemStack birch = new ItemStack(Blocks.PLANKS, 1, 2);
        ItemStack sticks = new ItemStack(Items.STICK, 2);
        Ingredient wood = Ingredient.fromStacks(oak, birch);
        IRecipe recipe = new ShapedRecipes("", 1, 2, NonNullList.from(Ingredient.EMPTY, wood, wood), sticks);
        ChainResult plan = new ChainResult(Collections.singletonList(stepOf(recipe, sticks, oak, oak)),
                Collections.singletonMap(oak, 2), false);

        CraftingRecipeLogic creative64 = logicWithCached(creativeHandler(birch, 64), matrixOf(oak, oak), recipe);
        creative64.refreshStackMap();
        assertFalse(creative64.missingTargetIngredient(plan));

        CraftingRecipeLogic creative1 = logicWithCached(creativeHandler(birch, 1), matrixOf(oak, oak), recipe);
        creative1.refreshStackMap();
        assertTrue(creative1.missingTargetIngredient(plan));

        CraftingRecipeLogic norm2 = logicWithCached(matrixOf(new ItemStack(Blocks.PLANKS, 2, 2)), matrixOf(oak, oak), recipe);
        norm2.refreshStackMap();
        assertFalse(norm2.missingTargetIngredient(plan));

        CraftingRecipeLogic norm1 = logicWithCached(matrixOf(birch), matrixOf(oak, oak), recipe);
        norm1.refreshStackMap();
        assertTrue(norm1.missingTargetIngredient(plan));
    }

    @Test
    void dualMatchToolbeltOreCountIsIndependentOfBeltSlotOrder() {
        NonNullList<ItemStack> planksOre = OreDictionary.getOres("plankWood");
        ItemStack beltEntry = new ItemStack(beltItem);
        planksOre.add(beltEntry);
        try {
            OreIngredient dual = new OreIngredient("plankWood");
            ItemStack out = new ItemStack(Items.DIAMOND);
            IRecipe recipe = new ShapedRecipes("", 1, 2, NonNullList.from(Ingredient.EMPTY, dual, dual), out);
            ChainResult plan = new ChainResult(
                    Collections.singletonList(stepOf(recipe, out, new ItemStack(beltItem), new ItemStack(beltItem))),
                    Collections.singletonMap(new ItemStack(beltItem), 2), false);

            ItemStack emptyBelt = new ItemStack(beltItem);
            ItemStack loadedBelt = new ItemStack(beltItem);
            loadedBelt.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null)
                    .insertItem(0, new ItemStack(Blocks.PLANKS), false);
            assertTrue(beltItem.supportsIngredient(loadedBelt.copy(), dual));
            assertFalse(beltItem.supportsIngredient(emptyBelt.copy(), dual));
            assertTrue(dual.apply(emptyBelt.copy()));

            CraftingRecipeLogic loadedFirst = logicWithCached(matrixOf(loadedBelt, emptyBelt), matrixOf(emptyBelt, emptyBelt), recipe);
            loadedFirst.refreshStackMap();
            assertFalse(loadedFirst.missingTargetIngredient(plan));

            CraftingRecipeLogic emptyFirst = logicWithCached(matrixOf(emptyBelt, loadedBelt), matrixOf(emptyBelt, emptyBelt), recipe);
            emptyFirst.refreshStackMap();
            assertFalse(emptyFirst.missingTargetIngredient(plan));
        } finally {
            planksOre.remove(beltEntry);
        }
    }

    @Test
    void customIShapedRecipeSubclassIsNotPreFilteredByLayer2() {
        ItemStack coal = new ItemStack(Items.COAL);
        ItemStack stick = new ItemStack(Items.STICK);
        ItemStack iron = new ItemStack(Items.IRON_INGOT);
        ItemStack gold = new ItemStack(Items.GOLD_INGOT);
        ItemStack out = new ItemStack(Items.DIAMOND);
        IRecipe makeStick = shapeless(stick, Ingredient.fromStacks(coal));
        IRecipe dynamicShaped = new DynamicShapedRecipe(out, stick, iron, gold);
        ItemStackHandler inv = matrixOf(coal, gold);
        CraftingRecipeLogic logic = logicWithCached(inv, matrixOf(stick, iron), dynamicShaped);
        logic.refreshStackMap();
        ChainResult plan = new ChainResult(
                Arrays.asList(stepOf(makeStick, stick, coal), stepOf(dynamicShaped, out, stick, iron)),
                Collections.singletonMap(iron, 1), false);
        assertTrue(logic.trySubstituteChain(plan, null).canExecute);
    }

    private static ItemStackHandler creativeHandler(ItemStack template, int itemsPerCycle) {
        ItemStackHandler handler = new ItemStackHandler(1) {
            @Override public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
                if (slot != 0 || amount <= 0) return ItemStack.EMPTY;
                ItemStack copy = template.copy(); copy.setCount(Math.min(amount, itemsPerCycle)); return copy;
            }
        };
        handler.setStackInSlot(0, template.copy());
        return handler;
    }

    private static final class TestBelt extends ItemGTToolbelt {
        TestBelt() { super("minecraft", "gt62_dual_belt", () -> ItemStack.EMPTY); }
        @Override public boolean isDamaged(@NotNull ItemStack s) { return false; }
        @Override public int getDamage(@NotNull ItemStack s) { return 0; }
        @Override public int getMaxDamage(@NotNull ItemStack s) { return 0; }
        @Override public ICapabilityProvider initCapabilities(@NotNull ItemStack s, NBTTagCompound nbt) {
            ToolStackHandler h = new ToolStackHandler(2) { @Override public boolean isItemValid(int slot, @NotNull ItemStack st) { return true; } };
            return new ICapabilitySerializable<NBTTagCompound>() {
                @Override public boolean hasCapability(@NotNull Capability<?> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY; }
                @SuppressWarnings("unchecked") @Override public <T> T getCapability(@NotNull Capability<T> c, @Nullable EnumFacing f) { return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? (T) h : null; }
                @Override public NBTTagCompound serializeNBT() { return h.serializeNBT(); }
                @Override public void deserializeNBT(NBTTagCompound tag) { h.deserializeNBT(tag.copy()); }
            };
        }
    }

    private static final class DynamicShapedRecipe extends IForgeRegistryEntry.Impl<IRecipe> implements IShapedRecipe {
        private final ItemStack output, first, nominal, dynamicSub;
        private int calls;
        DynamicShapedRecipe(ItemStack output, ItemStack first, ItemStack nominal, ItemStack dynamicSub) {
            this.output = output; this.first = first; this.nominal = nominal; this.dynamicSub = dynamicSub;
        }
        @Override public int getRecipeWidth() { return 2; }
        @Override public int getRecipeHeight() { return 1; }
        @Override public boolean canFit(int w, int h) { return w >= 2 && h >= 1; }
        @Override public @NotNull ItemStack getRecipeOutput() { return output; }
        @Override public @NotNull ItemStack getCraftingResult(@NotNull InventoryCrafting inv) { return output.copy(); }
        @Override public boolean matches(@NotNull InventoryCrafting inv, World world) {
            return ItemStack.areItemsEqual(inv.getStackInSlot(0), first) &&
                    (ItemStack.areItemsEqual(inv.getStackInSlot(1), nominal) || ItemStack.areItemsEqual(inv.getStackInSlot(1), dynamicSub));
        }
        @Override public @NotNull NonNullList<Ingredient> getIngredients() {
            Ingredient second = calls++ == 0 ? Ingredient.fromStacks(nominal, dynamicSub) : Ingredient.fromStacks(nominal);
            return NonNullList.from(Ingredient.EMPTY, Ingredient.fromStacks(first), second);
        }
    }
}
