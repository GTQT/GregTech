package gregtech.api.worldgen;

import gregtech.api.worldgen.bedrockFluids.BedrockFluidVeinHandler;
import gregtech.api.worldgen.bedrockOres.OreVeinHandler;
import gregtech.api.worldgen.bedrockOres.VeinType;
import gregtech.api.worldgen.config.BedrockFluidDepositBuilder;
import gregtech.api.worldgen.config.BedrockFluidDepositDefinition;
import gregtech.api.worldgen.config.WorldConfigUtils;

import net.minecraft.init.Bootstrap;
import net.minecraft.world.WorldProviderEnd;
import net.minecraft.world.WorldProviderHell;
import net.minecraft.world.WorldProviderSurface;
import net.minecraftforge.fluids.FluidRegistry;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DepositRulesTest {

    @BeforeAll
    static void registerVanillaTypes() {
        Bootstrap.register();
    }

    @Test
    void configuredDimensionFiltersDistinguishProviderClassNameAndId() {
        WorldProviderEnd end = new WorldProviderEnd();
        WorldProviderHell nether = new WorldProviderHell();
        WorldProviderSurface surface = new WorldProviderSurface();
        end.setDimension(41);
        assertTrue(WorldConfigUtils.predicateDimension(41).test(end));
        assertFalse(WorldConfigUtils.predicateDimension(1).test(end));
        assertTrue(WorldConfigUtils.predicateDimensionName("THE_END").test(end));
        assertTrue(WorldConfigUtils.predicateIsNether().test(nether));
        assertFalse(WorldConfigUtils.predicateIsNether().test(surface));
        assertTrue(WorldConfigUtils.predicateIsEnd().test(end));
        assertFalse(WorldConfigUtils.predicateIsEnd().test(nether));
        assertTrue(WorldConfigUtils.predicateIsSurfaceWorld().test(surface));
    }

    @Test
    void fluidBuilderRejectsMissingFluidAndClampsDepletionChance() {
        BedrockFluidDepositBuilder builder = BedrockFluidDepositBuilder.definitionBuilder("test:water")
                .yields(4, 10).depletion(5, 111, 1).weight(19).dimensionId(-1, 41).biomeWeightModifier(b -> -20);
        assertThrows(IllegalStateException.class, builder::build);
        Map<BedrockFluidDepositDefinition, Integer> before = new LinkedHashMap<>(BedrockFluidVeinHandler.veinList);
        try {
            BedrockFluidDepositDefinition deposit = builder.fluid(FluidRegistry.WATER).build();
            assertEquals(100, deposit.getDepletionChance());
            assertEquals(4, deposit.getMinimumYield());
            assertEquals(10, deposit.getMaximumYield());
            assertEquals(0, VeinSelection.effectiveWeight(deposit.getWeight(), deposit.getBiomeWeightModifier().apply(null)));
            WorldProviderEnd end = new WorldProviderEnd();
            end.setDimension(41);
            assertTrue(deposit.getDimensionFilter().test(end));
            end.setDimension(1);
            assertFalse(deposit.getDimensionFilter().test(end));
        } finally {
            BedrockFluidVeinHandler.veinList.clear();
            BedrockFluidVeinHandler.veinList.putAll(before);
            BedrockFluidVeinHandler.recalculateChances(true);
        }
    }

    @Test
    void addingDepositsInvalidatesCachedDimensionWeightsAndIgnoresDisabledVeins() {
        Map<VeinType, Integer> before = new LinkedHashMap<>(OreVeinHandler.veinList);
        try {
            OreVeinHandler.veinList.clear();
            OreVeinHandler.addOreDeposit(new VeinType("global").setWeight(5));
            assertEquals(5, OreVeinHandler.getTotalWeight(-1));
            OreVeinHandler.addOreDeposit(new VeinType("nether").setWeight(20).addDimension(-1));
            OreVeinHandler.addOreDeposit(new VeinType("disabled").setWeight(-2));
            assertEquals(25, OreVeinHandler.getTotalWeight(-1));
            assertEquals(5, OreVeinHandler.getTotalWeight(0));
            assertEquals(25, OreVeinHandler.getTotalWeight(-1));
            OreVeinHandler.addOreDeposit(new VeinType("overflow").setWeight(Integer.MAX_VALUE));
            assertThrows(ArithmeticException.class, () -> OreVeinHandler.getTotalWeight(0));
        } finally {
            OreVeinHandler.veinList.clear();
            OreVeinHandler.veinList.putAll(before);
            OreVeinHandler.recalculateChances();
        }
    }
}
