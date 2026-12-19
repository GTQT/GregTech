package gregtech.api.recipes.properties.impl;

import gregtech.api.GregTechAPI;
import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TemperaturePropertyOrderTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void temperaturePropertySerializationAndExtremeCoilComparator() {
        TemperatureProperty prop = TemperatureProperty.getInstance();
        assertSame(prop, GregTechAPI.RECIPE_PROPERTIES.get(TemperatureProperty.KEY));
        assertEquals(2700, prop.deserialize(prop.serialize(2700)));

        assertEquals(0, TemperatureProperty.compareCoilTemperatures(1801, 1801));
        assertTrue(TemperatureProperty.compareCoilTemperatures(Integer.MAX_VALUE, Integer.MIN_VALUE) < 0);
        assertTrue(TemperatureProperty.compareCoilTemperatures(Integer.MIN_VALUE, Integer.MAX_VALUE) > 0);
        assertTrue(TemperatureProperty.compareCoilTemperatures(1802, 1801) < 0);

        TreeMap<Integer, String> ordered = new TreeMap<>(TemperatureProperty::compareCoilTemperatures);
        ordered.put(Integer.MIN_VALUE, "min");
        ordered.put(1801, "mid");
        ordered.put(1802, "mat");
        ordered.put(Integer.MAX_VALUE, "max");
        assertEquals(Integer.MAX_VALUE, ordered.firstKey());
        assertEquals(Integer.MIN_VALUE, ordered.lastKey());
        assertThrows(NullPointerException.class, () -> TemperatureProperty.registerCoilType(1000, null, null));
    }
}
