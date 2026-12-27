package gregtech.integration.jei.recipe;

import gregtech.api.GTValues;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.machines.IResearchRecipeMap;
import gregtech.api.util.AssemblyLineManager;
import gregtech.common.ConfigHolder;
import gregtech.testutil.HeadlessRecipeTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Arrays;
import java.util.Collections;

import static gregtech.integration.jei.recipe.ResearchRecipeVisibility.hasOnlyHiddenTargets;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessRecipeTestExtension.class)
class ResearchRecipeVisibilityTest {

    private boolean previous;

    @BeforeEach
    void hidePostUhv() {
        previous = ConfigHolder.client.showPostUhvContent;
        ConfigHolder.client.showPostUhvContent = false;
    }

    @AfterEach
    void restore() {
        ConfigHolder.client.showPostUhvContent = previous;
    }

    @Test
    void researchRemainsUsefulWhenOneLinkedRecipeIsVisible() {
        IResearchRecipeMap assemblyLine = mock(IResearchRecipeMap.class);
        Recipe hidden = RecipeUnitTestFixtures.recipe(20, GTValues.V[GTValues.UEV]);
        Recipe visible = RecipeUnitTestFixtures.recipe(20, GTValues.V[GTValues.UHV]);
        when(assemblyLine.getDataStickEntry("late")).thenReturn(Collections.singletonList(hidden));
        when(assemblyLine.getDataStickEntry("shared")).thenReturn(Arrays.asList(hidden, visible));
        Recipe late = research("late");
        assertTrue(hasOnlyHiddenTargets(late, assemblyLine));
        assertFalse(hasOnlyHiddenTargets(research("shared"), assemblyLine));
        ConfigHolder.client.showPostUhvContent = true;
        assertFalse(hasOnlyHiddenTargets(late, assemblyLine));
    }

    @Test
    void copyAndUnlinkedRecipesStayVisible() {
        IResearchRecipeMap assemblyLine = mock(IResearchRecipeMap.class);
        when(assemblyLine.getDataStickEntry("unknown")).thenReturn(null);
        when(assemblyLine.getDataStickEntry("empty")).thenReturn(Collections.emptyList());
        Recipe copy = research(null);
        Recipe unknown = research("unknown");
        Recipe empty = research("empty");
        assertFalse(hasOnlyHiddenTargets(copy, assemblyLine));
        assertFalse(hasOnlyHiddenTargets(unknown, assemblyLine));
        assertFalse(hasOnlyHiddenTargets(empty, assemblyLine));
        assertFalse(hasOnlyHiddenTargets(research(""), assemblyLine));
    }

    private static Recipe research(String id) {
        ItemStack data = new ItemStack(Items.PAPER);
        if (id != null) {
            NBTTagCompound tag = new NBTTagCompound();
            AssemblyLineManager.writeResearchToNBT(tag, id);
            data.setTagCompound(tag);
        }
        return RecipeUnitTestFixtures.recipeWithStacks(Collections.emptyList(), Collections.emptyList(),
                Collections.singletonList(data), Collections.emptyList());
    }
}
