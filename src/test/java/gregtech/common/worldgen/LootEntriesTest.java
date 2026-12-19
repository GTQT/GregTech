package gregtech.common.worldgen;

import gregtech.api.items.metaitem.MetaItem.MetaValueItem;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.storage.loot.LootContext;
import net.minecraft.world.storage.loot.LootTable;
import net.minecraft.world.storage.loot.conditions.LootCondition;
import net.minecraft.world.storage.loot.functions.LootFunction;
import net.minecraftforge.common.ForgeHooks;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LootEntriesTest {

    private static IModuleManager prevModules;
    private static MetaValueItem testMetaValue;

    @BeforeAll
    static void registerVanilla() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        testMetaValue = LootEntryMetaItem.getMetaItem("ut_worldgen_loot_meta");
        if (testMetaValue == null) {
            testMetaValue = new StandardMetaItem().addItem(0, "ut_worldgen_loot_meta");
        }
    }

    @AfterAll
    static void restoreState() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void abstractItemLootEntrySkipsEmptyAndRejectsSerialize() {
        AbstractItemLootEntry entry = fixedEntry(ItemStack.EMPTY, new LootFunction[0]);
        List<ItemStack> out = new ArrayList<>();
        entry.addLoot(out, new Random(1L), mock(LootContext.class));
        assertTrue(out.isEmpty());
        assertThrows(UnsupportedOperationException.class,
                () -> entry.serialize(new JsonObject(), mock(JsonSerializationContext.class)));
    }

    @Test
    void abstractItemLootEntryAppliesFunctionsOnlyWhenConditionsPass() {
        LootCondition pass = (r, c) -> true;
        LootCondition fail = (r, c) -> false;
        LootFunction addTwo = new LootFunction(new LootCondition[] { pass }) {
            @Override
            public ItemStack apply(ItemStack stack, Random rand, LootContext context) {
                return new ItemStack(stack.getItem(), stack.getCount() + 2);
            }
        };
        LootFunction skipped = new LootFunction(new LootCondition[] { fail }) {
            @Override
            public ItemStack apply(ItemStack stack, Random rand, LootContext context) {
                return new ItemStack(Items.DIAMOND, 9);
            }
        };
        AbstractItemLootEntry entry = fixedEntry(new ItemStack(Items.IRON_INGOT, 3), new LootFunction[] { addTwo, skipped });
        List<ItemStack> out = new ArrayList<>();
        entry.addLoot(out, new Random(1L), mock(LootContext.class));
        assertEquals(1, out.size());
        assertEquals(Items.IRON_INGOT, out.get(0).getItem());
        assertEquals(5, out.get(0).getCount());
    }

    @Test
    void abstractItemLootEntrySplitsStacksAtOrAboveMaxStackSize() {
        AbstractItemLootEntry entry = fixedEntry(new ItemStack(Items.APPLE, 130), new LootFunction[0]);
        List<ItemStack> out = new ArrayList<>();
        entry.addLoot(out, new Random(1L), mock(LootContext.class));
        assertEquals(3, out.size());
        assertEquals(64, out.get(0).getCount());
        assertEquals(64, out.get(1).getCount());
        assertEquals(2, out.get(2).getCount());
    }

    @Test
    void lootEntryMetaItemHandlesNullMissingAndDeserializeError() {
        LootEntryMetaItem nullEntry = new LootEntryMetaItem(null, 1, 0, new LootFunction[0], new LootCondition[0], "n");
        assertTrue(nullEntry.createItemStack().isEmpty());

        MetaValueItem valueItem = mock(MetaValueItem.class);
        when(valueItem.getStackForm()).thenReturn(new ItemStack(Items.GOLD_INGOT, 2));
        LootEntryMetaItem present = new LootEntryMetaItem(valueItem, 1, 0, new LootFunction[0], new LootCondition[0], "p");
        assertEquals(Items.GOLD_INGOT, present.createItemStack().getItem());
        assertEquals(2, present.createItemStack().getCount());

        assertNull(LootEntryMetaItem.getMetaItem("test:does_not_exist"));
        JsonObject missing = new JsonObject();
        missing.addProperty("name", "test:does_not_exist");
        assertThrows(IllegalArgumentException.class, () -> runInLootContext(() ->
                LootEntryMetaItem.deserialize(missing, mock(JsonDeserializationContext.class), 1, 0, new LootCondition[0])));
    }

    @Test
    void lootEntryMetaItemResolvesAndDeserializesWithAndWithoutFunctions() {
        assertSame(testMetaValue, LootEntryMetaItem.getMetaItem("ut_worldgen_loot_meta"));
        JsonObject noFn = new JsonObject();
        noFn.addProperty("name", "ut_worldgen_loot_meta");
        LootEntryMetaItem[] holder = new LootEntryMetaItem[2];
        runInLootContext(() -> holder[0] = LootEntryMetaItem.deserialize(
                noFn, mock(JsonDeserializationContext.class), 2, 1, new LootCondition[0]));
        assertEquals(2, holder[0].getEffectiveWeight(0.0f));
        assertEquals(3, holder[0].getEffectiveWeight(1.0f));

        JsonObject withFn = new JsonObject();
        withFn.addProperty("name", "ut_worldgen_loot_meta");
        withFn.add("functions", new JsonArray());
        LootFunction addTwo = new LootFunction(new LootCondition[0]) {
            @Override
            public ItemStack apply(ItemStack stack, Random rand, LootContext context) {
                return new ItemStack(Items.EMERALD, stack.getCount() + 2);
            }
        };
        JsonDeserializationContext ctx = mock(JsonDeserializationContext.class);
        when(ctx.deserialize(any(), eq(LootFunction[].class))).thenReturn(new LootFunction[] { addTwo });
        runInLootContext(() -> holder[1] = LootEntryMetaItem.deserialize(withFn, ctx, 4, 0, new LootCondition[0]));
        List<ItemStack> out = new ArrayList<>();
        holder[1].addLoot(out, new Random(1L), mock(LootContext.class));
        assertEquals(1, out.size());
        assertEquals(Items.EMERALD, out.get(0).getItem());
        assertEquals(3, out.get(0).getCount());
    }

    @Test
    void lootEntryOreDictDeserializesWithAndWithoutFunctions() {
        LootEntryOreDict direct = new LootEntryOreDict("ingotUnknownTest", 1, 0,
                new LootFunction[0], new LootCondition[0], "od");
        assertTrue(direct.createItemStack().isEmpty());

        JsonObject noFn = new JsonObject();
        noFn.addProperty("name", "ingotCopper");
        LootEntryOreDict[] holder = new LootEntryOreDict[2];
        runInLootContext(() -> holder[0] = LootEntryOreDict.deserialize(
                noFn, mock(JsonDeserializationContext.class), 2, 1, new LootCondition[0]));
        assertEquals(2, holder[0].getEffectiveWeight(0.0f));
        assertEquals(3, holder[0].getEffectiveWeight(1.0f));

        JsonObject withFn = new JsonObject();
        withFn.addProperty("name", "ingotIron");
        withFn.add("functions", new JsonArray());
        JsonDeserializationContext ctx = mock(JsonDeserializationContext.class);
        when(ctx.deserialize(any(), eq(LootFunction[].class))).thenReturn(new LootFunction[0]);
        runInLootContext(() -> holder[1] = LootEntryOreDict.deserialize(withFn, ctx, 3, 0, new LootCondition[0]));
        assertEquals(3, holder[1].getEffectiveWeight(0.0f));
    }

    private static void runInLootContext(Runnable action) {
        Gson gson = new GsonBuilder().registerTypeAdapter(LootTable.class,
                (JsonDeserializer<LootTable>) (json, type, ctx) -> {
                    action.run();
                    return LootTable.EMPTY_LOOT_TABLE;
                }).create();
        ForgeHooks.loadLootTable(gson, new ResourceLocation("gregtech:test_loot_ctx"), "{}", true, null);
    }

    private static AbstractItemLootEntry fixedEntry(ItemStack stack, LootFunction[] functions) {
        return new AbstractItemLootEntry(1, 0, functions, new LootCondition[0], "fixed") {
            @Override
            protected ItemStack createItemStack() {
                return stack;
            }
        };
    }
}
