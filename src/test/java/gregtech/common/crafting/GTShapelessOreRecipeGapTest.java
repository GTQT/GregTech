package gregtech.common.crafting;

import gregtech.api.modules.IModuleManager;
import gregtech.api.util.DummyContainer;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.templates.FluidHandlerItemStack;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTShapelessOreRecipeGapTest {

    private static final class TankItem extends Item {
        @Override public boolean hasContainerItem(ItemStack stack) { return true; }
        @Override public ItemStack getContainerItem(ItemStack stack) { return new ItemStack(Items.GLASS_BOTTLE); }
        @Override public @Nullable ICapabilityProvider initCapabilities(@NotNull ItemStack stack,
                                                                        @Nullable NBTTagCompound nbt) {
            return new ICapabilityProvider() {
                private final FluidHandlerItemStack handler = new FluidHandlerItemStack(stack, 1000);
                @Override public boolean hasCapability(@NotNull Capability<?> c, @Nullable EnumFacing f) {
                    return c == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
                }
                @SuppressWarnings("unchecked")
                @Override public <T> @Nullable T getCapability(@NotNull Capability<T> c, @Nullable EnumFacing f) {
                    return c == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY ? (T) handler : null;
                }
            };
        }
    }

    private static IModuleManager prevModules;
    private static TankItem tankItem;
    private static Fluid water;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        tankItem = new TankItem();
        water = RecipeUnitTestFixtures.testFluid("s3_gslor_water");
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    private static ItemStack filled(int amount) {
        ItemStack s = new ItemStack(tankItem);
        s.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)
                .fill(new FluidStack(water, amount), true);
        return s;
    }

    @Test
    void invalidIngredientThrowsAndClearingOrSimpleFallbackReturnExpectedContainers() {
        assertThrows(RuntimeException.class,
                () -> new GTShapelessOreRecipe(false, null, new ItemStack(Items.STICK), 42));

        GTShapelessOreRecipe clearing = new GTShapelessOreRecipe(true, null, new ItemStack(Items.COAL), Items.STICK);
        InventoryCrafting grid = new InventoryCrafting(new DummyContainer(), 2, 1);
        grid.setInventorySlotContents(0, new ItemStack(Items.STICK));
        assertTrue(clearing.getRemainingItems(grid).get(0).isEmpty());

        GTShapelessOreRecipe simple = new GTShapelessOreRecipe(false, null, new ItemStack(Items.COAL), Items.STICK);
        assertTrue(simple.getRemainingItems(grid).get(0).isEmpty());
    }

    @Test
    void fluidRemainingItemsHandleMatchedAndUnmatchedGrids() {
        GTShapelessOreRecipe recipe = new GTShapelessOreRecipe(false, null, new ItemStack(Items.COAL),
                filled(500), Items.STICK);
        InventoryCrafting mismatch = new InventoryCrafting(new DummyContainer(), 2, 1);
        mismatch.setInventorySlotContents(0, filled(500));
        assertEquals(Items.GLASS_BOTTLE, recipe.getRemainingItems(mismatch).get(0).getItem());

        InventoryCrafting matched = new InventoryCrafting(new DummyContainer(), 2, 1);
        matched.setInventorySlotContents(0, new ItemStack(Items.STICK));
        matched.setInventorySlotContents(1, filled(500));
        var rem = recipe.getRemainingItems(matched);
        assertTrue(rem.get(0).isEmpty());
        assertEquals(tankItem, rem.get(1).getItem());
    }

    private static boolean isSimpleRecipe(Object... in) {
        return new GTShapelessOreRecipe(false, null, new ItemStack(Items.COAL), in) {
            boolean flag() { return this.isSimple; }
        }.flag();
    }

    @Test
    void isSimpleReflectsWhetherAllIngredientsAreSimple() {
        assertTrue(isSimpleRecipe(Items.STICK));
        assertFalse(isSimpleRecipe(filled(500)));
        assertFalse(isSimpleRecipe(filled(500), Items.STICK));
    }
}
