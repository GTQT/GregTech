package gregtech.loaders.recipe.handlers;

import gregtech.api.GregTechAPI;
import gregtech.api.recipes.RecipeBuilder;
import gregtech.api.recipes.RecipeMaps;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.unification.stack.MaterialStack;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.List;

import static gregtech.api.GTValues.LV;
import static gregtech.api.GTValues.VA;
import static gregtech.api.unification.material.info.MaterialFlags.DECOMPOSITION_BY_CENTRIFUGING;
import static gregtech.api.unification.material.info.MaterialFlags.DECOMPOSITION_BY_ELECTROLYZING;
import static gregtech.api.unification.material.info.MaterialFlags.DISABLE_DECOMPOSITION;

public class DecompositionRecipeHandler {

    public static void runRecipeGeneration() {
        for (Material material : GregTechAPI.materialManager.getRegisteredMaterials()) {
            OrePrefix prefix = material.hasProperty(PropertyKey.DUST) ? OrePrefix.dust : null;
            processDecomposition(prefix, material);
        }
    }

    private static void processDecomposition(OrePrefix decomposePrefix, Material material) {
        List<MaterialStack> components = material.getMaterialComponents();
        if (!DecompositionRecipeHelper.canDecompose(
                components.size(),
                material.hasFlag(DECOMPOSITION_BY_ELECTROLYZING),
                material.hasFlag(DECOMPOSITION_BY_CENTRIFUGING),
                material.hasFlag(DISABLE_DECOMPOSITION),
                decomposePrefix != null,
                material.hasProperty(PropertyKey.FLUID))) {
            return;
        }

        List<ItemStack> outputs = new ArrayList<>();
        List<FluidStack> fluidOutputs = new ArrayList<>();
        int totalInputAmount = 0;

        // compute outputs
        for (MaterialStack component : components) {
            totalInputAmount = DecompositionRecipeHelper.accumulateAmount(totalInputAmount, component.amount);
            if (component.material.hasProperty(PropertyKey.DUST)) {
                int dustCount = DecompositionRecipeHelper.clampComponentCount(component.amount);
                if (dustCount > 0) {
                    outputs.add(OreDictUnifier.get(OrePrefix.dust, component.material, dustCount));
                }
            } else if (component.material.hasProperty(PropertyKey.FLUID)) {
                int fluidAmount = DecompositionRecipeHelper.computeFluidAmountMb(component.amount);
                if (fluidAmount > 0) {
                    FluidStack fluidStack = component.material.getFluid(fluidAmount);
                    if (fluidStack != null) {
                        fluidOutputs.add(fluidStack);
                    }
                }
            }
        }

        if (totalInputAmount <= 0 || (outputs.isEmpty() && fluidOutputs.isEmpty())) {
            return;
        }

        FluidStack fluidInput = null;
        if (decomposePrefix == null) {
            fluidInput = material.getFluid(DecompositionRecipeHelper.FLUID_UNIT_MB);
            if (fluidInput == null) {
                return;
            }
        }

        // only reduce items
        if (decomposePrefix != null) {
            List<Integer> materialAmounts = new ArrayList<>();
            outputs.forEach(itemStack -> materialAmounts.add(itemStack.getCount()));
            fluidOutputs.forEach(fluidStack -> materialAmounts.add(
                    fluidStack.amount / DecompositionRecipeHelper.FLUID_UNIT_MB));

            int highestDivisor = DecompositionRecipeHelper.computeReductionDivisor(totalInputAmount, materialAmounts);

            // divide components
            if (highestDivisor != 1) {
                List<ItemStack> reducedOutputs = new ArrayList<>();

                for (ItemStack itemStack : outputs) {
                    ItemStack reducedStack = itemStack.copy();
                    reducedStack.setCount(reducedStack.getCount() / highestDivisor);
                    reducedOutputs.add(reducedStack);
                }

                List<FluidStack> reducedFluidOutputs = new ArrayList<>();

                for (FluidStack fluidStack : fluidOutputs) {
                    FluidStack reducedFluidStack = fluidStack.copy();
                    reducedFluidStack.amount /= highestDivisor;
                    reducedFluidOutputs.add(reducedFluidStack);
                }

                outputs = reducedOutputs;
                fluidOutputs = reducedFluidOutputs;
                totalInputAmount /= highestDivisor;
            }
        }

        // generate builder
        RecipeBuilder<?> builder;
        if (material.hasFlag(DECOMPOSITION_BY_ELECTROLYZING)) {
            builder = RecipeMaps.ELECTROLYZER_RECIPES.recipeBuilder()
                    .duration(DecompositionRecipeHelper.computeElectrolyzerDuration(
                            material.getProtons(), totalInputAmount))
                    .EUt(DecompositionRecipeHelper.computeElectrolyzerEUt(components.size(), VA[LV]));
        } else {
            builder = RecipeMaps.CENTRIFUGE_RECIPES.recipeBuilder()
                    .duration(DecompositionRecipeHelper.computeCentrifugeDuration(
                            material.getMass(), totalInputAmount))
                    .EUt(VA[LV]);
        }
        builder.outputs(outputs);
        builder.fluidOutputs(fluidOutputs);

        // finish builder
        if (decomposePrefix != null) {
            builder.input(decomposePrefix, material, totalInputAmount);
        } else {
            builder.fluidInputs(fluidInput);
        }

        // register recipe
        builder.buildAndRegister();
    }
}
