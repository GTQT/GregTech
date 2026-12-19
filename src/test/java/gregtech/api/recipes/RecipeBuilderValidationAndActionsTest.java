package gregtech.api.recipes;

import gregtech.api.metatileentity.multiblock.CleanroomType;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.properties.impl.CleanroomProperty;
import gregtech.api.recipes.properties.impl.DimensionProperty;
import gregtech.api.util.EnumValidationResult;
import gregtech.common.ConfigHolder;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeBuilderValidationAndActionsTest {

    private static IModuleManager prevModules;
    private static boolean prevCleanroom;
    private static Fluid water;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        prevCleanroom = ConfigHolder.machines.enableCleanroom;
        water = RecipeUnitTestFixtures.testFluid("s3_rb_val_water");
    }

    @AfterEach
    void restoreConfig() {
        ConfigHolder.machines.enableCleanroom = prevCleanroom;
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void validateRejectsZeroEUtZeroDurationMissingCategoryAndWrongMapCategory() {
        RecipeMap<SimpleRecipeBuilder> mapA = new RecipeMap<>(
                "s3_rb_val_a", new SimpleRecipeBuilder(), r -> null, 2, 2, 2, 2);
        RecipeMap<SimpleRecipeBuilder> mapB = new RecipeMap<>(
                "s3_rb_val_b", new SimpleRecipeBuilder(), r -> null, 2, 2, 2, 2);

        assertEquals(EnumValidationResult.INVALID,
                new SimpleRecipeBuilder().duration(10).EUt(0).build().getType());
        assertEquals(EnumValidationResult.INVALID,
                new SimpleRecipeBuilder().EUt(16).build().getType());
        assertEquals(EnumValidationResult.INVALID,
                new SimpleRecipeBuilder().setRecipeMap(mapA).duration(10).EUt(16).build().getType());
        assertEquals(EnumValidationResult.INVALID,
                mapA.recipeBuilder().category(mapB.getPrimaryRecipeCategory()).duration(10).EUt(16).build().getType());

        SimpleRecipeBuilder badProp = mapA.recipeBuilder().duration(10).EUt(16);
        assertFalse(badProp.applyProperty(CleanroomProperty.getInstance(), "wrong_type"));
        assertEquals(EnumValidationResult.INVALID, badProp.build().getType());
    }

    @Test
    void getRequiredStringFormatsZeroOneAndManyLimits() {
        assertEquals("No item inputs allowed, but found 2", RecipeBuilder.getRequiredString(0, 2, "item input"));
        assertEquals("Must have at most 1 fluid output, but found 3", RecipeBuilder.getRequiredString(1, 3, "fluid output"));
        assertEquals("Must have at most 4 item outputs, but found 5", RecipeBuilder.getRequiredString(4, 5, "item output"));
    }

    @Test
    void applyPropertyCTHandlesDimensionCleanroomAndUnknownKeys() {
        ConfigHolder.machines.enableCleanroom = true;
        SimpleRecipeBuilder b = new SimpleRecipeBuilder();
        DimensionProperty.DimensionPropertyList dims = new DimensionProperty.DimensionPropertyList();
        dims.add(0, false);
        dims.add(-1, true);

        assertTrue(b.applyPropertyCT(DimensionProperty.KEY, dims));
        assertFalse(b.applyPropertyCT(DimensionProperty.KEY, "invalid"));
        assertEquals(0, b.getDimensionIDs().getInt(0));
        assertEquals(-1, b.getBlockedDimensionIDs().getInt(0));

        assertTrue(b.applyPropertyCT(CleanroomProperty.KEY, CleanroomType.STERILE_CLEANROOM));
        assertEquals(CleanroomType.STERILE_CLEANROOM, b.getCleanroom());
        SimpleRecipeBuilder byName = new SimpleRecipeBuilder();
        assertTrue(byName.applyPropertyCT(CleanroomProperty.KEY, CleanroomType.CLEANROOM.getName()));
        assertEquals(CleanroomType.CLEANROOM, byName.getCleanroom());
        assertFalse(b.applyPropertyCT(CleanroomProperty.KEY, 123));
        assertFalse(b.applyPropertyCT("unknown_key", "val"));
    }

    @Test
    void ignoreBuildActionRejectsUnknownOnFirstCallAndSkipsKnownActions() {
        RecipeMap<SimpleRecipeBuilder> map = new RecipeMap<>(
                "s3_rb_val_act", new SimpleRecipeBuilder(), r -> null, 2, 2, 2, 2);
        ResourceLocation known = new ResourceLocation("gregtech", "s3_known_act");
        ResourceLocation unknown = new ResourceLocation("gregtech", "s3_unknown_act");
        AtomicInteger calls = new AtomicInteger();
        map.onRecipeBuild(known, b -> calls.incrementAndGet());

        SimpleRecipeBuilder b = map.recipeBuilder().inputs(new ItemStack(Items.STICK)).outputs(new ItemStack(Items.COAL))
                .duration(10).EUt(8);
        b.ignoreBuildAction(unknown);
        assertTrue(b.getIgnoredBuildActions().isEmpty());

        b.ignoreBuildAction(known).ignoreBuildAction(known);
        assertEquals(1, b.getIgnoredBuildActions().size());
        b.buildAndRegister();
        assertEquals(0, calls.get());

        SimpleRecipeBuilder all = map.recipeBuilder().ignoreAllBuildActions();
        assertTrue(all.ignoresAllBuildActions());
        assertTrue(all.getIgnoredBuildActions().containsKey(known));
        all.inputs(new ItemStack(Items.APPLE)).outputs(new ItemStack(Items.PAPER)).duration(10).EUt(8).buildAndRegister();
        assertEquals(0, calls.get());
    }

    @Test
    void buildAndRegisterWithRecyclingAndEmptyOutputsDoesNotThrow() {
        RecipeMap<SimpleRecipeBuilder> map = new RecipeMap<>(
                "s3_rb_val_recycle", new SimpleRecipeBuilder(), r -> null, 2, 2, 2, 2);
        map.allowEmptyOutput();
        SimpleRecipeBuilder b = map.recipeBuilder()
                .inputs(new ItemStack(Items.STICK))
                .fluidInputs(new FluidStack(water, 100))
                .withFullRecycling()
                .duration(10).EUt(8);
        assertTrue(b.hasItemRecycling());
        assertTrue(b.hasFluidRecycling());
        b.buildAndRegister();

        SimpleRecipeBuilder itemOnly = map.recipeBuilder().inputs(new ItemStack(Items.COAL))
                .outputs(new ItemStack(Items.PAPER)).withItemRecycling().duration(10).EUt(8);
        SimpleRecipeBuilder fluidOnly = map.recipeBuilder().fluidInputs(new FluidStack(water, 100))
                .outputs(new ItemStack(Items.APPLE)).withFluidRecycling().duration(10).EUt(8);
        itemOnly.buildAndRegister();
        fluidOnly.buildAndRegister();

        assertEquals(3, map.getRecipeList().size());
    }
}
