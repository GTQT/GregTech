package gregtech.api.recipes.builders;

import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeBuilder;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.RecipeMaps;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import static gregtech.api.recipes.logic.OverclockingLogic.STD_DURATION_FACTOR_INV;

public class UniversalDistillationRecipeBuilder extends RecipeBuilder<UniversalDistillationRecipeBuilder> {

    private boolean doDistilleryRecipes = true;

    public UniversalDistillationRecipeBuilder() {}

    public UniversalDistillationRecipeBuilder(Recipe recipe, RecipeMap<UniversalDistillationRecipeBuilder> recipeMap) {
        super(recipe, recipeMap);
    }

    public UniversalDistillationRecipeBuilder(RecipeBuilder<UniversalDistillationRecipeBuilder> recipeBuilder) {
        super(recipeBuilder);
        if (recipeBuilder instanceof UniversalDistillationRecipeBuilder udb) {
            this.doDistilleryRecipes = udb.doDistilleryRecipes;
        }
    }

    @Override
    public UniversalDistillationRecipeBuilder copy() {
        return new UniversalDistillationRecipeBuilder(this);
    }

    @Override
    public void buildAndRegister() {
        buildAndRegister(RecipeMaps.DISTILLERY_RECIPES);
    }

    void buildAndRegister(@NotNull RecipeMap<SimpleRecipeBuilder> distilleryMap) {
        if (!this.doDistilleryRecipes || !this.inputs.isEmpty() || this.fluidInputs.isEmpty()) {
            super.buildAndRegister();
            return;
        }

        for (int i = 0; i < fluidOutputs.size(); i++) {
            SimpleRecipeBuilder builder = distilleryMap.recipeBuilder().copy()
                    .EUt(Math.max(1, this.EUt / 4))
                    .circuitMeta(i + 1)
                    .cleanroom(getCleanroom());

            int ratio = getRatioForDistillery(this.fluidInputs.get(0).getInputFluidStack(), this.fluidOutputs.get(i),
                    !this.outputs.isEmpty() ? this.outputs.get(0) : null);

            int recipeDuration = (int) (this.duration * STD_DURATION_FACTOR_INV);

            boolean shouldDivide = ratio != 1;

            if (shouldDivide) {
                FluidStack dividedInputFluid = new FluidStack(this.fluidInputs.get(0).getInputFluidStack(),
                        Math.max(1, this.fluidInputs.get(0).getAmount() / ratio));
                FluidStack dividedOutputFluid = new FluidStack(this.fluidOutputs.get(i),
                        Math.max(1, this.fluidOutputs.get(i).amount / ratio));
                builder.fluidInputs(dividedInputFluid)
                        .fluidOutputs(dividedOutputFluid)
                        .duration(Math.max(1, recipeDuration / ratio));

                if (!this.outputs.isEmpty()) {
                    ItemStack stack = this.outputs.get(0).copy();
                    stack.setCount(stack.getCount() / ratio);
                    builder.outputs(stack);
                } else if (!this.chancedOutputs.isEmpty()) {
                    int dividedChance = this.chancedOutputs.get(0).getChance() / this.fluidOutputs.size();
                    if (dividedChance > 0) {
                        builder.chancedOutput(this.chancedOutputs.get(0).getIngredient().copy(), dividedChance,
                                this.chancedOutputs.get(0).getChanceBoost());
                    }
                }
            } else {
                builder.fluidInputs(this.fluidInputs.get(0))
                        .fluidOutputs(this.fluidOutputs.get(i))
                        .outputs(this.outputs)
                        .duration(recipeDuration);

                if (!this.chancedOutputs.isEmpty()) {
                    int dividedChance = this.chancedOutputs.get(0).getChance() / this.fluidOutputs.size();
                    if (dividedChance > 0) {
                        builder.chancedOutput(this.chancedOutputs.get(0).getIngredient(), dividedChance,
                                this.chancedOutputs.get(0).getChanceBoost());
                    }
                }
            }
            builder.buildAndRegister();
        }

        super.buildAndRegister();
    }

    static int getRatioForDistillery(FluidStack fluidInput, FluidStack fluidOutput,
                                     @Nullable ItemStack output) {
        int[] divisors = new int[] { 2, 5, 10, 25, 50 };
        int ratio = -1;

        for (int divisor : divisors) {

            if (!isFluidStackDivisibleForDistillery(fluidInput, divisor))
                continue;

            if (!isFluidStackDivisibleForDistillery(fluidOutput, divisor))
                continue;

            if (output != null && output.getCount() % divisor != 0)
                continue;

            ratio = divisor;
        }

        return Math.max(1, ratio);
    }

    static boolean isFluidStackDivisibleForDistillery(FluidStack fluidStack, int divisor) {
        return fluidStack.amount % divisor == 0 && fluidStack.amount / divisor >= 25;
    }

    // todo expose to CT
    public UniversalDistillationRecipeBuilder disableDistilleryRecipes() {
        this.doDistilleryRecipes = false;
        return this;
    }
}
