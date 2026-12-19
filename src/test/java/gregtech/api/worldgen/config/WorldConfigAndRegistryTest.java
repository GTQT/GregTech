package gregtech.api.worldgen.config;

import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Biomes;
import net.minecraft.init.Blocks;
import net.minecraft.world.WorldProviderEnd;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.biome.Biome;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldConfigAndRegistryTest {

    private static IModuleManager prevModuleManager;

    @BeforeAll
    static void init() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restoreModuleManager() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    @Test
    void worldConfigUtilsResolvesTagsBiomeMapsAndDimensionNames() {
        Map<String, Integer> dict = new LinkedHashMap<>();
        dict.put("overworld/sandy", 10);
        dict.put("DRY", 5);
        Function<Biome, Integer> dictMod = WorldConfigUtils.biomeWeightModifierDictionary(dict);
        assertEquals(15, dictMod.apply(Biomes.DESERT));
        assertEquals(0, dictMod.apply(Biomes.OCEAN));
        assertThrows(IllegalArgumentException.class,
                () -> WorldConfigUtils.biomeWeightModifierDictionary(Collections.singletonMap("no_such_tag", 1)));

        Function<Biome, Integer> mapMod = WorldConfigUtils
                .biomeWeightModifierMap(Collections.singletonMap("minecraft:plains", 30));
        assertEquals(30, mapMod.apply(Biomes.PLAINS));
        assertEquals(0, mapMod.apply(Biomes.DESERT));
        assertThrows(IllegalArgumentException.class,
                () -> WorldConfigUtils.biomeWeightModifierMap(Collections.singletonMap("minecraft:no_such_biome", 1)));

        assertTrue(WorldConfigUtils.predicateDimensionName("the_end").test(new WorldProviderEnd()));
        assertFalse(WorldConfigUtils.predicateDimensionName("the_end").test(new WorldProviderSurface()));
    }

    @Test
    void worldGenRegistryCachesBiomeVeinsInvalidatesOnAddAndExposesInstanceLists() {
        WorldGenRegistry registry = new WorldGenRegistry();
        WorldProviderSurface surface = new WorldProviderSurface();
        OreDepositDefinition positive = baseOre("ut:pos").weight(10).build();
        OreDepositDefinition zero = baseOre("ut:zero").weight(10).biomeWeightModifier(b -> -10).build();
        OreDepositDefinition otherDim = baseOre("ut:end").weight(10).endOnly().build();
        registry.addVeinDefinitions(positive);
        registry.addVeinDefinitions(zero);
        registry.addVeinDefinitions(otherDim);
        registry.addNamedDimension(41, "Moon");

        List<Map.Entry<Integer, OreDepositDefinition>> first =
                registry.getCachedBiomeVeins(surface, Biomes.PLAINS);
        assertEquals(1, first.size());
        assertSame(first, registry.getCachedBiomeVeins(surface, Biomes.PLAINS));

        baseOre("ut:second").weight(20).buildAndRegister(registry);
        assertEquals(2, registry.getCachedBiomeVeins(surface, Biomes.PLAINS).size());
        assertNotNull(WorldGenRegistry.getNamedDimensions());
        assertThrows(UnsupportedOperationException.class, () -> WorldGenRegistry.getOreDeposits().add(positive));
    }

    @Test
    void worldGenRegistryIsolatedInstanceReturnsUnmodifiableRegisteredOreDeposits() {
        WorldGenRegistry registry = new WorldGenRegistry();
        OreDepositDefinition ore = baseOre("ut:instance_ore").build();
        registry.addVeinDefinitions(ore);
        assertTrue(registry.getRegisteredOreDeposits().contains(ore));
        assertThrows(UnsupportedOperationException.class, () -> registry.getRegisteredOreDeposits().add(ore));
        assertThrows(UnsupportedOperationException.class, () -> WorldGenRegistry.getBedrockVeinDeposits().clear());
        assertNotNull(WorldGenRegistry.getOreDeposits());
    }

    private static OreDepositBuilder baseOre(String name) {
        return OreDepositBuilder.definitionBuilder(name)
                .weight(10)
                .density(0.5f)
                .simpleFill(Blocks.STONE.getDefaultState())
                .singleBlockGeneration(1, 2);
    }
}
