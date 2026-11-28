package gregtech.api.recipes.ingredients;

import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.ingredients.nbtmatch.NBTCondition;
import gregtech.api.recipes.ingredients.nbtmatch.NBTMatcher;
import gregtech.api.recipes.map.MapItemStackIngredient;
import gregtech.api.recipes.map.MapItemStackNBTIngredient;
import gregtech.api.recipes.map.MapOreDictNBTIngredient;
import gregtech.api.util.ItemStackHashStrategy;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import it.unimi.dsi.fastutil.objects.Object2IntOpenCustomHashMap;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeInputHashTest {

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
    void isIntegratedCircuitDoesNotWriteNbtOrCorruptHashKey() {
        StandardMetaItem testMeta = new StandardMetaItem();
        MetaItem<?>.MetaValueItem circuitItem = testMeta.addItem(1, "wave5_test_circuit");

        ItemStack circuit = circuitItem.getStackForm();
        Object2IntOpenCustomHashMap<ItemStack> map = new Object2IntOpenCustomHashMap<>(
                ItemStackHashStrategy.comparingAllButCount());
        map.put(circuit, 7);

        assertTrue(IntCircuitIngredient.isIntegratedCircuit(circuit, circuitItem));
        assertEquals(0, IntCircuitIngredient.getCircuitConfiguration(circuit, circuitItem));
        assertFalse(circuit.hasTagCompound());
        assertNull(circuit.getTagCompound());
        assertEquals(7, map.getInt(circuit));
    }

    @Test
    void recipeFluidInputSingleArgCopiesFluidStackAndHashesConsumableFlag() {
        Fluid fluid = RecipeUnitTestFixtures.testFluid("wave5_fluid_input_copy");
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("grade", 1);
        FluidStack mutable = new FluidStack(fluid, 500, tag);
        GTRecipeFluidInput input = new GTRecipeFluidInput(mutable);
        int initialHash = input.hashCode();

        mutable.amount = 9000;
        mutable.tag.setInteger("grade", 99);

        assertEquals(500, input.getAmount());
        assertEquals(500, input.getInputFluidStack().amount);
        assertEquals(1, input.getInputFluidStack().tag.getInteger("grade"));

        NBTTagCompound expectedTag = new NBTTagCompound();
        expectedTag.setInteger("grade", 1);
        GTRecipeFluidInput expected = new GTRecipeFluidInput(new FluidStack(fluid, 500, expectedTag));
        assertEquals(expected, input);
        assertEquals(initialHash, input.hashCode());

        GTRecipeInput nonConsumable = expected.copy().setNonConsumable();
        assertNotEquals(expected, nonConsumable);
        assertNotEquals(expected.hashCode(), nonConsumable.hashCode());
    }

    @Test
    void mapIngredientsEnforceSymmetryReflexivityAndExplicitLookupMatching() {
        ItemStack iron = new ItemStack(Items.IRON_INGOT);
        GTRecipeInput ironInput = new GTRecipeItemInput(iron);
        MapItemStackIngredient lookup = new MapItemStackIngredient(iron, 0, null);
        MapItemStackIngredient stored = new MapItemStackIngredient(iron, ironInput);
        assertEquals(lookup, lookup);
        assertEquals(lookup, stored);
        assertEquals(stored, lookup);
        assertEquals(lookup.hashCode(), stored.hashCode());

        MapOreDictNBTIngredient oreRule = new MapOreDictNBTIngredient(42, null, null);
        MapOreDictNBTIngredient oreQuery = new MapOreDictNBTIngredient(42, null);
        assertEquals(oreRule, oreRule);
        assertEquals(oreQuery, oreQuery);
        assertNotEquals(oreRule, oreQuery);
        assertNotEquals(oreQuery, oreRule);
        assertFalse(oreRule.matchesLookup(oreQuery));

        GTRecipeInput anyIron = new GTRecipeItemInput(iron).setNBTMatchingCondition(NBTMatcher.ANY, NBTCondition.ANY);
        MapItemStackNBTIngredient nbtRule = new MapItemStackNBTIngredient(iron, anyIron);
        MapItemStackNBTIngredient nbtQuery = new MapItemStackNBTIngredient(iron, 0, null);
        assertNotEquals(nbtRule, nbtQuery);
        assertNotEquals(nbtQuery, nbtRule);
        assertTrue(nbtRule.matchesLookup(nbtQuery));
    }
}
