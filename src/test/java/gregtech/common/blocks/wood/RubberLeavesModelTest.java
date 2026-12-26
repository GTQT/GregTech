package gregtech.common.blocks.wood;

import gregtech.common.blocks.MetaBlocksHelper;

import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RubberLeavesModelTest {

    @Test
    void nativeMetadataRoundTripsThroughTheItemVariant() {
        String[] expected = {
                "check_decay=false,decayable=true",
                "check_decay=false,decayable=false",
                "check_decay=true,decayable=true",
                "check_decay=true,decayable=false"
        };
        assertEquals(expected.length, RubberLeavesModel.MAX_META + 1);
        for (int meta = 0; meta < expected.length; meta++) {
            String variant = RubberLeavesModel.variant(meta);
            assertEquals(expected[meta], variant);
            assertEquals(meta, WoodBlockHelper.encodeLeavesMeta(
                    variant.endsWith("decayable=true"), variant.startsWith("check_decay=true,")));
        }
    }

    @Test
    void injectedBlockPropertiesCannotChangeTheItemVariant() {
        PropertyBool checkDecay = PropertyBool.create("check_decay");
        PropertyBool decayable = PropertyBool.create("decayable");
        Map<IProperty<?>, Comparable<?>> state = new HashMap<>();
        state.put(decayable, true);
        state.put(checkDecay, false);
        state.put(PropertyBool.create("waterlogged"), true);
        assertEquals("check_decay=false,decayable=true,waterlogged=true",
                MetaBlocksHelper.statePropertiesToString(state));

        state.put(PropertyBool.create("extra"), true);
        for (boolean check : new boolean[] { false, true }) {
            state.put(checkDecay, check);
            int meta = WoodBlockHelper.encodeLeavesMeta((Boolean) state.get(decayable), (Boolean) state.get(checkDecay));
            String itemVariant = RubberLeavesModel.variant(meta);
            assertEquals(itemVariant + ",extra=true,waterlogged=true", MetaBlocksHelper.statePropertiesToString(state));
        }
    }

    @Test
    void itemVariantsExhaustTheBlockstateJsonExactlyOnce() throws IOException {
        String path = "/assets/gregtech/blockstates/rubber_leaves.json";
        JsonObject variants;
        try (InputStream in = RubberLeavesModelTest.class.getResourceAsStream(path)) {
            assertNotNull(in, path);
            variants = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("variants");
        }
        assertEquals(new HashSet<>(Arrays.asList("check_decay", "decayable")), keys(variants));
        Set<String> expected = new HashSet<>();
        for (String check : keys(variants.getAsJsonObject("check_decay"))) {
            for (String decayable : keys(variants.getAsJsonObject("decayable"))) {
                expected.add("check_decay=" + check + ",decayable=" + decayable);
            }
        }
        Set<String> actual = new HashSet<>();
        for (int meta = 0; meta <= RubberLeavesModel.MAX_META; meta++) {
            assertTrue(actual.add(RubberLeavesModel.variant(meta)), "duplicate variant at meta " + meta);
        }
        assertEquals(expected, actual);
    }

    private static Set<String> keys(JsonObject object) {
        return object.entrySet().stream().map(Map.Entry::getKey).collect(Collectors.toSet());
    }
}
