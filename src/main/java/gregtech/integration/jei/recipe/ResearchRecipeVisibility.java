package gregtech.integration.jei.recipe;

import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.machines.IResearchRecipeMap;
import gregtech.api.util.AssemblyLineManager;
import gregtech.api.util.PostUhvVisibility;

import net.minecraft.item.ItemStack;

import java.util.Collection;

public final class ResearchRecipeVisibility {

    private ResearchRecipeVisibility() {}

    public static boolean hasOnlyHiddenTargets(Recipe research, IResearchRecipeMap assemblyLine) {
        boolean linked = false;
        for (ItemStack output : research.getAllItemOutputs()) {
            String id = AssemblyLineManager.readResearchId(output);
            if (id == null) continue;
            Collection<Recipe> targets = assemblyLine.getDataStickEntry(id);
            if (targets == null) continue;
            for (Recipe target : targets) {
                if (!PostUhvVisibility.isRecipeHidden(target)) return false;
                linked = true;
            }
        }
        return linked;
    }
}
