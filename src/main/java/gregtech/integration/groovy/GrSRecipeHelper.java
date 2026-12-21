package gregtech.integration.groovy;

import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.integration.RecipeCompatUtil;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import com.cleanroommc.groovyscript.helper.ingredient.GroovyScriptCodeConverter;
import com.cleanroommc.groovyscript.helper.ingredient.NbtHelper;

import java.util.ArrayList;
import java.util.List;

public class GrSRecipeHelper {

    public static String getRecipeRemoveLine(RecipeMap<?> recipeMap, Recipe recipe) {
        List<String> itemStrings = new ArrayList<>();
        for (GTRecipeInput ci : recipe.getInputs()) {
            String expr = formatItemInput(ci);
            if (!expr.isEmpty()) {
                itemStrings.add(expr);
            }
        }
        List<String> fluidStrings = new ArrayList<>();
        for (GTRecipeInput fluidIngredient : recipe.getFluidInputs()) {
            FluidStack stack = fluidIngredient.getInputFluidStack();
            if (stack != null) {
                fluidStrings.add(GroovyScriptCodeConverter.asGroovyCode(stack, false));
            }
        }
        return GroovyScriptHelper.formatRecipeRemoveLine(
                recipeMap.unlocalizedName, recipe.getEUt(), itemStrings, fluidStrings);
    }

    public static String getGroovyItemString(GTRecipeInput recipeInput) {
        return formatItemInput(recipeInput) + ", ";
    }

    private static String formatItemInput(GTRecipeInput recipeInput) {
        ItemStack itemStack = null;
        String itemId = null;
        for (ItemStack item : recipeInput.getInputStacks()) {
            itemId = RecipeCompatUtil.getMetaItemId(item);
            if (itemId != null) {
                itemStack = item;
                break;
            } else if (itemStack == null) {
                itemStack = item;
            }
        }
        String fallbackCode = itemStack != null && itemId == null ?
                GroovyScriptCodeConverter.asGroovyCode(itemStack, false) : null;
        String nbtCode = itemStack != null && itemStack.getTagCompound() != null ?
                NbtHelper.toGroovyCode(itemStack.getTagCompound(), false, false) : null;
        return GroovyScriptHelper.formatGroovyItemExpression(itemId, fallbackCode, nbtCode, recipeInput.getAmount());
    }
}
