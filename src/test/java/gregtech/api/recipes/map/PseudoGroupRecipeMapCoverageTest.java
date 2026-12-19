package gregtech.api.recipes.map;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PseudoGroupRecipeMapCoverageTest {

    private static IModuleManager prevModules;
    private static Fluid f1;
    private static RecipeMap<SimpleRecipeBuilder> m1;
    private static RecipeMap<SimpleRecipeBuilder> m2;
    private static RecipeMap<SimpleRecipeBuilder> m3;
    private static RecipeMap<SimpleRecipeBuilder> m4;
    private static Recipe r1;
    private static Recipe r2;
    private static Recipe r3;
    private static Recipe r4;
    private static Recipe rUnowned;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        f1 = RecipeUnitTestFixtures.testFluid("s13b_pg_f1");
        m1 = new RecipeMap<>("s13b_pg_m1", new SimpleRecipeBuilder(), r -> null, 2, 1, 1, 0);
        m2 = new RecipeMap<>("s13b_pg_m2", new SimpleRecipeBuilder(), r -> null, 2, 1, 1, 0);
        m3 = new RecipeMap<>("s13b_pg_m3", new SimpleRecipeBuilder(), r -> null, 2, 1, 1, 0);
        m4 = new RecipeMap<>("s13b_pg_m4", new SimpleRecipeBuilder(), r -> null, 2, 1, 1, 0);
        r1 = compileFluidRecipe(m1, Items.COAL, 16);
        r2 = compileFluidRecipe(m2, Items.APPLE, 32);
        r3 = compileFluidRecipe(m3, Items.BREAD, 64);
        r4 = compileFluidRecipe(m4, Items.PAPER, 128);
        rUnowned = new RecipeMap<>("s13b_pg_other", new SimpleRecipeBuilder(), r -> null, 1, 1, 1, 0)
                .recipeBuilder().inputs(new ItemStack(Items.STICK)).outputs(new ItemStack(Items.BONE))
                .duration(10).EUt(8).build().getResult();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    private static Recipe compileFluidRecipe(RecipeMap<SimpleRecipeBuilder> map, Item out, int eut) {
        Recipe r = map.recipeBuilder().inputs(new ItemStack(Items.STICK))
                .fluidInputs(new FluidStack(f1, 100)).outputs(new ItemStack(out))
                .duration(10).EUt(eut).build().getResult();
        map.compileRecipe(r);
        return r;
    }

    private static ItemStack circuit(int cfg) {
        ItemStack s = new ItemStack(Items.PAPER);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("cfg", cfg);
        s.setTagCompound(tag);
        return s;
    }

    private static int fakeCircuit(List<ItemStack> in, int sz) {
        return PseudoGroupRecipeMapBase.getCircuitValue(in, sz, s -> s.getItem() == Items.PAPER,
                s -> s.getTagCompound().getInteger("cfg"));
    }

    @Test
    void pairFiltersFluidsOwnsSuperAndRejectsTooLowVoltage() {
        PseudoPairRecipeMap<SimpleRecipeBuilder> pair = new PseudoPairRecipeMap<>(
                "s13b_pg_pair", new SimpleRecipeBuilder(), r -> null, 2, 1, 1, 0, m1, m2) {
            @Override protected int getCircuitValue(List<ItemStack> in, int sz) { return fakeCircuit(in, sz); }
        };
        Recipe own = compileFluidRecipe(pair, Items.SUGAR, 8);
        List<FluidStack> fluids = Arrays.asList(null, new FluidStack(f1, 0), new FluidStack(f1, 100));
        ItemStack stick = new ItemStack(Items.STICK);
        assertSame(r1, pair.findRecipe(16, Arrays.asList(null, stick, circuit(20)), fluids, false));
        assertSame(r2, pair.findRecipe(32, Arrays.asList(stick, circuit(21)), fluids, false));
        assertNull(pair.findRecipe(16, Arrays.asList(stick, circuit(21)), fluids, false));
        assertNull(pair.findRecipe(32, Arrays.asList(stick, circuit(22)), fluids, false));
        assertTrue(pair.ownsRecipe(own) && pair.ownsRecipe(r1) && pair.ownsRecipe(r2));
        assertFalse(pair.ownsRecipe(r3) || pair.ownsRecipe(rUnowned));
    }

    @Test
    void tripleRoutesAllThreeArmsFiltersFluidsAndChecksOwnsRecipe() {
        PseudoTripleRecipeMap<SimpleRecipeBuilder> triple = new PseudoTripleRecipeMap<>(
                "s13b_pg_tri", new SimpleRecipeBuilder(), r -> null, 2, 1, 1, 0, m1, m2, m3) {
            @Override protected int getCircuitValue(List<ItemStack> in, int sz) { return fakeCircuit(in, sz); }
        };
        Recipe own = compileFluidRecipe(triple, Items.SUGAR, 8);
        List<FluidStack> fluids = Arrays.asList(null, new FluidStack(f1, 0), new FluidStack(f1, 100));
        ItemStack stick = new ItemStack(Items.STICK);
        assertSame(r1, triple.findRecipe(16, Arrays.asList(stick, circuit(20)), fluids, false));
        assertSame(r2, triple.findRecipe(32, Arrays.asList(stick, circuit(21)), fluids, false));
        assertSame(r3, triple.findRecipe(64, Arrays.asList(stick, circuit(22)), fluids, false));
        assertNull(triple.findRecipe(64, Arrays.asList(stick, circuit(23)), fluids, false));
        assertTrue(triple.ownsRecipe(own) && triple.ownsRecipe(r1) && triple.ownsRecipe(r2) && triple.ownsRecipe(r3));
        assertFalse(triple.ownsRecipe(r4) || triple.ownsRecipe(rUnowned));
    }

    @Test
    void quadrupleRoutesAllFourArmsFiltersFluidsAndChecksOwnsRecipe() {
        PseudoQuadrupleRecipeMap<SimpleRecipeBuilder> quad = new PseudoQuadrupleRecipeMap<>(
                "s13b_pg_quad", new SimpleRecipeBuilder(), r -> null, 2, 1, 1, 0, m1, m2, m3, m4) {
            @Override protected int getCircuitValue(List<ItemStack> in, int sz) { return fakeCircuit(in, sz); }
        };
        Recipe own = compileFluidRecipe(quad, Items.SUGAR, 8);
        List<FluidStack> fluids = Arrays.asList(null, new FluidStack(f1, 0), new FluidStack(f1, 100));
        ItemStack stick = new ItemStack(Items.STICK);
        assertSame(r1, quad.findRecipe(16, Arrays.asList(stick, circuit(20)), fluids, false));
        assertSame(r2, quad.findRecipe(32, Arrays.asList(stick, circuit(21)), fluids, false));
        assertSame(r3, quad.findRecipe(64, Arrays.asList(stick, circuit(22)), fluids, false));
        assertSame(r4, quad.findRecipe(128, Arrays.asList(stick, circuit(23)), fluids, false));
        assertNull(quad.findRecipe(128, Arrays.asList(stick, circuit(24)), fluids, false));
        assertTrue(quad.ownsRecipe(own) && quad.ownsRecipe(r1) && quad.ownsRecipe(r2)
                && quad.ownsRecipe(r3) && quad.ownsRecipe(r4));
        assertFalse(quad.ownsRecipe(rUnowned));
    }
}
