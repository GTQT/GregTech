package gregtech.api.recipes;

import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.chance.output.ChancedOutputLogic;
import gregtech.api.recipes.chance.output.impl.ChancedFluidOutput;
import gregtech.api.recipes.chance.output.impl.ChancedItemOutput;
import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.api.recipes.ingredients.GTRecipeItemInput;
import gregtech.api.recipes.ingredients.nbtmatch.NBTCondition;
import gregtech.api.recipes.ingredients.nbtmatch.NBTMatcher;
import gregtech.api.util.EnumValidationResult;
import gregtech.common.items.MetaItems;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeBuilderInputsOutputsTest {

    private static IModuleManager prevModules;
    private static MetaItem<?>.MetaValueItem prevCircuit;
    private static Fluid water;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        prevCircuit = MetaItems.INTEGRATED_CIRCUIT;
        MetaItems.INTEGRATED_CIRCUIT = new StandardMetaItem().addItem(1, "s3_rb_io_circuit");
        water = RecipeUnitTestFixtures.testFluid("s3_rb_io_water");
    }

    @AfterAll
    static void restore() {
        MetaItems.INTEGRATED_CIRCUIT = prevCircuit;
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void itemInputOverloadsAndValidationWorkCorrectly() {
        StandardMetaItem meta = new StandardMetaItem();
        MetaItem<?>.MetaValueItem metaVal = meta.addItem(1, "s3_rb_meta");
        SimpleRecipeBuilder b = new SimpleRecipeBuilder()
                .input("ingotIron").input("ingotGold", 2)
                .input(Items.STICK).input(Items.STICK, 3).input(Items.DYE, 2, 4).input(Items.COAL, 1, true)
                .input(Blocks.STONE).input(Blocks.DIRT, 2).input(Blocks.SAND, 3, 1).input(Blocks.GLASS, 1, true)
                .input(metaVal).input(metaVal, 4);
        assertEquals(12, b.getInputs().size());

        b.clearInputs();
        assertTrue(b.getInputs().isEmpty());
        b.input(new GTRecipeItemInput(new ItemStack(Items.STICK), -1));
        assertTrue(b.getInputs().isEmpty());
        assertEquals(EnumValidationResult.VALID, b.duration(10).EUt(4).build().getType());
    }

    @Test
    void itemCollectionsAndInvalidStacksMarkRecipeInvalid() {
        GTRecipeInput neg = new GTRecipeItemInput(new ItemStack(Items.STICK), -2);
        GTRecipeInput pos = new GTRecipeItemInput(new ItemStack(Items.COAL), 2);
        SimpleRecipeBuilder b = new SimpleRecipeBuilder()
                .inputs(new ItemStack(Items.APPLE)).inputs(new ItemStack(Items.STICK), ItemStack.EMPTY)
                .inputStacks(Arrays.asList(new ItemStack(Items.PAPER), null))
                .inputs(pos).inputs(pos, neg).inputIngredients(Collections.singletonList(pos));

        assertEquals(6, b.getInputs().size());
        assertEquals(EnumValidationResult.INVALID, b.duration(10).EUt(4).build().getType());
    }

    @Test
    void inputNbtNotConsumableAndCircuitMetaCoverValidAndInvalidPaths() {
        SimpleRecipeBuilder b = new SimpleRecipeBuilder()
                .inputNBT(Items.STICK, NBTMatcher.ANY, NBTCondition.ANY)
                .inputNBT("ingotIron", 2, NBTMatcher.ANY, NBTCondition.ANY)
                .inputNBT(Blocks.STONE, NBTMatcher.ANY, NBTCondition.ANY)
                .inputNBT(new GTRecipeItemInput(new ItemStack(Items.COAL), -1), NBTMatcher.ANY, NBTCondition.ANY)
                .inputNBT(Items.APPLE, null, NBTCondition.ANY)
                .inputNBT(Items.BREAD, NBTMatcher.ANY, null)
                .notConsumable("plateIron", 2).notConsumable(new ItemStack(Items.PAPER))
                .notConsumable(water).notConsumable(water, 5).notConsumable(new FluidStack(water, 10))
                .circuitMeta(5);
        assertEquals(6, b.getInputs().size());
        assertEquals(3, b.getFluidInputs().size());
        assertTrue(b.getInputs().get(3).isNonConsumable());
        assertEquals(EnumValidationResult.VALID, b.duration(10).EUt(4).build().getType());

        SimpleRecipeBuilder bad = new SimpleRecipeBuilder().circuitMeta(-1).duration(10).EUt(4);
        assertEquals(EnumValidationResult.INVALID, bad.build().getType());
    }

    @Test
    void outputsAndMufflerDustFilterNullAndEmptyStacks() {
        SimpleRecipeBuilder b = new SimpleRecipeBuilder()
                .output(Items.STICK).output(Items.STICK, 2).output(Items.DYE, 1, 3)
                .output(Blocks.STONE).output(Blocks.DIRT, 2).output(Blocks.SAND, 1, 1)
                .outputs(new ItemStack(Items.COAL), ItemStack.EMPTY, null)
                .mufflerDust(new ItemStack(Items.GUNPOWDER), ItemStack.EMPTY, null);

        assertEquals(7, b.getOutputs().size());
        assertEquals(1, b.getMuffererDustList().size());
        b.clearOutputs();
        assertTrue(b.getOutputs().isEmpty());
    }

    @Test
    void fluidInputsAndOutputsCoverNbtGuardsAndClearing() {
        SimpleRecipeBuilder b = new SimpleRecipeBuilder()
                .fluidInput(water).fluidInput(water, 50)
                .fluidInputs(new FluidStack(water, 100), new FluidStack(water, 0), null)
                .fluidInputs((FluidStack) null).fluidInputs(new FluidStack(water, -5))
                .fluidInputNBT(water, 10, NBTMatcher.ANY, NBTCondition.ANY)
                .notConsumableFluidNBT(water, NBTMatcher.ANY, NBTCondition.ANY)
                .notConsumableFluidNBT(new FluidStack(water, 20), NBTMatcher.ANY, NBTCondition.ANY)
                .fluidOutputs(water).fluidOutputs(water, 25)
                .fluidOutputs(new FluidStack(water, 50), new FluidStack(water, 0), null);

        assertEquals(6, b.getFluidInputs().size());
        assertEquals(3, b.getFluidOutputs().size());
        b.clearFluidInputs().clearFluidOutputs();
        assertTrue(b.getFluidInputs().isEmpty());
        assertTrue(b.getFluidOutputs().isEmpty());

        SimpleRecipeBuilder bad = new SimpleRecipeBuilder().duration(10).EUt(4)
                .fluidInputNBT(water, 0, NBTMatcher.ANY, NBTCondition.ANY);
        assertEquals(EnumValidationResult.INVALID, bad.build().getType());
    }

    @Test
    void chancedItemAndFluidOutputsCheckChanceBoundsAndLogicSetters() {
        SimpleRecipeBuilder b = new SimpleRecipeBuilder().duration(10).EUt(4)
                .chancedOutput(new ItemStack(Items.STICK), 5000, 100)
                .chancedOutput(ItemStack.EMPTY, 5000, 0)
                .chancedOutputs(Collections.singletonList(new ChancedItemOutput(new ItemStack(Items.COAL), 2500, 0)))
                .chancedOutputLogic(ChancedOutputLogic.AND)
                .chancedFluidOutput(new FluidStack(water, 100), 5000, 50)
                .chancedFluidOutput(new FluidStack(water, 0), 5000, 0)
                .chancedFluidOutputs(Collections.singletonList(new ChancedFluidOutput(new FluidStack(water, 50), 1000, 0)))
                .chancedFluidOutputLogic(ChancedOutputLogic.XOR);

        assertEquals(2, b.getChancedOutputs().size());
        assertEquals(2, b.getChancedFluidOutputs().size());
        assertEquals(2, b.getAllItemOutputs().size());
        Recipe r = b.build().getResult();
        assertEquals(ChancedOutputLogic.AND, r.getChancedOutputs().getChancedOutputLogic());
        assertEquals(ChancedOutputLogic.XOR, r.getChancedFluidOutputs().getChancedOutputLogic());
        assertFalse(b.clearChancedOutput().getChancedOutputs().size() > 0);
        assertTrue(b.clearChancedFluidOutputs().getChancedFluidOutputs().isEmpty());
        assertEquals(EnumValidationResult.INVALID,
                new SimpleRecipeBuilder().duration(10).EUt(4).chancedOutput(new ItemStack(Items.STICK), 0, 0).build().getType());
        assertEquals(EnumValidationResult.INVALID,
                new SimpleRecipeBuilder().duration(10).EUt(4).chancedFluidOutput(new FluidStack(water, 10), 10001, 0).build().getType());
    }

    @Test
    void additionalInputOutputAndMetaOverloadsPopulateBuilderLists() {
        StandardMetaItem meta = new StandardMetaItem();
        MetaItem<?>.MetaValueItem mv = meta.addItem(2, "s3_rb_mv2");
        SimpleRecipeBuilder b = new SimpleRecipeBuilder().duration(10).EUt(4)
                .inputNBT("ingotIron", NBTMatcher.ANY, NBTCondition.ANY)
                .inputNBT(Items.STICK, 2, NBTMatcher.ANY, NBTCondition.ANY)
                .inputNBT(Items.DYE, 1, 2, NBTMatcher.ANY, NBTCondition.ANY)
                .inputNBT(Items.COAL, 1, true, NBTMatcher.ANY, NBTCondition.ANY)
                .inputNBT(Blocks.STONE, 2, NBTMatcher.ANY, NBTCondition.ANY)
                .inputNBT(Blocks.SAND, 1, true, NBTMatcher.ANY, NBTCondition.ANY)
                .inputNBT(mv, NBTMatcher.ANY, NBTCondition.ANY)
                .inputNBT(mv, 2, NBTMatcher.ANY, NBTCondition.ANY)
                .inputNBT(new ItemStack(Items.PAPER), NBTMatcher.ANY, NBTCondition.ANY)
                .notConsumable("ingotGold").notConsumable(mv)
                .output(mv).output(mv, 3).mufflerDust(new ItemStack(Items.COAL))
                .fluidInputNBT(new FluidStack(water, 15), NBTMatcher.ANY, NBTCondition.ANY)
                .notConsumableFluidNBT(water, 5, NBTMatcher.ANY, NBTCondition.ANY)
                .chancedOutput(mv, 5000, 0).chancedOutput(mv, 2, 5000, 0)
                .chancedOutput((ItemStack) null, 5000, 0).chancedFluidOutput(null, 5000, 0);
        assertEquals(11, b.getInputs().size());
        assertEquals(2, b.getOutputs().size());
        assertEquals(2, b.getFluidInputs().size());
        assertEquals(2, b.getChancedOutputs().size());
        assertEquals(1, b.getMuffererDustList().size());
    }
}
