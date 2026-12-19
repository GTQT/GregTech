package gregtech.api.recipes.ingredients;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.ingredients.nbtmatch.ListNBTCondition;
import gregtech.api.recipes.ingredients.nbtmatch.NBTCondition;
import gregtech.api.recipes.ingredients.nbtmatch.NBTMatcher;
import gregtech.api.recipes.ingredients.nbtmatch.NBTTagType;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagInt;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTRecipeInputPersistentIdentityTest {

    private static IModuleManager previousModuleManager;
    private static Fluid fluid;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        fluid = RecipeUnitTestFixtures.testFluid("s2_pid_fluid");
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    private static String matcherTag(NBTMatcher matcher) {
        GTRecipeInput in = new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT));
        if (matcher != null) in.setNBTMatchingCondition(matcher, NBTCondition.ANY);
        return GTRecipeInput.writePersistentIdentityToNBT(in).getString("nbtMatcher");
    }

    private static NBTTagCompound valueTag(Object value) {
        GTRecipeInput in = new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT));
        in.setNBTMatchingCondition(NBTMatcher.EQUAL_TO, new TestCond(NBTTagType.INT, "k", value));
        return GTRecipeInput.writePersistentIdentityToNBT(in).getCompoundTag("nbtCondition").getCompoundTag("value");
    }

    private static class TestCond extends NBTCondition {
        TestCond(NBTTagType type, String key, Object val) { super(type, key, val); }
    }

    @Test
    void writesOreFluidAndItemInputKindsAndRejectsNull() {
        assertThrows(NullPointerException.class, () -> GTRecipeInput.writePersistentIdentityToNBT(null));

        NBTTagCompound ore = GTRecipeInput.writePersistentIdentityToNBT(new GTRecipeOreInput("s2PidOre", 2));
        assertEquals("ore_dict", ore.getString("kind"));
        assertEquals("s2PidOre", ore.getString("oreName"));
        assertTrue(ore.getBoolean("consumable"));

        NBTTagCompound fl = GTRecipeInput.writePersistentIdentityToNBT(new GTRecipeFluidInput(fluid, 50));
        assertEquals("fluid", fl.getString("kind"));
        assertTrue(fl.hasKey("fluid"));

        NBTTagCompound item = GTRecipeInput.writePersistentIdentityToNBT(
                new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT, 1)).setNonConsumable());
        assertEquals("item_stacks", item.getString("kind"));
        assertFalse(item.getBoolean("consumable"));
        assertEquals(1, item.getTagList("stacks", 10).tagCount());
    }

    @Test
    void writesIntegratedCircuitAndCustomInputKinds() {
        IntCircuitIngredient circuit = new IntCircuitIngredient(4) {
            @Override public ItemStack[] getInputStacks() { return new ItemStack[] { null }; }
        };
        assertEquals("integrated_circuit", GTRecipeInput.writePersistentIdentityToNBT(circuit).getString("kind"));

        GTRecipeInput custom = new GTRecipeInput() {
            @Override protected GTRecipeInput copy() { return this; }
            @Override public GTRecipeInput copyWithAmount(int amount) { return this; }
            @Override protected int computeHash() { return 0; }
            @Override public boolean equals(Object obj) { return this == obj; }
            @Override public boolean equalIgnoreAmount(GTRecipeInput input) { return this == input; }
        };
        NBTTagCompound cTag = GTRecipeInput.writePersistentIdentityToNBT(custom);
        assertEquals("custom", cTag.getString("kind"));
        assertFalse(cTag.getString("instance").isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = { "none", "any", "lt", "lte", "gt", "gte", "eq", "req", "npd", "nph", "custom" })
    void describesEveryBuiltInNullAndCustomMatcher(String which) {
        switch (which) {
            case "none": assertEquals("none", matcherTag(null)); break;
            case "any": assertEquals("any", matcherTag(NBTMatcher.ANY)); break;
            case "lt": assertEquals("less_than", matcherTag(NBTMatcher.LESS_THAN)); break;
            case "lte": assertEquals("less_than_or_equal_to", matcherTag(NBTMatcher.LESS_THAN_OR_EQUAL_TO)); break;
            case "gt": assertEquals("greater_than", matcherTag(NBTMatcher.GREATER_THAN)); break;
            case "gte": assertEquals("greater_than_or_equal_to", matcherTag(NBTMatcher.GREATER_THAN_OR_EQUAL_TO)); break;
            case "eq": assertEquals("equal_to", matcherTag(NBTMatcher.EQUAL_TO)); break;
            case "req": assertEquals("recursive_equal_to", matcherTag(NBTMatcher.RECURSIVE_EQUAL_TO)); break;
            case "npd": assertEquals("not_present_or_default", matcherTag(NBTMatcher.NOT_PRESENT_OR_DEFAULT)); break;
            case "nph": assertEquals("not_present_or_has_key", matcherTag(NBTMatcher.NOT_PRESENT_OR_HAS_KEY)); break;
            default: assertTrue(matcherTag((t, c) -> true).startsWith("custom:")); break;
        }
    }

    @Test
    void writesAllConditionValueTypesAndListCondition() {
        assertEquals("null", valueTag(null).getString("kind"));
        assertEquals("nbt", valueTag(new NBTTagInt(3)).getString("kind"));
        assertEquals("condition", valueTag(NBTCondition.create(NBTTagType.INT, "a", 1)).getString("kind"));
        assertEquals("nbt_list", valueTag(Collections.singletonList(new NBTTagInt(2))).getString("kind"));
        assertTrue(valueTag(Arrays.asList("bad")).getString("kind").startsWith("custom:"));
        assertEquals("byte_array", valueTag(new byte[] { 1, 2 }).getString("kind"));
        assertEquals("int_array", valueTag(new int[] { 3, 4 }).getString("kind"));
        assertEquals("long_array", valueTag(new long[] { 5L }).getString("kind"));
        assertEquals("java.lang.Integer", valueTag(7).getString("kind"));
        assertEquals("java.lang.Boolean", valueTag(Boolean.TRUE).getString("kind"));
        assertEquals("java.lang.String", valueTag("hi").getString("kind"));
        assertEquals("java.lang.Character", valueTag('c').getString("kind"));
        assertEquals(NBTTagType.class.getName(), valueTag(NBTTagType.INT).getString("kind"));
        assertTrue(valueTag(new Object()).getString("kind").startsWith("custom:"));

        GTRecipeInput withList = new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT))
                .setNBTMatchingCondition(NBTMatcher.EQUAL_TO,
                        ListNBTCondition.create(NBTTagType.INT, "l", Collections.singletonList(new NBTTagInt(1))));
        NBTTagCompound listCond = GTRecipeInput.writePersistentIdentityToNBT(withList).getCompoundTag("nbtCondition");
        assertEquals("INT", listCond.getString("listTagType"));

        GTRecipeInput nullList = new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT))
                .setNBTMatchingCondition(NBTMatcher.EQUAL_TO, ListNBTCondition.create(null, "l", Collections.emptyList()));
        assertEquals("none", GTRecipeInput.writePersistentIdentityToNBT(nullList)
                .getCompoundTag("nbtCondition").getString("listTagType"));
    }
}
