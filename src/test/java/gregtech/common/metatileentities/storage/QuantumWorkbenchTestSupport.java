package gregtech.common.metatileentities.storage;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.common.metatileentities.workbench.CraftingRecipeLogic;
import gregtech.common.mui.widget.workbench.CraftingInputSlot;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraft.util.NonNullList;
import net.minecraftforge.items.ItemStackHandler;

final class QuantumWorkbenchTestSupport {

    private QuantumWorkbenchTestSupport() {}

    static CraftingRecipeLogic recipe(ItemHandlerList inventory, Item... inputs) {
        var matrix = new ItemStackHandler(9);
        NonNullList<Ingredient> ingredients = NonNullList.create();
        for (int i = 0; i < inputs.length; i++) {
            matrix.setStackInSlot(i, new ItemStack(inputs[i]));
            ingredients.add(Ingredient.fromItem(inputs[i]));
        }
        var recipe = new ShapelessRecipes("", new ItemStack(Items.GOLD_INGOT), ingredients);
        var logic = new CraftingRecipeLogic(null, inventory, matrix) {
            @Override public IRecipe getCachedRecipe() { return recipe; }
            @Override public boolean isRecipeValid() { return recipe.matches(getCraftingMatrix(), null); }
        };
        for (int i = 0; i < inputs.length; i++) CraftingInputSlot.create(logic, matrix, i);
        return logic;
    }
}
