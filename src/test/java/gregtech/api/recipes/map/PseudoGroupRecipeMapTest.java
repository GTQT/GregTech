package gregtech.api.recipes.map;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PseudoGroupRecipeMapTest {

    private static IModuleManager prevModules;
    private static RecipeMap<SimpleRecipeBuilder> m1;
    private static RecipeMap<SimpleRecipeBuilder> m2;
    private static RecipeMap<SimpleRecipeBuilder> m3;
    private static RecipeMap<SimpleRecipeBuilder> m4;
    private static Recipe r1;
    private static Recipe r2;
    private static Recipe r3;
    private static Recipe r4;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        m1 = new RecipeMap<>("s1_pg_m1", new SimpleRecipeBuilder(), r -> null, 2, 1, 0, 0);
        m2 = new RecipeMap<>("s1_pg_m2", new SimpleRecipeBuilder(), r -> null, 2, 1, 0, 0);
        m3 = new RecipeMap<>("s1_pg_m3", new SimpleRecipeBuilder(), r -> null, 2, 1, 0, 0);
        m4 = new RecipeMap<>("s1_pg_m4", new SimpleRecipeBuilder(), r -> null, 2, 1, 0, 0);
        ItemStack stick = new ItemStack(Items.STICK);
        r1 = m1.recipeBuilder().inputs(stick).outputs(new ItemStack(Items.COAL)).duration(10).EUt(16).build().getResult();
        r2 = m2.recipeBuilder().inputs(stick).outputs(new ItemStack(Items.APPLE)).duration(10).EUt(32).build().getResult();
        r3 = m3.recipeBuilder().inputs(stick).outputs(new ItemStack(Items.BREAD)).duration(10).EUt(64).build().getResult();
        r4 = m4.recipeBuilder().inputs(stick).outputs(new ItemStack(Items.PAPER)).duration(10).EUt(128).build().getResult();
        m1.compileRecipe(r1);
        m2.compileRecipe(r2);
        m3.compileRecipe(r3);
        m4.compileRecipe(r4);
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    private static ItemStack taggedStack(int cfg) {
        ItemStack s = new ItemStack(Items.PAPER);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("cfg", cfg);
        s.setTagCompound(tag);
        return s;
    }

    @SuppressWarnings("unchecked")
    @Test
    void builderValidatesGroupSizeAndDisablesJeiVisibility() {
        assertThrows(NullPointerException.class, () -> new PseudoGroupRecipeMapBuilder<>(
                "s1_pg_bad0", new SimpleRecipeBuilder()).group(new RecipeMap[0]).build());
        assertThrows(NullPointerException.class, () -> new PseudoGroupRecipeMapBuilder<>(
                "s1_pg_bad1", new SimpleRecipeBuilder()).group(new RecipeMap[] { m1 }).build());
        assertThrows(NullPointerException.class, () -> new PseudoGroupRecipeMapBuilder<>(
                "s1_pg_bad5", new SimpleRecipeBuilder()).group(new RecipeMap[] { m1, m2, m3, m4, m1 }).build());

        RecipeMap<SimpleRecipeBuilder> pair = new PseudoGroupRecipeMapBuilder<>("s1_pg_pair", new SimpleRecipeBuilder())
                .group(new RecipeMap[] { m1, m2 }).itemInputs(2).itemOutputs(1).fluidInputs(0).fluidOutputs(0).build();
        assertFalse(pair.getRecipeMapUI().isJEIVisible());
        assertTrue(pair.ownsRecipe(r1) && pair.ownsRecipe(r2) && !pair.ownsRecipe(r3));
    }

    @Test
    void getCircuitValueSeamHandlesNullsAndRangeBoundaries() {
        java.util.function.Predicate<ItemStack> isCirc = s -> s.getItem() == Items.PAPER;
        java.util.function.ToIntFunction<ItemStack> getCfg = s -> s.getTagCompound().getInteger("cfg");
        assertEquals(0, PseudoGroupRecipeMapBase.getCircuitValue(
                Arrays.asList(null, taggedStack(19), taggedStack(22)), 1, isCirc, getCfg));
        assertEquals(20, PseudoGroupRecipeMapBase.getCircuitValue(
                Arrays.asList(null, taggedStack(20)), 1, isCirc, getCfg));
        assertEquals(21, PseudoGroupRecipeMapBase.getCircuitValue(
                Collections.singletonList(taggedStack(21)), 1, isCirc, getCfg));
        assertEquals(0, PseudoGroupRecipeMapBase.getCircuitValue(
                Collections.singletonList(new ItemStack(Items.STICK)), 3, isCirc, getCfg));
    }

    private static int fakeCircuit(java.util.List<ItemStack> in, int sz) {
        return PseudoGroupRecipeMapBase.getCircuitValue(in, sz, s -> s.getItem() == Items.PAPER,
                s -> s.getTagCompound().getInteger("cfg"));
    }

    @Test
    void pairTripleAndQuadrupleRouteCircuitsAndRespectNullsAndVoltage() {
        PseudoPairRecipeMap<SimpleRecipeBuilder> pair = new PseudoPairRecipeMap<>(
                "s1_pg_p2", new SimpleRecipeBuilder(), r -> null, 2, 1, 0, 0, m1, m2) {
            @Override protected int getCircuitValue(java.util.List<ItemStack> in, int sz) { return fakeCircuit(in, sz); }
        };
        PseudoTripleRecipeMap<SimpleRecipeBuilder> triple = new PseudoTripleRecipeMap<>(
                "s1_pg_p3", new SimpleRecipeBuilder(), r -> null, 2, 1, 0, 0, m1, m2, m3) {
            @Override protected int getCircuitValue(java.util.List<ItemStack> in, int sz) { return fakeCircuit(in, sz); }
        };
        PseudoQuadrupleRecipeMap<SimpleRecipeBuilder> quad = new PseudoQuadrupleRecipeMap<>(
                "s1_pg_p4", new SimpleRecipeBuilder(), r -> null, 2, 1, 0, 0, m1, m2, m3, m4) {
            @Override protected int getCircuitValue(java.util.List<ItemStack> in, int sz) { return fakeCircuit(in, sz); }
        };
        ItemStack stick = new ItemStack(Items.STICK);
        assertSame(r1, pair.findRecipe(16, Arrays.asList(null, stick, taggedStack(20)), Collections.emptyList(), true));
        assertNull(pair.findRecipe(32, Arrays.asList(stick, taggedStack(20)), Collections.emptyList(), true));
        assertSame(r2, pair.findRecipe(32, Arrays.asList(stick, taggedStack(21)), Collections.emptyList(), false));
        assertNull(pair.findRecipe(32, Arrays.asList(stick, taggedStack(22)), Collections.emptyList(), false));
        assertSame(r3, triple.findRecipe(64, Arrays.asList(stick, taggedStack(22)), Collections.emptyList(), false));
        assertTrue(triple.ownsRecipe(r3) && !triple.ownsRecipe(r4));
        assertSame(r4, quad.findRecipe(128, Arrays.asList(stick, taggedStack(23)), Collections.emptyList(), false));
        assertTrue(quad.ownsRecipe(r4));
    }
}
