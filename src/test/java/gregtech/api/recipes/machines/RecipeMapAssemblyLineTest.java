package gregtech.api.recipes.machines;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.GTRecipeHandler;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.builders.AssemblyLineRecipeBuilder;
import gregtech.api.recipes.properties.impl.ResearchProperty;
import gregtech.api.recipes.properties.impl.ResearchPropertyData;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeMapAssemblyLineTest {

    private static IModuleManager prevModules;
    private static RecipeMapAssemblyLine<AssemblyLineRecipeBuilder> map;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        map = new RecipeMapAssemblyLine<>("s1_assline_map", new AssemblyLineRecipeBuilder(), r -> null);
    }

    @AfterEach
    void clean() {
        GTRecipeHandler.removeAllRecipes(map);
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    private static Recipe researched(ItemStack in, ItemStack out, String researchId) {
        ResearchPropertyData data = new ResearchPropertyData();
        data.add(new ResearchPropertyData.ResearchEntry(researchId, new ItemStack(Items.PAPER)));
        AssemblyLineRecipeBuilder builder = map.recipeBuilder().inputs(in).outputs(out).duration(20).EUt(32);
        builder.applyProperty(ResearchProperty.getInstance(), data);
        return builder.build().getResult();
    }

    @Test
    void compileRemoveAndRemoveAllManageResearchEntriesAndLegacyAliases() {
        String key = "xmetaitem.test_part", legacy = "xitem.meta_item.test_part";
        ItemStack stick = new ItemStack(Items.STICK);
        Recipe r1 = researched(stick, new ItemStack(Items.COAL), key);
        Recipe rDup = researched(stick, new ItemStack(Items.PAPER), "xmetaitem.dup");
        Recipe r2 = map.recipeBuilder().inputs(new ItemStack(Items.APPLE)).outputs(new ItemStack(Items.BREAD))
                .duration(10).EUt(16).build().getResult();

        assertTrue(map.compileRecipe(r1) && map.compileRecipe(r2));
        assertFalse(map.compileRecipe(rDup));
        assertEquals(1, map.getDataStickEntry(key).size());
        assertEquals(1, map.getDataStickEntry(legacy).size());
        assertNull(map.getDataStickEntry("xmetaitem.dup"));

        assertTrue(map.removeRecipe(r1));
        assertFalse(map.removeRecipe(r1));
        assertNull(map.getDataStickEntry(key));
        assertNull(map.getDataStickEntry(legacy));

        assertTrue(map.compileRecipe(r1));
        assertNotNull(map.findRecipe(64, Collections.singletonList(stick), Collections.emptyList(), false));
        GTRecipeHandler.removeAllRecipes(map);
        assertNull(map.getDataStickEntry(key));
        assertNull(map.getDataStickEntry(legacy));
        assertNull(map.findRecipe(64, Collections.singletonList(stick), Collections.emptyList(), false));
    }

    @Test
    void removeDataStickEntryHandlesMissingNonMatchingMultiAndLegacyOnly() {
        Recipe r1 = map.recipeBuilder().inputs(new ItemStack(Items.STICK)).outputs(new ItemStack(Items.COAL))
                .duration(10).EUt(8).build().getResult();
        Recipe r2 = map.recipeBuilder().inputs(new ItemStack(Items.APPLE)).outputs(new ItemStack(Items.BREAD))
                .duration(20).EUt(8).build().getResult();
        Recipe other = map.recipeBuilder().inputs(new ItemStack(Items.PAPER)).outputs(new ItemStack(Items.SUGAR))
                .duration(30).EUt(8).build().getResult();
        String key = "xmetaitem.multi", legacy = "xitem.meta_item.multi";

        assertFalse(map.removeDataStickEntry("missing", r1));
        map.addDataStickEntry(key, r1);
        map.addDataStickEntry(key, r2);
        assertFalse(map.removeDataStickEntry(key, other));
        assertTrue(map.removeDataStickEntry(key, r1));
        assertEquals(1, map.getDataStickEntry(key).size());
        assertEquals(1, map.getDataStickEntry(legacy).size());
        assertTrue(map.removeDataStickEntry(key, r2));
        assertNull(map.getDataStickEntry(key));
        assertNull(map.getDataStickEntry(legacy));

        map.addDataStickEntry(legacy, r1);
        assertTrue(map.removeDataStickEntry(key, r1));
        assertNull(map.getDataStickEntry(legacy));

        map.addDataStickEntry(key, r1);
        assertTrue(map.removeDataStickEntry(legacy, r1) && map.removeDataStickEntry(key, r1));
        assertFalse(map.removeDataStickEntry(key, r1));
    }
}
