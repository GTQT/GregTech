package gregtech.common.crafting;

import gregtech.api.modules.IModuleManager;
import gregtech.api.util.DummyContainer;
import gregtech.testutil.RecipeUnitTestFixtures;

import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.crafting.IngredientNBT;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fluids.capability.templates.FluidHandlerItemStack;
import net.minecraftforge.oredict.OreIngredient;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GTShapedOreRecipeGapTest {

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
        water = RecipeUnitTestFixtures.testFluid("s3_gsor_water");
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

    private static InventoryCrafting grid3() {
        return new InventoryCrafting(new DummyContainer(), 3, 3);
    }

    @Test
    void parseShapedHandlesBooleanStringArrayAndErrorPaths() {
        var primer = GTShapedOreRecipe.parseShaped(false, true, new Object[] { new String[] { "A" }, 'A', Items.STICK });
        assertTrue(primer.mirrored);
        assertEquals(1, primer.width);
        assertEquals(1, primer.height);

        var primer2 = GTShapedOreRecipe.parseShaped(false, false, "AB", "BA", "AB", 'A', Blocks.STONE, 'B', Items.STICK);
        assertFalse(primer2.mirrored);
        assertEquals(2, primer2.width);
        assertEquals(3, primer2.height);
        assertEquals(6, primer2.input.size());

        assertThrows(RuntimeException.class, () -> GTShapedOreRecipe.parseShaped(false, "A", "BB", 'A', Items.STICK, 'B', Items.COAL));
        assertThrows(JsonSyntaxException.class, () -> GTShapedOreRecipe.parseShaped(false, "A", ' ', Items.STICK));
        assertThrows(RuntimeException.class, () -> GTShapedOreRecipe.parseShaped(false, "A", 'A', 42));
        assertThrows(IllegalArgumentException.class, () -> GTShapedOreRecipe.parseShaped(false, "B", 'A', Items.STICK));
        assertThrows(IllegalArgumentException.class, () -> GTShapedOreRecipe.parseShaped(false, "A", 'A', Items.STICK, 'B', Items.COAL));
    }

    @Test
    void getIngredientHandlesAllSupportedTypesAndErrors() {
        Ingredient existing = Ingredient.fromItem(Items.STICK);
        assertSame(existing, GTShapedOreRecipe.getIngredient(false, existing));
        assertTrue(GTShapedOreRecipe.getIngredient(false, filled(500)) instanceof GTFluidCraftingIngredient);
        assertTrue(GTShapedOreRecipe.getIngredient(false, new ItemStack(tankItem)) instanceof IngredientNBT);
        assertFalse(GTShapedOreRecipe.getIngredient(true, new ItemStack(tankItem)) instanceof IngredientNBT);
        IFluidHandlerItem zeroCap = mock(IFluidHandlerItem.class);
        when(zeroCap.drain(Integer.MAX_VALUE, false)).thenReturn(new FluidStack(water, 0));
        Item zeroItem = new Item() {
            @Override public @Nullable ICapabilityProvider initCapabilities(@NotNull ItemStack s, @Nullable NBTTagCompound n) {
                return new ICapabilityProvider() {
                    @Override public boolean hasCapability(@NotNull Capability<?> c, @Nullable EnumFacing f) { return c == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY; }
                    @SuppressWarnings("unchecked")
                    @Override public <T> @Nullable T getCapability(@NotNull Capability<T> c, @Nullable EnumFacing f) { return c == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY ? (T) zeroCap : null; }
                };
            }
        };
        assertFalse(GTShapedOreRecipe.getIngredient(false, new ItemStack(zeroItem)) instanceof GTFluidCraftingIngredient);
        assertTrue(GTShapedOreRecipe.getIngredient(false, "ingotIron") instanceof OreIngredient);
        assertNull(GTShapedOreRecipe.getIngredient(false, 999));
        assertThrows(IllegalArgumentException.class, () -> GTShapedOreRecipe.getIngredient(false, new JsonObject()));
    }

    @Test
    void getRemainingItemsHandlesClearingMirroredFluidAndMismatchFallback() {
        GTShapedOreRecipe clearing = new GTShapedOreRecipe(true, null, new ItemStack(Items.COAL), "A", 'A', Items.STICK);
        InventoryCrafting single = new InventoryCrafting(new DummyContainer(), 1, 1);
        single.setInventorySlotContents(0, new ItemStack(Items.STICK));
        assertTrue(clearing.getRemainingItems(single).get(0).isEmpty());

        GTShapedOreRecipe mirrored = new GTShapedOreRecipe(false, null, new ItemStack(Items.COAL),
                true, "AB", 'A', filled(500), 'B', Items.STICK);
        InventoryCrafting grid = new InventoryCrafting(new DummyContainer(), 2, 1);
        grid.setInventorySlotContents(0, new ItemStack(Items.STICK));
        grid.setInventorySlotContents(1, filled(500));
        var rem = mirrored.getRemainingItems(grid);
        assertTrue(rem.get(0).isEmpty());
        assertEquals(tankItem, rem.get(1).getItem());

        InventoryCrafting bad = new InventoryCrafting(new DummyContainer(), 2, 1);
        bad.setInventorySlotContents(0, new ItemStack(Items.APPLE));
        assertTrue(mirrored.getRemainingItems(bad).get(0).isEmpty());

        GTShapedOreRecipe simple = new GTShapedOreRecipe(false, null, new ItemStack(Items.COAL), "A", 'A', Items.STICK);
        assertTrue(simple.getRemainingItems(single).get(0).isEmpty());
    }

    @Test
    void remainingItemsHandleOffsetAndMirrored2x2Shapes() {
        GTShapedOreRecipe normal = new GTShapedOreRecipe(false, null, new ItemStack(Items.COAL),
                false, "FB", "CF", 'F', filled(500), 'B', Items.STICK, 'C', Items.COAL);
        InventoryCrafting g1 = grid3();
        g1.setInventorySlotContents(4, filled(500));
        g1.setInventorySlotContents(5, new ItemStack(Items.STICK));
        g1.setInventorySlotContents(7, new ItemStack(Items.COAL));
        g1.setInventorySlotContents(8, filled(500));
        var r1 = normal.getRemainingItems(g1);
        assertEquals(tankItem, r1.get(4).getItem());
        assertEquals(tankItem, r1.get(8).getItem());

        GTShapedOreRecipe mirrored = new GTShapedOreRecipe(false, null, new ItemStack(Items.COAL),
                true, "FB", "CF", 'F', filled(500), 'B', Items.STICK, 'C', Items.COAL);
        InventoryCrafting g2 = grid3();
        g2.setInventorySlotContents(4, new ItemStack(Items.STICK));
        g2.setInventorySlotContents(5, filled(500));
        g2.setInventorySlotContents(7, filled(500));
        g2.setInventorySlotContents(8, new ItemStack(Items.COAL));
        var r2 = mirrored.getRemainingItems(g2);
        assertEquals(tankItem, r2.get(5).getItem());
        assertEquals(tankItem, r2.get(7).getItem());
    }

    @Test
    void remainingItemsRejectOutOfBoundsTrailingEmptyShapes() {
        GTShapedOreRecipe wide = new GTShapedOreRecipe(false, null, new ItemStack(Items.COAL),
                false, "A ", 'A', filled(500));
        InventoryCrafting g1 = grid3();
        g1.setInventorySlotContents(5, filled(500));
        assertEquals(Items.GLASS_BOTTLE, wide.getRemainingItems(g1).get(5).getItem());

        GTShapedOreRecipe tall = new GTShapedOreRecipe(false, null, new ItemStack(Items.COAL),
                false, "A", " ", 'A', filled(500));
        InventoryCrafting g2 = grid3();
        g2.setInventorySlotContents(7, filled(500));
        assertEquals(Items.GLASS_BOTTLE, tall.getRemainingItems(g2).get(7).getItem());
    }
}
