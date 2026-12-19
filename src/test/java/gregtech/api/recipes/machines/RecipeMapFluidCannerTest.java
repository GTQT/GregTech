package gregtech.api.recipes.machines;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.GTRecipeHandler;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.templates.FluidHandlerItemStack;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class RecipeMapFluidCannerTest {

    private static IModuleManager prevModules;
    private static Fluid water;
    private static Item cellItem;
    private static Item nullCapItem;
    private static RecipeMapFluidCanner map;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        water = RecipeUnitTestFixtures.testFluid("s1_canner_water");
        cellItem = new Item() {
            @Override
            public @Nullable ICapabilityProvider initCapabilities(@NotNull ItemStack stack,
                                                                  @Nullable NBTTagCompound nbt) {
                return new ICapabilityProvider() {
                    @Override public boolean hasCapability(@NotNull Capability<?> cap, @Nullable EnumFacing f) {
                        return cap == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
                    }
                    @SuppressWarnings("unchecked")
                    @Override public <T> T getCapability(@NotNull Capability<T> cap, @Nullable EnumFacing f) {
                        return cap == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY ?
                                (T) new FluidHandlerItemStack(stack, 2000) : null;
                    }
                };
            }
        }.setRegistryName(new ResourceLocation("gt_issue13_s1_can", "cell"));
        nullCapItem = new Item() {
            @Override
            public @Nullable ICapabilityProvider initCapabilities(@NotNull ItemStack stack,
                                                                  @Nullable NBTTagCompound nbt) {
                return new ICapabilityProvider() {
                    @Override public boolean hasCapability(@NotNull Capability<?> cap, @Nullable EnumFacing f) {
                        return cap == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
                    }
                    @Override public <T> T getCapability(@NotNull Capability<T> cap, @Nullable EnumFacing f) {
                        return null;
                    }
                };
            }
        }.setRegistryName(new ResourceLocation("gt_issue13_s1_can", "null_cap"));
        ForgeRegistries.ITEMS.register(cellItem);
        ForgeRegistries.ITEMS.register(nullCapItem);
        map = new RecipeMapFluidCanner("s1_fluid_canner", new SimpleRecipeBuilder(), r -> null);
    }

    @AfterEach
    void clean() {
        GTRecipeHandler.removeAllRecipes(map);
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void returnsRegisteredRecipeFirstAndHandlesNullCapAndEmptyInputs() {
        ItemStack stick = new ItemStack(Items.STICK);
        Recipe direct = map.recipeBuilder().inputs(stick).outputs(new ItemStack(Items.COAL))
                .duration(10).EUt(8).build().getResult();
        map.compileRecipe(direct);
        assertSame(direct, map.findRecipe(16, Collections.singletonList(stick), Collections.emptyList(), false));

        assertNull(map.findRecipe(16, Arrays.asList(ItemStack.EMPTY, new ItemStack(Items.PAPER)),
                Collections.emptyList(), false));
        assertNull(map.findRecipe(16, Collections.singletonList(new ItemStack(nullCapItem)),
                Collections.singletonList(new FluidStack(water, 1000)), false));
    }

    @Test
    void createsDrainAndFillRecipesSkippingNullFluids() {
        ItemStack empty = new ItemStack(cellItem);
        Recipe filled = map.findRecipe(16, Collections.singletonList(empty),
                Arrays.asList(null, new FluidStack(water, 500)), false);
        assertNotNull(filled);
        assertEquals(16, filled.getDuration());
        assertEquals(500, filled.getFluidInputs().get(0).getAmount());

        ItemStack full = new ItemStack(cellItem);
        full.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)
                .fill(new FluidStack(water, 1000), true);
        Recipe drained = map.findRecipe(16, Collections.singletonList(full), Collections.emptyList(), false);
        assertNotNull(drained);
        assertEquals(1000, drained.getFluidOutputs().get(0).amount);
        assertEquals(16, drained.getDuration());
        assertNull(map.findRecipe(16, Collections.singletonList(empty), Collections.emptyList(), false));
        assertNull(map.findRecipe(16, Collections.singletonList(empty),
                Collections.singletonList(new FluidStack(water, 0)), false));
        ItemStack full2k = new ItemStack(cellItem);
        full2k.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)
                .fill(new FluidStack(water, 2000), true);
        Recipe bigDrain = map.findRecipe(16, Collections.singletonList(full2k), Collections.emptyList(), false);
        assertNotNull(bigDrain);
        assertEquals(31, bigDrain.getDuration());
    }
}
