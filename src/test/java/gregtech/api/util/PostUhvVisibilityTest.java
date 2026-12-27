package gregtech.api.util;

import gregtech.api.GTValues;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeBuilder;
import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.api.recipes.ingredients.GTRecipeItemInput;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.common.ConfigHolder;
import gregtech.testutil.HeadlessRecipeTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Arrays;
import java.util.Collections;

import static gregtech.api.util.PostUhvVisibility.isRecipeHidden;
import static gregtech.api.util.PostUhvVisibility.isStackHidden;
import static gregtech.api.util.PostUhvVisibility.isTierVisible;
import static gregtech.api.util.PostUhvVisibility.resolveItemTier;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessRecipeTestExtension.class)
class PostUhvVisibilityTest {

    private boolean previous;
    private AutoCloseable dyeRule;

    @BeforeEach
    void setUp() {
        previous = ConfigHolder.client.showPostUhvContent;
        ConfigHolder.client.showPostUhvContent = false;
        dyeRule = PostUhvVisibility.registerStackPredicate(
                stack -> stack.getItem() == Items.DYE && stack.getMetadata() == 10);
    }

    @AfterEach
    void restore() throws Exception {
        ConfigHolder.client.showPostUhvContent = previous;
        dyeRule.close();
    }

    @Test
    void defaultStopsAtUhvAndDeveloperModeRestoresAllTiers() {
        assertFalse(new ConfigHolder.ClientOptions().showPostUhvContent);
        assertTrue(PostUhvVisibility.isPostUhvHidden());
        assertEquals(9, GTValues.UHV);
        assertTrue(isTierVisible(9));
        for (int tier = 10; tier <= 14; tier++) assertFalse(isTierVisible(tier));

        ConfigHolder.client.showPostUhvContent = true;
        assertFalse(PostUhvVisibility.isPostUhvHidden());
        for (int tier = 9; tier <= 14; tier++) assertTrue(isTierVisible(tier));
        assertFalse(isStackHidden(new ItemStack(Items.DYE, 1, 10)));
    }

    @Test
    void circuitMarkersOverrideProductionTiersInBothDirections() {
        int goowareMainframe = resolveItemTier(Collections.singleton("circuitUev"), () -> 8);
        int spintronicProcessor = resolveItemTier(Collections.singleton("circuitUhv"), () -> 10);
        assertEquals(GTValues.UEV, goowareMainframe);
        assertEquals(GTValues.UHV, spintronicProcessor);
        assertFalse(isTierVisible(goowareMainframe));
        assertTrue(isTierVisible(spintronicProcessor));
        assertEquals(GTValues.OpV, resolveItemTier(Collections.singleton("circuitOpv"), () -> 8));
        assertEquals(GTValues.MAX, resolveItemTier(Collections.singleton("circuitMax"), () -> 8));
        assertFalse(isTierVisible(resolveItemTier(Collections.singleton("circuitBoard"), () -> 10)));
        assertFalse(isTierVisible(resolveItemTier(Collections.emptySet(), () -> 10)));
    }

    @Test
    void machineSuffixMustBeACompleteTier() {
        assertFalse(PostUhvVisibility.hasPostUhvSuffix("hull.uhv"));
        assertTrue(PostUhvVisibility.hasPostUhvSuffix("tiered_hatch.uev"));
        assertTrue(PostUhvVisibility.hasPostUhvSuffix("addon_controller_uiv"));
        assertTrue(PostUhvVisibility.hasPostUhvSuffix("addon.uxv"));
        assertTrue(PostUhvVisibility.hasPostUhvSuffix("addon.opv"));
        assertTrue(PostUhvVisibility.hasPostUhvSuffix("addon.max"));
        assertFalse(PostUhvVisibility.hasPostUhvSuffix("addon.maximum"));
        assertFalse(PostUhvVisibility.hasPostUhvSuffix("climax"));
        assertFalse(PostUhvVisibility.hasPostUhvSuffix("addon.uev.preview"));
        assertFalse(PostUhvVisibility.hasPostUhvSuffix("addon"));
    }

    @Test
    void voltageLimitIsInclusiveAndUsesLongConsumption() {
        long limit = GTValues.V[GTValues.UHV];
        assertEquals(2_097_152L, limit);
        Recipe atLimit = RecipeUnitTestFixtures.recipe(20, limit);
        Recipe above = RecipeUnitTestFixtures.recipe(20, limit + 1);
        assertFalse(isRecipeHidden(atLimit));
        assertTrue(isRecipeHidden(above));
        assertTrue(isRecipeHidden(RecipeUnitTestFixtures.recipe(20, Long.MAX_VALUE)));
        assertFalse(isRecipeHidden(RecipeUnitTestFixtures.recipe(20, -limit - 1)));
        ConfigHolder.client.showPostUhvContent = true;
        assertFalse(isRecipeHidden(above));
    }

