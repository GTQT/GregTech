package gregtech.common;

import gregtech.api.GTValues;

import net.minecraftforge.common.config.Config;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigHolderTest {

    @Test
    void allNestedConfigObjectsAreNonNullByDefault() {
        assertNotNull(ConfigHolder.client);
        assertNotNull(ConfigHolder.client.guiConfig);
        assertNotNull(ConfigHolder.client.armorHud);
        assertNotNull(ConfigHolder.client.wirelessHud);
        assertNotNull(ConfigHolder.client.wirelessComputationHud);
        assertNotNull(ConfigHolder.client.shader);
        assertNotNull(ConfigHolder.client.shader.fusionBloom);
        assertNotNull(ConfigHolder.client.shader.heatEffectBloom);
        assertNotNull(ConfigHolder.client.toolbeltConfig);
        assertNotNull(ConfigHolder.client.topConfig);
        assertNotNull(ConfigHolder.compat);
        assertNotNull(ConfigHolder.compat.energy);
        assertNotNull(ConfigHolder.compat.ae2);
        assertNotNull(ConfigHolder.machines);
        assertNotNull(ConfigHolder.misc);
        assertNotNull(ConfigHolder.recipes);
        assertNotNull(ConfigHolder.tools);
        assertNotNull(ConfigHolder.tools.nanoSaber);
        assertNotNull(ConfigHolder.tools.armorHud);
        assertNotNull(ConfigHolder.multiblockMover);
        assertNotNull(ConfigHolder.worldgen);
        assertNotNull(ConfigHolder.vanillaOptimizeOptions);
        assertNotNull(ConfigHolder.globalMultiblocks);
        assertNotNull(ConfigHolder.nuclear);
        assertNotNull(ConfigHolder.nuclearMisc);
        assertNotNull(ConfigHolder.difficultyMode);
    }

    @Test
    void allRangeAnnotationsMatchFieldTypesAndContainDefaultValues() throws Exception {
        ConfigHolder holder = new ConfigHolder();
        int checkedRanges = validateConfigTree(holder, ConfigHolder.class);
        assertTrue(checkedRanges >= 40);
        assertTrue(ConfigHolder.multiblockMover.maxBlocks >= 1 && ConfigHolder.multiblockMover.maxBlocks <= 16384);
        assertTrue(ConfigHolder.machines.delayStructureCheckSample >= 0.05 &&
                ConfigHolder.machines.delayStructureCheckSample <= 1.0);
        assertTrue(ConfigHolder.client.maxNumSounds >= 28 && ConfigHolder.client.maxNumSounds <= 2048);
        assertTrue(ConfigHolder.misc.flintChanceToCreateFire >= 0 &&
                ConfigHolder.misc.flintChanceToCreateFire <= 100);
    }

    @Test
    void bloomThresholdsVoltageTiersAndColorsSatisfySemanticBounds() {
        ConfigHolder.ClientOptions.ShaderOptions shader = new ConfigHolder.ClientOptions.ShaderOptions();
        assertTrue(shader.lowBrightnessThreshold < shader.highBrightnessThreshold);
        assertTrue(shader.fusionBloom.lowBrightnessThreshold < shader.fusionBloom.highBrightnessThreshold);
        assertTrue(shader.heatEffectBloom.lowBrightnessThreshold < shader.heatEffectBloom.highBrightnessThreshold);

        ConfigHolder.ToolOptions tools = new ConfigHolder.ToolOptions();
        int[] tiers = {
                tools.voltageTierNightVision, tools.voltageTierNanoSuit, tools.voltageTierAdvNanoSuit,
                tools.voltageTierQuarkTech, tools.voltageTierAdvQuarkTech, tools.voltageTierImpeller,
                tools.voltageTierAdvImpeller
        };
        for (int tier : tiers) {
            assertTrue(tier >= GTValues.ULV && tier <= GTValues.MAX);
        }

        ConfigHolder.ClientOptions client = new ConfigHolder.ClientOptions();
        assertTrue(client.defaultPaintingColor >= 0 && client.defaultPaintingColor <= 0xFFFFFF);
        assertTrue(client.defaultUIColor >= 0 && client.defaultUIColor <= 0xFFFFFF);
        assertTrue(client.multiblockPreviewColor >= 0 && client.multiblockPreviewColor <= 0xFFFFFF);
        assertTrue(client.multiblockPreviewFontColor >= 0 && client.multiblockPreviewFontColor <= 0xFFFFFF);
    }

    @Test
    void defaultModPrioritiesAndNuclearResolutionRangeMatchExpectations() throws Exception {
        ConfigHolder.CompatibilityOptions compat = new ConfigHolder.CompatibilityOptions();
        assertArrayEquals(new String[] { "minecraft", "gregtech" }, compat.modPriorities);

        ConfigHolder.NuclearOptions nuclear = new ConfigHolder.NuclearOptions();
        assertEquals(100.0D, nuclear.fissionReactorResolution, 1e-9);
        Field field = ConfigHolder.NuclearOptions.class.getField("fissionReactorResolution");
        Config.RangeDouble range = field.getAnnotation(Config.RangeDouble.class);
        assertNotNull(range);
        assertEquals(5.0D, range.min(), 1e-9);
        assertEquals(10000.0D, range.max(), 1e-9);
    }

    private static int validateConfigTree(Object instance, Class<?> type) throws Exception {
        int checked = 0;
        for (Field field : type.getDeclaredFields()) {
            if (!Modifier.isPublic(field.getModifiers()) || field.isSynthetic()) {
                continue;
            }
            Object value = field.get(Modifier.isStatic(field.getModifiers()) ? null : instance);
            checked += validateRangeAnnotations(field, value);
            if (value != null && field.getType().getDeclaringClass() != null &&
                    field.getType().getName().startsWith(ConfigHolder.class.getName() + "$")) {
                checked += validateConfigTree(value, field.getType());
            }
        }
        return checked;
    }

    private static int validateRangeAnnotations(Field field, Object value) {
        Class<?> fieldType = field.getType();
        Config.RangeInt rangeInt = field.getAnnotation(Config.RangeInt.class);
        Config.RangeDouble rangeDouble = field.getAnnotation(Config.RangeDouble.class);
        int checked = 0;
        if (rangeInt != null) {
            assertTrue(fieldType == int.class || fieldType == byte.class || fieldType == short.class,
                    "RangeInt on non-integral field: " + field);
            assertTrue(rangeInt.min() <= rangeInt.max(), "Invalid RangeInt bounds on " + field);
            int num = ((Number) value).intValue();
            assertTrue(num >= rangeInt.min() && num <= rangeInt.max(),
                    "Default out of RangeInt bounds on " + field + ": " + num);
            checked++;
        }
        if (rangeDouble != null) {
            assertTrue(fieldType == double.class || fieldType == float.class,
                    "RangeDouble on non-floating field: " + field);
            assertTrue(rangeDouble.min() <= rangeDouble.max(), "Invalid RangeDouble bounds on " + field);
            double num = ((Number) value).doubleValue();
            assertTrue(num >= rangeDouble.min() && num <= rangeDouble.max(),
                    "Default out of RangeDouble bounds on " + field + ": " + num);
            checked++;
        }
        return checked;
    }
}
