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
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FluidReplaceRecipeGapTest {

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

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        tankItem = new TankItem();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    private static ItemStack filled(Fluid fluid, int amount) {
        ItemStack s = new ItemStack(tankItem);
        s.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)
                .fill(new FluidStack(fluid, amount), true);
        return s;
    }

    private static InventoryCrafting grid(ItemStack... stacks) {
        InventoryCrafting inv = new InventoryCrafting(new DummyContainer(), 2, 1);
        for (int i = 0; i < stacks.length; i++) inv.setInventorySlotContents(i, stacks[i]);
        return inv;
    }

    @Test
    void matchesRemainingItemsAndBucketOutputsCoverAllPaths() {
        FluidReplaceRecipe recipe = new FluidReplaceRecipe(false, null, filled(FluidRegistry.WATER, 1000),
                "AB", 'A', filled(FluidRegistry.LAVA, 1000), 'B', Items.STICK);
        assertFalse(recipe.matches(grid(new ItemStack(Items.STICK), new ItemStack(Items.COAL)), null));
        assertTrue(recipe.matches(grid(filled(FluidRegistry.LAVA, 1000), new ItemStack(Items.STICK)), null));

        var rem = recipe.getRemainingItems(grid(filled(FluidRegistry.LAVA, 1000), new ItemStack(Items.STICK)));
        assertTrue(rem.get(0).isEmpty());
        assertTrue(rem.get(1).isEmpty());

        FluidReplaceRecipe clearing = new FluidReplaceRecipe(true, null, filled(FluidRegistry.WATER, 1000),
                "A", 'A', Items.STICK);
        assertTrue(clearing.getRemainingItems(grid(new ItemStack(Items.STICK))).get(0).isEmpty());

        FluidReplaceRecipe noFluidIng = new FluidReplaceRecipe(false, null, filled(FluidRegistry.WATER, 1000),
                "A", 'A', tankItem);
        ItemStack replaced = noFluidIng.getCraftingResult(grid(filled(FluidRegistry.LAVA, 1000)));
        assertEquals(FluidRegistry.WATER, replaced.getCapability(
                CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null).drain(1000, false).getFluid());
    }

    @Test
    void outputValidationAndSingle1000mBGuardRejectMalformedContainers() {
        FluidReplaceRecipe noCap = new FluidReplaceRecipe(false, null, new ItemStack(Items.STICK),
                "A", 'A', Items.STICK);
        assertThrows(IllegalStateException.class, () -> noCap.getCraftingResult(grid(new ItemStack(Items.STICK))));

        FluidReplaceRecipe emptyOut = new FluidReplaceRecipe(false, null, new ItemStack(tankItem),
                "A", 'A', Items.STICK);
        assertThrows(IllegalStateException.class, () -> emptyOut.getCraftingResult(grid(new ItemStack(Items.STICK))));

        FluidReplaceRecipe wrongAmt = new FluidReplaceRecipe(false, null, filled(FluidRegistry.WATER, 500),
                "A", 'A', Items.STICK);
        assertThrows(IllegalStateException.class, () -> wrongAmt.getCraftingResult(grid(new ItemStack(Items.STICK))));

        assertFalse(FluidReplaceRecipe.hasSingle1000mBFluid(mock(IFluidHandlerItem.class)));
        IFluidHandlerItem twoTanks = mock(IFluidHandlerItem.class);
        IFluidTankProperties full = mock(IFluidTankProperties.class);
        when(full.getContents()).thenReturn(new FluidStack(FluidRegistry.WATER, 500));
        when(twoTanks.getTankProperties()).thenReturn(new IFluidTankProperties[] { null, full, full });
        assertFalse(FluidReplaceRecipe.hasSingle1000mBFluid(twoTanks));
    }

    @Test
    void craftingResultHandlesNonBucketReplacementAndMismatch() {
        FluidReplaceRecipe r = new FluidReplaceRecipe(false, null, filled(FluidRegistry.WATER, 1000),
                "AB", 'A', filled(FluidRegistry.LAVA, 1000), 'B', Items.STICK);
        assertTrue(r.getCraftingResult(grid(new ItemStack(Items.STICK))).isEmpty());
        assertFalse(r.canReplaceContainer(ItemStack.EMPTY));
        assertFalse(r.canReplaceContainer(filled(FluidRegistry.LAVA, 500)));

        ItemStack out = r.getCraftingResult(grid(filled(FluidRegistry.LAVA, 1000), new ItemStack(Items.STICK)));
        FluidStack drained = out.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)
                .drain(1000, false);
        assertEquals(FluidRegistry.WATER, drained.getFluid());
        assertEquals(1000, drained.amount);
        assertTrue(r.getCraftingResult(grid(filled(FluidRegistry.WATER, 1000), new ItemStack(Items.STICK))).isEmpty());
    }
}
