package gregtech.api.recipes.machines;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class RecipeMapFormingPressTest {

    private static IModuleManager prevModules;
    private static RecipeMapFormingPress map;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        map = new RecipeMapFormingPress("s1_forming_press", new SimpleRecipeBuilder(), r -> null);
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    private static ItemStack namedMold(ItemStack base, String name) {
        ItemStack copy = base.copy();
        NBTTagCompound root = new NBTTagCompound();
        NBTTagCompound display = new NBTTagCompound();
        display.setString("Name", name);
        root.setTag("display", display);
        copy.setTagCompound(root);
        return copy;
    }

    @Test
    void returnsDirectRecipeBeforeMoldLogicAndGuardsEmptyOrShortInputs() {
        ItemStack mold = new ItemStack(Items.CLAY_BALL);
        ItemStack target = new ItemStack(Items.STICK, 5);
        Recipe direct = map.recipeBuilder().inputs(target).outputs(new ItemStack(Items.COAL))
                .duration(10).EUt(8).build().getResult();
        map.compileRecipe(direct);
        assertSame(direct, map.findRecipe(16, Collections.singletonList(target), Collections.emptyList(), false));
        assertSame(direct, map.findRecipe(16, Collections.singletonList(target), Collections.emptyList(), false, mold));

        assertNull(map.findRecipe(16, Collections.singletonList(new ItemStack(Items.APPLE)),
                Collections.emptyList(), false, mold));
        assertNull(map.findRecipe(16, Arrays.asList(new ItemStack(Items.APPLE), new ItemStack(Items.PAPER)),
                Collections.emptyList(), false, ItemStack.EMPTY));
        assertNull(map.findRecipe(16, Arrays.asList(mold, new ItemStack(Items.APPLE)),
                Collections.emptyList(), false, mold));
        assertNull(map.findRecipe(16, Arrays.asList(ItemStack.EMPTY, ItemStack.EMPTY),
                Collections.emptyList(), false, mold));
        Recipe twoMolds = map.findRecipe(16, Arrays.asList(namedMold(mold, "A"), namedMold(mold, "B")),
                Collections.emptyList(), false, mold);
        assertNotNull(twoMolds);
        assertEquals("A", twoMolds.getOutputs().get(0).getDisplayName());
        assertNull(map.findRecipe(16, Arrays.asList(mold, ItemStack.EMPTY), Collections.emptyList(), false, mold));
    }

    @Test
    void namedMoldCreatesRenameRecipePreservingCount() {
        ItemStack mold = new ItemStack(Items.CLAY_BALL);
        ItemStack target = new ItemStack(Items.IRON_INGOT, 7);
        ItemStack named = namedMold(mold, "RenamedIngot");

        Recipe r = map.findRecipe(16, Arrays.asList(named, target), Collections.emptyList(), false, mold);
        assertNotNull(r);
        assertEquals(7, r.getOutputs().get(0).getCount());
        assertEquals("RenamedIngot", r.getOutputs().get(0).getDisplayName());
        assertEquals(40, r.getDuration());
        assertEquals(4, r.getEUt());
    }

    @Test
    void rejectsMoldWithoutDisplayCompoundAndExitsEarlyWithExtraInputs() {
        ItemStack mold = new ItemStack(Items.CLAY_BALL);
        ItemStack noDisplay = mold.copy();
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("other", 1);
        noDisplay.setTagCompound(tag);
        assertNull(map.findRecipe(16, Arrays.asList(noDisplay, new ItemStack(Items.STICK)),
                Collections.emptyList(), false, mold));

        ItemStack wrongDisplayType = mold.copy();
        NBTTagCompound badTag = new NBTTagCompound();
        badTag.setString("display", "not-a-compound");
        wrongDisplayType.setTagCompound(badTag);
        assertNull(map.findRecipe(16, Arrays.asList(wrongDisplayType, new ItemStack(Items.STICK)),
                Collections.emptyList(), false, mold));

        Recipe withExtra = map.findRecipe(16,
                Arrays.asList(namedMold(mold, "First"), new ItemStack(Items.IRON_INGOT, 3), new ItemStack(Items.GOLD_INGOT)),
                Collections.emptyList(), false, mold);
        assertNotNull(withExtra);
        assertEquals(Items.IRON_INGOT, withExtra.getOutputs().get(0).getItem());
        assertEquals("First", withExtra.getOutputs().get(0).getDisplayName());
    }
}
