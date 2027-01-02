package gregtech.api.recipes.ui;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.RecipeMapBuilder;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.properties.RecipeProperty;
import gregtech.api.util.EnumValidationResult;
import gregtech.api.util.ValidationResult;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.client.Minecraft;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagInt;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeMapInfoHeightTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    private static RecipeProperty<Integer> property(String key, int infoHeight, boolean hidden) {
        return new RecipeProperty<Integer>(key, Integer.class) {
            @Override
            public int getInfoHeight(@NotNull Object value) {
                return infoHeight;
            }

            @Override
            public boolean isHidden() {
                return hidden;
            }

            @Override
            public @NotNull NBTBase serialize(@NotNull Object value) {
                return new NBTTagInt(castValue(value));
            }

            @Override
            public @NotNull Object deserialize(@NotNull NBTBase nbt) {
                return ((NBTTagInt) nbt).getInt();
            }

            @Override
            @SideOnly(Side.CLIENT)
            public void drawInfo(Minecraft minecraft, int x, int y, int color, Object value) {}
        };
    }

    @Test
    void propertyShiftUsesRenderedHeightsAndSkipsHiddenProperties() {
        RecipeMap<SimpleRecipeBuilder> map = new RecipeMapBuilder<>(
                "unit_test_property_height_shift", new SimpleRecipeBuilder()).itemInputs(1).itemOutputs(1).build();
        RecipeProperty<Integer> tall = property("unit_test_tall_property", 30, false);
        RecipeProperty<Integer> hidden = property("unit_test_hidden_property", 50, true);
        SimpleRecipeBuilder builder = map.recipeBuilder()
                .inputs(new ItemStack(Items.STICK)).outputs(new ItemStack(Items.COAL)).duration(10).EUt(8);
        assertTrue(builder.applyProperty(tall, 1));
        assertTrue(builder.applyProperty(hidden, 1));

        Recipe recipe = builder.build().getResult();
        assertTrue(map.addRecipe(ValidationResult.newResult(EnumValidationResult.VALID, recipe)));
        assertEquals(30, map.getRecipeMapUI().getPropertyHeightShift());
        assertEquals(30 + 3 * RecipeMapUI.INFO_LINE_HEIGHT,
                RecipeMapUI.getInfoHeight(map, recipe));
    }
}
