package gregtech.api.recipes.ingredients;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.ingredients.nbtmatch.NBTCondition;
import gregtech.api.recipes.ingredients.nbtmatch.NBTMatcher;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTRecipeInputBaseAndNbtTest {

    private static IModuleManager previousModuleManager;
    private static Fluid fluid;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        fluid = RecipeUnitTestFixtures.testFluid("s2_base_input_fluid");
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void baseDefaultsAndDeprecatedGetOrCreate() {
        GTRecipeInput custom = new GTRecipeInput() {
            @Override protected GTRecipeInput copy() { return this; }
            @Override public GTRecipeInput copyWithAmount(int amount) { return this; }
            @Override protected int computeHash() { return 1; }
            @Override public boolean equals(Object obj) { return this == obj; }
            @Override public boolean equalIgnoreAmount(GTRecipeInput input) { return this == input; }
        };
        assertSame(custom, GTRecipeInput.getOrCreate(custom));
        assertNull(custom.getInputStacks());
        assertNull(custom.getInputFluidStack());
        assertFalse(custom.isOreDict());
        assertEquals(-1, custom.getOreDict());
        assertFalse(custom.acceptsStack(null));
        assertFalse(custom.acceptsFluid(null));
        assertFalse(custom.hasNBTMatchingCondition());
        assertNull(custom.getNBTMatcher());
        assertNull(custom.getNBTMatchingCondition());
        assertFalse(custom.isNonConsumable());
        assertEquals(GTRecipeInput.SORTING_ORDER_COMMON, custom.getSortingOrder());
    }

    @Test
    void withAmountNonConsumableAndNbtConditionRespectCachedFlag() {
        GTRecipeItemInput uncached = new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT, 2));
        assertSame(uncached, uncached.withAmount(2));
        assertSame(uncached, uncached.withAmount(5));
        assertEquals(5, uncached.getAmount());
        assertSame(uncached, uncached.setNonConsumable());
        assertSame(uncached, uncached.setNonConsumable());
        assertEquals(GTRecipeInput.SORTING_ORDER_NC, uncached.getSortingOrder());
        assertSame(uncached, uncached.setNBTMatchingCondition(NBTMatcher.ANY, NBTCondition.ANY));
        assertTrue(uncached.hasNBTMatchingCondition());

        GTRecipeItemInput cached = new GTRecipeItemInput(new ItemStack(Items.GOLD_INGOT, 2));
        cached.setCached();
        assertTrue(cached.isCached());
        GTRecipeInput changedAmt = cached.withAmount(7);
        assertNotSame(cached, changedAmt);
        assertEquals(2, cached.getAmount());
        assertEquals(7, changedAmt.getAmount());
        GTRecipeInput nonCons = cached.setNonConsumable();
        assertNotSame(cached, nonCons);
        assertFalse(cached.isNonConsumable());
        assertTrue(nonCons.isNonConsumable());
        GTRecipeInput withNbt = cached.setNBTMatchingCondition(NBTMatcher.ANY, NBTCondition.ANY);
        assertNotSame(cached, withNbt);
        assertFalse(cached.hasNBTMatchingCondition());
        assertTrue(withNbt.hasNBTMatchingCondition());
        assertTrue(GTRecipeInput.RECIPE_INPUT_COMPARATOR.compare(cached, nonCons) < 0);
    }

    @Test
    void writeAndReadNbtForItemOreFluidUnknownAndMissingFluid() {
        GTRecipeItemInput item = new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT, 3));
        GTRecipeInput itemOut = GTRecipeInput.readFromNBT(GTRecipeInput.writeToNBT(item));
        assertNotNull(itemOut);
        assertEquals(3, itemOut.getAmount());
        assertTrue(itemOut.acceptsStack(new ItemStack(Items.IRON_INGOT)));

        GTRecipeOreInput ore = new GTRecipeOreInput("s2BaseNbtOre", 4);
        GTRecipeInput oreOut = GTRecipeInput.readFromNBT(GTRecipeInput.writeToNBT(ore));
        assertNotNull(oreOut);
        assertEquals(4, oreOut.getAmount());
        assertEquals(ore.getOreDict(), oreOut.getOreDict());

        GTRecipeFluidInput fl = new GTRecipeFluidInput(new FluidStack(fluid, 250));
        GTRecipeInput flOut = GTRecipeInput.readFromNBT(GTRecipeInput.writeToNBT(fl));
        assertNotNull(flOut);
        assertEquals(250, flOut.getAmount());
        assertTrue(flOut.acceptsFluid(new FluidStack(fluid, 100)));

        assertNull(GTRecipeInput.readFromNBT(new NBTTagCompound()));

        NBTTagCompound badFluid = new NBTTagCompound();
        NBTTagCompound fluidTag = new NBTTagCompound();
        fluidTag.setString("FluidName", "s2_missing_fluid_for_b15");
        fluidTag.setInteger("Amount", 100);
        badFluid.setTag("fluid", fluidTag);
        badFluid.setInteger("amount", 100);
        assertNull(GTRecipeInput.readFromNBT(badFluid));
    }

    @Test
    void internalEntryMapsSupportReadWriteAndSingletonExpansion() {
        ItemStack s1 = new ItemStack(Items.IRON_INGOT, 1, 5);
        NBTTagCompound t1 = new NBTTagCompound();
        t1.setInteger("k", 1);
        ItemStack s2 = new ItemStack(Items.GOLD_INGOT, 1, 6);
        s2.setTagCompound(t1);
        ItemStack s3 = new ItemStack(Items.COAL, 1, 7);
        GTRecipeInput.ItemToMetaList itemEntry = new GTRecipeInput.ItemToMetaList(s1);
        assertSame(Items.IRON_INGOT, itemEntry.getKey());
        itemEntry.addStackToLists(s2);
        itemEntry.addStackToLists(s3);
        assertEquals(3, itemEntry.getValue().size());
        List<GTRecipeInput.MetaToTAGList> metas = itemEntry.getValue();
        assertSame(metas, itemEntry.setValue(metas));

        GTRecipeInput.MetaToTAGList metaEntry = new GTRecipeInput.MetaToTAGList(s1);
        assertEquals(Integer.valueOf(5), metaEntry.getKey());
        assertEquals(5, metaEntry.getIntKey());
        metaEntry.addStackToList(s2);
        metaEntry.addStackToList(s3);
        assertEquals(3, metaEntry.getValue().size());
        List<GTRecipeInput.TagToStack> tags = metaEntry.getValue();
        assertSame(tags, metaEntry.setValue(tags));

        GTRecipeInput.TagToStack tagEntry = new GTRecipeInput.TagToStack(s2);
        assertEquals(t1, tagEntry.getKey());
        assertSame(s2, tagEntry.getValue());
        assertSame(s3, tagEntry.setValue(s3));
    }
}