    @Test
    void aSingleHiddenOutputSuppressesAnOtherwiseVisibleRecipe() {
        ItemStack visible = new ItemStack(Items.DYE, 1, 9);
        ItemStack hidden = new ItemStack(Items.DYE, 1, 10);
        Recipe mixed = RecipeUnitTestFixtures.recipeWithStacks(Collections.emptyList(), Collections.emptyList(),
                Arrays.asList(visible, hidden), Collections.emptyList());
        Recipe ordinary = RecipeUnitTestFixtures.recipeWithStacks(Collections.emptyList(), Collections.emptyList(),
                Arrays.asList(ItemStack.EMPTY, visible), Collections.emptyList());
        assertFalse(isRecipeHidden(ordinary));
        assertTrue(isRecipeHidden(mixed));
        ConfigHolder.client.showPostUhvContent = true;
        assertFalse(isRecipeHidden(mixed));
    }

    @Test
    void chancedOutputIsCheckedEvenWhenTheMainOutputIsVisible() {
        ItemStack visible = new ItemStack(Items.DYE, 1, 9);
        Recipe base = RecipeUnitTestFixtures.recipeWithStacks(Collections.emptyList(), Collections.emptyList(),
                Collections.singletonList(visible), Collections.emptyList());
        RecipeBuilder<?> builder = new RecipeBuilder<>(base, null);
        builder.chancedOutput(new ItemStack(Items.DYE, 1, 10), 1, 0);
        Recipe withChance = builder.build().getResult();
        assertFalse(isRecipeHidden(base));
        assertTrue(isRecipeHidden(withChance));
        ConfigHolder.client.showPostUhvContent = true;
        assertFalse(isRecipeHidden(withChance));
    }

    @Test
    void eachRequiredUhvSlotNeedsItsOwnVisibleAlternative() {
        ItemStack hidden = new ItemStack(Items.DYE, 1, 10);
        ItemStack visible = new ItemStack(Items.DYE, 1, 9);
        GTRecipeInput required = new GTRecipeItemInput(hidden).setNonConsumable();
        GTRecipeInput alternatives = new GTRecipeItemInput(hidden, visible);
        assertTrue(isRecipeHidden(uhvRecipe(alternatives, required)));
        assertFalse(isRecipeHidden(uhvRecipe(alternatives)));
        assertEquals(2, alternatives.getInputStacks().length);
        assertTrue(alternatives.acceptsStack(hidden));
        ConfigHolder.client.showPostUhvContent = true;
        assertFalse(isRecipeHidden(uhvRecipe(required)));
    }

    @Test
    void emptyPlaceholdersNeitherRequireNorProvideAnIngredient() {
        ItemStack hidden = new ItemStack(Items.DYE, 1, 10);
        ItemStack visible = new ItemStack(Items.DYE, 1, 9);
        ItemStack[] placeholders = { ItemStack.EMPTY };
        ItemStack[] hiddenOnly = { ItemStack.EMPTY, hidden };
        ItemStack[] mixed = { hidden, ItemStack.EMPTY, visible };
        assertFalse(PostUhvVisibility.isInputHidden(placeholders));
        assertTrue(PostUhvVisibility.isInputHidden(hiddenOnly));
        assertFalse(PostUhvVisibility.isInputHidden(mixed));
        assertFalse(isRecipeHidden(uhvRecipe(new GTRecipeItemInput(hidden, 0))));
        assertTrue(isRecipeHidden(uhvRecipe(new GTRecipeItemInput(hidden, 1))));
    }

    @Test
    void wildcardSearchStillExpandsAndMatchesHiddenVariants() {
        ItemStack hidden = new ItemStack(Items.DYE, 1, 10);
        assertTrue(isStackHidden(hidden));
        NonNullList<ItemStack> display = NonNullList.create();
        Items.DYE.getSubItems(CreativeTabs.SEARCH, display);
        assertEquals(16, display.size());
        display.removeIf(PostUhvVisibility::isStackHidden);
        assertEquals(15, display.size());

        GTRecipeInput wildcard = new GTRecipeItemInput(new ItemStack(Items.DYE, 1, GTValues.W));
        assertEquals(16, wildcard.getInputStacks().length);
        assertTrue(wildcard.acceptsStack(hidden));
        assertFalse(isRecipeHidden(uhvRecipe(wildcard)));
    }

    private static Recipe uhvRecipe(GTRecipeInput... inputs) {
        return RecipeUnitTestFixtures.recipe(Arrays.asList(inputs), 20, GTValues.V[GTValues.UHV],
                new RecipePropertyStorageImpl());
    }
}
