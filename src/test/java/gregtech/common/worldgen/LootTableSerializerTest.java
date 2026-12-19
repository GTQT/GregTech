package gregtech.common.worldgen;

import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;
import net.minecraft.world.storage.loot.LootContext;
import net.minecraft.world.storage.loot.LootEntry;
import net.minecraft.world.storage.loot.conditions.LootCondition;

import com.google.gson.JsonArray;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LootTableSerializerTest {

    @BeforeAll
    static void registerVanilla() {
        Bootstrap.register();
    }

    @Test
    @SuppressWarnings("unchecked")
    void delegateDeserializesRegisteredTypeWithoutConditionsAndDelegatesUnknown() {
        String key = "test:loot_helper_minimal";
        LootEntry expected = mock(LootEntry.class);
        LootEntry fallback = mock(LootEntry.class);
        int[] captured = new int[3];
        LootTableHelper.registerLootEntry(key, (obj, ctx, weight, quality, conds) -> {
            captured[0] = weight;
            captured[1] = quality;
            captured[2] = conds.length;
            return expected;
        });
        JsonDeserializer<LootEntry> delegated = mock(JsonDeserializer.class);
        when(delegated.deserialize(any(), any(), any())).thenReturn(fallback);
        LootTableHelper.LootTableEntrySerializerDelegate delegate =
                new LootTableHelper.LootTableEntrySerializerDelegate(mock(JsonSerializer.class), delegated);
        JsonObject minimal = new JsonObject();
        minimal.addProperty("type", key);
        assertSame(expected, delegate.deserialize(minimal, LootEntry.class, mock(JsonDeserializationContext.class)));
        assertEquals(1, captured[0]);
        assertEquals(0, captured[1]);
        assertEquals(0, captured[2]);
        JsonObject unknown = new JsonObject();
        unknown.addProperty("type", "minecraft:item");
        assertSame(fallback, delegate.deserialize(unknown, LootEntry.class, mock(JsonDeserializationContext.class)));
    }

    @Test
    @SuppressWarnings("unchecked")
    void delegateDeserializesRegisteredTypeWithWeightQualityAndConditions() {
        String key = "test:loot_helper_full";
        LootEntry expected = mock(LootEntry.class);
        int[] captured = new int[3];
        LootTableHelper.registerLootEntry(key, (obj, ctx, weight, quality, conds) -> {
            captured[0] = weight;
            captured[1] = quality;
            captured[2] = conds.length;
            return expected;
        });
        LootTableHelper.LootTableEntrySerializerDelegate delegate =
                new LootTableHelper.LootTableEntrySerializerDelegate(mock(JsonSerializer.class), mock(JsonDeserializer.class));
        JsonObject full = new JsonObject();
        full.addProperty("type", key);
        full.addProperty("weight", 5);
        full.addProperty("quality", 2);
        full.add("conditions", new JsonArray());
        JsonDeserializationContext ctx = mock(JsonDeserializationContext.class);
        when(ctx.deserialize(any(), eq(LootCondition[].class))).thenReturn(new LootCondition[] { mock(LootCondition.class) });
        assertSame(expected, delegate.deserialize(full, LootEntry.class, ctx));
        assertEquals(5, captured[0]);
        assertEquals(2, captured[1]);
        assertEquals(1, captured[2]);
    }

    @Test
    @SuppressWarnings("unchecked")
    void delegateSerializesSerializableEntriesAndDelegatesOthers() {
        JsonSerializer<LootEntry> delegated = mock(JsonSerializer.class);
        JsonElement fallbackJson = new JsonObject();
        when(delegated.serialize(any(), any(), any())).thenReturn(fallbackJson);
        LootTableHelper.LootTableEntrySerializerDelegate delegate =
                new LootTableHelper.LootTableEntrySerializerDelegate(delegated, mock(JsonDeserializer.class));
        JsonSerializationContext ctx = mock(JsonSerializationContext.class);
        when(ctx.serialize(any())).thenReturn(new JsonArray());

        LootEntry noCond = new DummySerializableEntry("test:no_cond", 3, 1, new LootCondition[0]);
        JsonObject out1 = delegate.serialize(noCond, LootEntry.class, ctx).getAsJsonObject();
        assertEquals("test:no_cond", out1.get("type").getAsString());
        assertEquals(3, out1.get("weight").getAsInt());
        assertEquals(1, out1.get("quality").getAsInt());
        assertFalse(out1.has("conditions"));
        assertTrue(out1.get("custom").getAsBoolean());

        LootEntry withCond = new DummySerializableEntry("test:cond", 2, 0, new LootCondition[] { mock(LootCondition.class) });
        JsonObject out2 = delegate.serialize(withCond, LootEntry.class, ctx).getAsJsonObject();
        assertTrue(out2.has("conditions"));

        assertSame(fallbackJson, delegate.serialize(mock(LootEntry.class), LootEntry.class, ctx));
    }

    private static final class DummySerializableEntry extends LootEntry
            implements LootTableHelper.SerializableLootEntry {
        private final String type;
        private final int weight;
        private final int quality;
        private final LootCondition[] conditions;

        DummySerializableEntry(String type, int weight, int quality, LootCondition[] conditions) {
            super(weight, quality, conditions, type);
            this.type = type;
            this.weight = weight;
            this.quality = quality;
            this.conditions = conditions;
        }

        @Override
        public void addLoot(Collection<ItemStack> s, Random r, LootContext c) {}

        @Override
        protected void serialize(JsonObject j, JsonSerializationContext c) {}

        @Override
        public String getType() { return type; }

        @Override
        public int getWeight() { return weight; }

        @Override
        public int getQuality() { return quality; }

        @Override
        public LootCondition[] getConditions() { return conditions; }

        @Override
        public void serializeEntry(JsonObject o, JsonSerializationContext c) { o.addProperty("custom", true); }
    }
}
