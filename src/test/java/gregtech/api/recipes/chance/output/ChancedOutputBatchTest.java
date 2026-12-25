package gregtech.api.recipes.chance.output;

import gregtech.api.recipes.chance.boost.ChanceBoostFunction;
import gregtech.api.recipes.chance.output.impl.ChancedFluidOutput;
import gregtech.api.recipes.chance.output.impl.ChancedItemOutput;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ChancedOutputBatchTest {

    @Test
    void saturatedMultiplyClampsToIntRange() {
        assertEquals(12, ChancedOutputBatch.saturatedMultiply(4, 3));
        assertEquals(Integer.MAX_VALUE, ChancedOutputBatch.saturatedMultiply(Integer.MAX_VALUE, 2));
        assertEquals(0, ChancedOutputBatch.saturatedMultiply(0, 5));
        assertEquals(0, ChancedOutputBatch.saturatedMultiply(5, 0));
    }

    @Test
    void limitItemsTrimsLogicalTrialsInsteadOfDroppingEntries() {
        List<ChancedItemOutput> entries = Arrays.asList(
                new ChancedItemOutput(new ItemStack(Items.STICK, 1), 5000, 0, 4),
                new ChancedItemOutput(new ItemStack(Items.APPLE, 1), 5000, 0, 3));

        List<ChancedItemOutput> limited = ChancedOutputBatch.limitItems(entries, 5);

        assertEquals(2, limited.size());
        assertEquals(4, limited.get(0).getTrials());
        assertEquals(1, limited.get(1).getTrials());
        assertEquals(5, ChancedOutputBatch.logicalItemTrials(limited));
        assertEquals(0, ChancedOutputBatch.limitItems(entries, 0).size());
    }

    @Test
    void rollItemsSamplesCountedTrialsWithoutExpanding() {
        ChancedItemOutput entry = new ChancedItemOutput(new ItemStack(Items.STICK, 1), 9999, 0, 5);
        ChancedOutputList<ItemStack, ChancedItemOutput> list = new ChancedOutputList<>(
                ChancedOutputLogic.OR, Collections.singletonList(entry));

        List<ChancedItemOutput> outputs = ChancedOutputBatch.rollItems(list, ChanceBoostFunction.NONE, 1, 1, 2);

        assertNotNull(outputs);
        assertEquals(1, outputs.size());
        assertEquals(10, outputs.get(0).getIngredient().getCount());
    }

    @Test
    void rollHandlesZeroChanceCountedFluidsAndXor() {
        ChancedItemOutput zero = new ChancedItemOutput(new ItemStack(Items.STICK), 0, 0, 100);
        ChancedOutputList<ItemStack, ChancedItemOutput> zeroList = new ChancedOutputList<>(
                ChancedOutputLogic.OR, Collections.singletonList(zero));
        assertNull(ChancedOutputBatch.rollItems(zeroList, ChanceBoostFunction.NONE, 1, 1, 1));

        ChancedFluidOutput fluid = new ChancedFluidOutput(new FluidStack(FluidRegistry.WATER, 100), 9999, 0, 3);
        ChancedOutputList<FluidStack, ChancedFluidOutput> fluidList = new ChancedOutputList<>(
                ChancedOutputLogic.OR, Collections.singletonList(fluid));
        List<ChancedFluidOutput> fluids = ChancedOutputBatch.rollFluids(fluidList, ChanceBoostFunction.NONE, 1, 1, 2);
        assertNotNull(fluids);
        assertEquals(600, fluids.get(0).getIngredient().amount);

        ChancedItemOutput sure = new ChancedItemOutput(new ItemStack(Items.STICK, 2), 9999, 0, 4);
        ChancedOutputList<ItemStack, ChancedItemOutput> xorList = new ChancedOutputList<>(
                ChancedOutputLogic.XOR, Arrays.asList(zero, sure));
        List<ChancedItemOutput> xor = ChancedOutputBatch.rollItems(xorList, ChanceBoostFunction.NONE, 1, 1, 1);
        assertNotNull(xor);
        assertEquals(1, xor.size());
        assertEquals(2, xor.get(0).getIngredient().getCount());
    }

    @Test
    void rollAndRequiresEveryTrialAndScalesOutputs() {
        ChancedItemOutput first = new ChancedItemOutput(new ItemStack(Items.STICK, 1), 9999, 0, 3);
        ChancedItemOutput second = new ChancedItemOutput(new ItemStack(Items.APPLE, 1), 9999, 0, 2);
        ChancedOutputList<ItemStack, ChancedItemOutput> list = new ChancedOutputList<>(
                ChancedOutputLogic.AND, Arrays.asList(first, second));

        List<ChancedItemOutput> outputs = ChancedOutputBatch.rollItems(list, ChanceBoostFunction.NONE, 1, 1, 1);

        assertNotNull(outputs);
        assertEquals(3, outputs.get(0).getIngredient().getCount());
        assertEquals(2, outputs.get(1).getIngredient().getCount());

        ChancedItemOutput never = new ChancedItemOutput(new ItemStack(Items.COAL), 0, 0, 1);
        ChancedOutputList<ItemStack, ChancedItemOutput> blocked = new ChancedOutputList<>(
                ChancedOutputLogic.AND, Arrays.asList(first, never));
        assertNull(ChancedOutputBatch.rollItems(blocked, ChanceBoostFunction.NONE, 1, 1, 1));
    }

    @Test
    void binomialSamplerExtremesAreDeterministicAndBorderlineSucceeds() {
        assertEquals(0, ChancedOutputSampler.binomialSuccesses(100, 0));
        assertEquals(100, ChancedOutputSampler.binomialSuccesses(100, 9999));
        assertEquals(100, ChancedOutputSampler.binomialSuccesses(100, 10000));
    }

    @Test
    void binomialSamplerMatchesTheExpectedRateForModerateTrials() {
        int successes = ChancedOutputSampler.binomialSuccesses(1000, 5000);
        assertTrue(successes > 400 && successes < 600, "successes=" + successes);
    }
}
