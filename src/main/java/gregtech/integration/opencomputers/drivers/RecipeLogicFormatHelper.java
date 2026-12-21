package gregtech.integration.opencomputers.drivers;

import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.chance.output.impl.ChancedFluidOutput;
import gregtech.api.recipes.chance.output.impl.ChancedItemOutput;
import gregtech.api.recipes.ingredients.GTRecipeInput;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.items.IItemHandler;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class RecipeLogicFormatHelper {

    private RecipeLogicFormatHelper() {}

    @Nullable
    static Map<String, Object> formatCurrentRecipe(@Nullable Recipe previousRecipe, boolean isActive) {
        if (previousRecipe == null || !isActive) {
            return null;
        }
        Map<String, Object> recipe = new Object2ObjectOpenHashMap<>();
        recipe.put("duration", previousRecipe.getDuration());
        recipe.put("EUt", previousRecipe.getEUt());

        List<Map<String, Object>> itemInput = formatItemInputs(previousRecipe.getInputs());
        if (!itemInput.isEmpty()) {
            recipe.put("itemInputs", itemInput);
        }

        List<Map<String, Object>> fluidInput = formatFluidInputs(previousRecipe.getFluidInputs());
        if (!fluidInput.isEmpty()) {
            recipe.put("fluidInputs", fluidInput);
        }

        List<Map<String, Object>> itemOutput = formatItemOutputs(previousRecipe.getOutputs());
        if (!itemOutput.isEmpty()) {
            recipe.put("itemOutputs", itemOutput);
        }

        List<Map<String, Object>> chancedItemOutput = formatChancedItemOutputs(
                previousRecipe.getChancedOutputs().getChancedEntries());
        if (!chancedItemOutput.isEmpty()) {
            recipe.put("chancedItemOutput", chancedItemOutput);
        }

        List<Map<String, Object>> fluidOutput = formatFluidOutputs(previousRecipe.getFluidOutputs());
        if (!fluidOutput.isEmpty()) {
            recipe.put("fluidOutputs", fluidOutput);
        }

        List<Map<String, Object>> chancedFluidOutput = formatChancedFluidOutputs(
                previousRecipe.getChancedFluidOutputs().getChancedEntries());
        if (!chancedFluidOutput.isEmpty()) {
            recipe.put("chancedFluidOutput", chancedFluidOutput);
        }
        return recipe;
    }

    @NotNull
    static List<Map<String, Object>> formatInventory(@Nullable IItemHandler handler) {
        List<Map<String, Object>> result = new ArrayList<>();
        if (handler == null) {
            return result;
        }
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack itemStack = handler.getStackInSlot(slot);
            if (itemStack == null || itemStack.isEmpty()) continue;
            Map<String, Object> map = new Object2ObjectOpenHashMap<>();
            map.put("count", itemStack.getCount());
            map.put("name", itemStack.getDisplayName());
            result.add(map);
        }
        return result;
    }

    @NotNull
    static List<Map<String, Object>> formatTanks(@Nullable IMultipleTankHandler handler) {
        List<Map<String, Object>> result = new ArrayList<>();
        if (handler == null) {
            return result;
        }
        for (IFluidTank tank : handler.getFluidTanks()) {
            Map<String, Object> map = new Object2ObjectOpenHashMap<>();
            FluidStack fluid = tank.getFluid();
            if (fluid == null) {
                map.put("amount", 0);
                map.put("name", null);
            } else {
                map.put("amount", fluid.amount);
                map.put("name", fluid.getFluid().getName());
            }
            result.add(map);
        }
        return result;
    }

    private static List<Map<String, Object>> formatItemInputs(List<GTRecipeInput> inputs) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (GTRecipeInput input : inputs) {
            for (ItemStack itemStack : input.getInputStacks()) {
                Map<String, Object> entry = new Object2ObjectOpenHashMap<>();
                entry.put("count", input.getAmount());
                entry.put("name", itemStack.getDisplayName());
                result.add(entry);
            }
        }
        return result;
    }

    private static List<Map<String, Object>> formatFluidInputs(List<GTRecipeInput> fluidInputs) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (GTRecipeInput input : fluidInputs) {
            FluidStack fluid = input.getInputFluidStack();
            if (fluid == null) continue;
            Map<String, Object> entry = new Object2ObjectOpenHashMap<>();
            entry.put("amount", input.getAmount());
            entry.put("name", fluid.getFluid().getName());
            result.add(entry);
        }
        return result;
    }

    private static List<Map<String, Object>> formatItemOutputs(List<ItemStack> outputs) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (ItemStack stack : outputs) {
            Map<String, Object> entry = new Object2ObjectOpenHashMap<>();
            entry.put("count", stack.getCount());
            entry.put("name", stack.getDisplayName());
            result.add(entry);
        }
        return result;
    }

    private static List<Map<String, Object>> formatChancedItemOutputs(List<ChancedItemOutput> chancedOutputs) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (ChancedItemOutput chanced : chancedOutputs) {
            Map<String, Object> entry = new Object2ObjectOpenHashMap<>();
            entry.put("chance", chanced.getChance());
            entry.put("boostPerTier", chanced.getChanceBoost());
            entry.put("count", chanced.getIngredient().getCount());
            entry.put("name", chanced.getIngredient().getDisplayName());
            result.add(entry);
        }
        return result;
    }

    private static List<Map<String, Object>> formatFluidOutputs(List<FluidStack> fluidOutputs) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (FluidStack fluid : fluidOutputs) {
            Map<String, Object> entry = new Object2ObjectOpenHashMap<>();
            entry.put("amount", fluid.amount);
            entry.put("name", fluid.getFluid().getName());
            result.add(entry);
        }
        return result;
    }

    private static List<Map<String, Object>> formatChancedFluidOutputs(List<ChancedFluidOutput> chancedFluidOutputs) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (ChancedFluidOutput chanced : chancedFluidOutputs) {
            FluidStack fluid = chanced.getIngredient();
            Map<String, Object> entry = new Object2ObjectOpenHashMap<>();
            entry.put("chance", chanced.getChance());
            entry.put("boostPerTier", chanced.getChanceBoost());
            entry.put("count", fluid.amount);
            entry.put("name", fluid.getFluid().getName());
            result.add(entry);
        }
        return result;
    }
}
