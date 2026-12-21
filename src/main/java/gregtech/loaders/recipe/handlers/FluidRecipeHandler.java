package gregtech.loaders.recipe.handlers;

import gregtech.api.GregTechAPI;
import gregtech.api.recipes.RecipeMaps;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.CoolantProperty;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.util.GTLog;
import gregtech.common.ConfigHolder;

import static gregtech.api.unification.material.Materials.DistilledWater;
import static gregtech.api.unification.material.Materials.HighPressureSteam;
import static gregtech.api.unification.material.Materials.Steam;
import static gregtech.api.unification.material.Materials.SteamExhaust;
import static gregtech.api.unification.material.Materials.SupercriticalSteam;

public class FluidRecipeHandler {

    public static void runRecipeGeneration() {
        for (Material material : GregTechAPI.materialManager.getRegisteredMaterials()) {
            if (material.hasProperty(PropertyKey.COOLANT))
                processCoolant(material, material.getProperty(PropertyKey.COOLANT));
        }
    }

    public static void processCooling() {
        // steam exhaust generator fuels 200:1
        RecipeMaps.NATURAL_DRAFT_COOLING_TOWER.recipeBuilder()
                .fluidInputs(SteamExhaust.getFluid(800))
                .fluidOutputs(DistilledWater.getFluid(4))
                .duration(1)
                .buildAndRegister();

        // steam generator fuels 160:1
        RecipeMaps.NATURAL_DRAFT_COOLING_TOWER.recipeBuilder()
                .fluidInputs(Steam.getFluid(640))
                .fluidOutputs(DistilledWater.getFluid(4))
                .duration(2)
                .buildAndRegister();

        // high pressure steam fuels 80:1
        RecipeMaps.NATURAL_DRAFT_COOLING_TOWER.recipeBuilder()
                .fluidInputs(HighPressureSteam.getFluid(320))
                .fluidOutputs(DistilledWater.getFluid(4))
                .duration(5)
                .buildAndRegister();

        // gregtech steam fuels 40:1
        RecipeMaps.NATURAL_DRAFT_COOLING_TOWER.recipeBuilder()
                .fluidInputs(SupercriticalSteam.getFluid(160))
                .fluidOutputs(DistilledWater.getFluid(4))
                .duration(10)
                .buildAndRegister();
    }

    /**
     * 低级配方，Core需要重写
     */
    public static void processCoolant(Material mat, CoolantProperty coolant) {
        if (mat == null || coolant == null || coolant.getHotHPCoolant() == null ||
                mat.getFluid() == null || coolant.getHotHPCoolant().getFluid() == null) {
            GTLog.logger.error("Skipping heat exchanger recipes for invalid coolant material {}", mat);
            return;
        }

        Material hotCoolant = coolant.getHotHPCoolant();
        double multiplier = ConfigHolder.nuclear.heatExchangerEfficiencyMultiplier;
        double heatCapacity = coolant.getSpecificHeatCapacity();
        int hotTemp = hotCoolant.getFluid().getTemperature();
        int coldTemp = mat.getFluid().getTemperature();

        registerHeatExchangerPair(mat, hotCoolant, 6, 1, multiplier, heatCapacity, hotTemp, coldTemp);
        registerHeatExchangerPair(mat, hotCoolant, 600, 2, multiplier, heatCapacity, hotTemp, coldTemp);

        // Radiator
        RecipeMaps.HEAT_EXCHANGER_RECIPES.recipeBuilder().duration(10).circuitMeta(3)
                .fluidInputs(hotCoolant.getFluid(8000)).fluidOutputs(mat.getFluid(8000))
                .buildAndRegister();
    }

    private static void registerHeatExchangerPair(Material mat, Material hotCoolant, int waterAmt, int circuitMeta,
                                                  double multiplier, double heatCapacity, int hotTemp, int coldTemp) {
        int coolantAmt = FluidRecipeHelper.computeCoolantAmount(waterAmt, multiplier, heatCapacity, hotTemp, coldTemp);
        if (coolantAmt <= 0) {
            GTLog.logger.error("Invalid coolant amount for {} (hotTemp={}, coldTemp={}, heatCapacity={}, mult={})",
                    mat, hotTemp, coldTemp, heatCapacity, multiplier);
            return;
        }
        int steamAmt = FluidRecipeHelper.computeSteamAmount(waterAmt);
        RecipeMaps.HEAT_EXCHANGER_RECIPES.recipeBuilder().duration(1).circuitMeta(circuitMeta)
                .fluidInputs(hotCoolant.getFluid(coolantAmt), Materials.Water.getFluid(waterAmt))
                .fluidOutputs(mat.getFluid(coolantAmt), Materials.Steam.getFluid(steamAmt)).buildAndRegister();

        RecipeMaps.HEAT_EXCHANGER_RECIPES.recipeBuilder().duration(1).circuitMeta(circuitMeta)
                .fluidInputs(hotCoolant.getFluid(coolantAmt), Materials.DistilledWater.getFluid(waterAmt))
                .fluidOutputs(mat.getFluid(coolantAmt), Materials.Steam.getFluid(steamAmt)).buildAndRegister();
    }
}
