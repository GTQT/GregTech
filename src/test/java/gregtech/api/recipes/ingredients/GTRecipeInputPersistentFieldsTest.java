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
import net.minecraft.nbt.NBTTagList;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTRecipeInputPersistentFieldsTest {

    private static IModuleManager prevModules;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    private static NBTTagCompound condValue(NBTCondition cond) {
        GTRecipeInput in = new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT, 3))
                .setNBTMatchingCondition(NBTMatcher.EQUAL_TO, cond);
        return GTRecipeInput.writePersistentIdentityToNBT(in).getCompoundTag("nbtCondition").getCompoundTag("value");
    }

    @Test
    void writesExactTopLevelAndConditionIdentityFields() {
        GTRecipeInput in = new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT, 3))
                .setNBTMatchingCondition(NBTMatcher.EQUAL_TO, NBTCondition.create(NBTTagType.INT, "tier", 7));
        NBTTagCompound root = GTRecipeInput.writePersistentIdentityToNBT(in);
        assertEquals(GTRecipeItemInput.class.getName(), root.getString("inputClass"));
        assertEquals(3, root.getInteger("amount"));
        NBTTagCompound cond = root.getCompoundTag("nbtCondition");
        assertEquals(NBTCondition.class.getName(), cond.getString("conditionClass"));
        assertEquals("INT", cond.getString("tagType"));
        assertEquals("tier", cond.getString("key"));
        assertEquals("7", cond.getCompoundTag("value").getString("value"));
    }

    @Test
    void writesExactSerializedConditionValuesForNbtListsArraysAndRunLocal() {
        NBTTagCompound nbtVal = condValue(new NBTCondition(NBTTagType.INT, "n", new NBTTagInt(4)) {});
        assertEquals(4, ((NBTTagInt) nbtVal.getTag("value")).getInt());

        NBTTagCompound nested = condValue(NBTCondition.create(
                NBTTagType.COMPOUND, "c", NBTCondition.create(NBTTagType.INT, "sub", 9)));
        assertEquals("sub", nested.getCompoundTag("value").getString("key"));

        NBTTagCompound listVal = condValue(ListNBTCondition.create(
                NBTTagType.INT, "l", Collections.singletonList(new NBTTagInt(11))));
        NBTTagList tags = listVal.getTagList("value", 3);
        assertEquals(1, tags.tagCount());
        assertEquals(11, tags.getIntAt(0));

        assertEquals("[1, 2]", condValue(NBTCondition.create(NBTTagType.BYTE_ARRAY, "ba", new byte[] { 1, 2 }))
                .getString("value"));
        assertEquals("[3, 4]", condValue(NBTCondition.create(NBTTagType.INT_ARRAY, "ia", new int[] { 3, 4 }))
                .getString("value"));
        assertEquals("[5, 6]", condValue(NBTCondition.create(NBTTagType.LONG_ARRAY, "la", new long[] { 5L, 6L }))
                .getString("value"));
        assertFalse(condValue(new NBTCondition(NBTTagType.STRING, "u", Arrays.asList("bad")) {})
                .getString("instance").isEmpty());
        assertTrue(condValue(NBTCondition.create(NBTTagType.STRING, "s", "ok")).getString("value").equals("ok"));
    }
}
