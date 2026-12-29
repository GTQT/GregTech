package gregtech.mixins.bogosorter;

import gregtech.mixins.GregTechLateMixinLoadingPlugin;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.fail;

class DefaultCompatMixinTest {

    private enum Mod {
        GTCEu, GTCE, IC2_EXP, IC2_CLASSIC, QUARK, EXPANDABLE_INVENTORY;

        @Override
        public String toString() {
            return "mod." + name();
        }
    }

    @Test
    void lateLoaderRegistersTheCommonBogoSorterMixinOnce() throws IOException {
        String config = "mixins.gregtech.bogosorter.json";
        GregTechLateMixinLoadingPlugin loader = new GregTechLateMixinLoadingPlugin();
        assertEquals(1, Collections.frequency(loader.getMixinConfigs(), config));
        try (InputStream input = getClass().getResourceAsStream("/" + config)) {
            assertNotNull(input);
            JsonObject json = new JsonParser().parse(new InputStreamReader(input, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            JsonArray mixins = json.getAsJsonArray("mixins");
            assertEquals(1, mixins.size());
            assertEquals(DefaultCompatMixin.class.getName(),
                    json.get("package").getAsString() + "." + mixins.get(0).getAsString());
        }
    }

    @Test
    void onlyLegacyContainerChecksBypassTheOriginalOperation() throws ReflectiveOperationException {
        Method handler = DefaultCompatMixin.class.getDeclaredMethod("gregtech$skipLegacyContainer",
                Object.class, Operation.class);
        handler.setAccessible(true);
        Operation<Boolean> unexpected = args -> fail("Legacy registration should be skipped");
        assertEquals(false, handler.invoke(null, Mod.GTCEu, unexpected));
        assertEquals(false, handler.invoke(null, Mod.GTCE, unexpected));

        for (Mod mod : new Mod[] { Mod.IC2_EXP, Mod.IC2_CLASSIC, Mod.QUARK, Mod.EXPANDABLE_INVENTORY }) {
            for (boolean loaded : new boolean[] { true, false }) {
                Operation<Boolean> original = args -> {
                    assertEquals(1, args.length);
                    assertSame(mod, args[0]);
                    return loaded;
                };
                assertEquals(loaded, handler.invoke(null, mod, original), mod.name());
            }
        }
    }
}
