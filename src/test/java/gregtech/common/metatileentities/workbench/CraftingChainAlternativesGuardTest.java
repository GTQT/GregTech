package gregtech.common.metatileentities.workbench;

import gregtech.common.metatileentities.workbench.CraftingChainSolver.ChainResult;
import gregtech.common.metatileentities.workbench.CraftingChainSolver.ChainStep;

import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.util.NonNullList;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;

import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.logicWithCached;
import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.matrixOf;
import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.shapeless;
import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.stepOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CraftingChainAlternativesGuardTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void repeatedIngredientDemandCountsAcrossSplitSlotsAndClearsAtThreshold() {
        ItemStack tiny = new ItemStack(Items.COAL, 1, 1);
        ItemStack dust = new ItemStack(Items.COAL, 1, 0);
        ItemStack out = new ItemStack(Items.DIAMOND);
        Ingredient tinyIng = Ingredient.fromStacks(tiny);
        IRecipe combine = shaped2x2(dust, tinyIng, tinyIng, tinyIng, tinyIng);
        IRecipe target = shapeless(out, Ingredient.fromStacks(dust));
        ChainStep leaf = stepOf(combine, dust, tiny, tiny, tiny, tiny);
        ChainResult plan = new ChainResult(Arrays.asList(leaf, stepOf(target, out, dust)),
                Collections.singletonMap(tiny, 3), false);

        ItemStackHandler inv = new ItemStackHandler(8);
        CraftingRecipeLogic logic = logicWithCached(inv, matrixOf(dust), target);
        for (int i = 0; i < 3; i++) {
            inv.setStackInSlot(i, tiny.copy());
            logic.refreshStackMap();
            assertTrue(logic.missingTargetIngredient(plan));
        }
        inv.setStackInSlot(3, tiny.copy());
        logic.refreshStackMap();
        assertFalse(logic.missingTargetIngredient(plan));
    }

    @Test
    void upstreamReachableProducerKeepsRepeatedIngredientStepReachable() {
        ItemStack log = new ItemStack(Blocks.LOG);
        ItemStack plank = new ItemStack(Blocks.PLANKS);
        ItemStack stick = new ItemStack(Items.STICK);
        Ingredient plankIng = Ingredient.fromStacks(plank);
        IRecipe makePlank = shapeless(new ItemStack(Blocks.PLANKS, 2), Ingredient.fromStacks(log));
        IRecipe makeStick = shapeless(new ItemStack(Items.STICK, 4), plankIng, plankIng);
        ChainResult plan = new ChainResult(
                Arrays.asList(stepOf(makePlank, plank, log), stepOf(makeStick, stick, plank, plank)),
                Collections.singletonMap(plank, 2), false);

        ItemStackHandler inv = matrixOf(log);
        CraftingRecipeLogic logic = logicWithCached(inv, matrixOf(plank, plank), makeStick);
        logic.refreshStackMap();
        assertFalse(logic.missingTargetIngredient(plan));
    }

    @Test
    void customIngredientSubclassDisablesBothLayer1SkipAndLayer2PreFilter() {
        ItemStack coal = new ItemStack(Items.COAL);
        ItemStack stick = new ItemStack(Items.STICK);
        ItemStack iron = new ItemStack(Items.IRON_INGOT);
        ItemStack gold = new ItemStack(Items.GOLD_INGOT);
        ItemStack out = new ItemStack(Items.DIAMOND);
        Ingredient custom = new Ingredient(new ItemStack[] { iron }) {
            @Override
            public boolean isSimple() {
                return false;
            }
            @Override
            public boolean apply(ItemStack stack) {
                return stack != null && (stack.getItem() == Items.IRON_INGOT ||
                        (stack.getItem() == Items.GOLD_INGOT && stack.hasTagCompound()));
            }
        };
        IRecipe makeStick = shapeless(stick, Ingredient.fromStacks(coal));
        IRecipe target = shapeless(out, Ingredient.fromStacks(stick), custom);
        ItemStack taggedGold = gold.copy();
        taggedGold.getOrCreateSubCompound("custom").setBoolean("ok", true);
        ItemStackHandler inv = matrixOf(coal, gold, taggedGold);
        CraftingRecipeLogic logic = logicWithCached(inv, matrixOf(stick, iron), target);
        logic.refreshStackMap();

        ChainResult plan = new ChainResult(
                Arrays.asList(stepOf(makeStick, stick, coal), stepOf(target, out, stick, iron)),
                Collections.singletonMap(iron, 1), false);
        assertFalse(logic.missingTargetIngredient(plan));
        assertTrue(logic.trySubstituteChain(plan, null).canExecute);
    }

    @Test
    void shapedSubstitutePreFilterSkipsCobblestoneFillerWithZeroSimExtracts() {
        AtomicInteger fillerSimExtracts = new AtomicInteger();
        ItemStackHandler inv = new ItemStackHandler(200) {
            @Override
            public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
                if (simulate && slot >= 2) fillerSimExtracts.incrementAndGet();
                return super.extractItem(slot, amount, simulate);
            }
        };
        ItemStack oak = new ItemStack(Blocks.PLANKS, 1, 0);
        ItemStack birch = new ItemStack(Blocks.PLANKS, 1, 2);
        ItemStack coal = new ItemStack(Items.COAL);
        inv.setStackInSlot(0, birch.copy());
        inv.setStackInSlot(1, coal.copy());
        for (int i = 2; i < 200; i++) inv.setStackInSlot(i, new ItemStack(Blocks.COBBLESTONE, 64));

        Ingredient wood = Ingredient.fromStacks(oak, birch);
        IRecipe makeBirch = shapeless(birch.copy(), Ingredient.fromStacks(coal));
        IRecipe shaped = shaped2x2(new ItemStack(Items.STICK, 4), wood, Ingredient.EMPTY, wood, Ingredient.EMPTY);
        CraftingRecipeLogic logic = logicWithCached(inv, matrixOf(oak, ItemStack.EMPTY, ItemStack.EMPTY, oak), shaped);
        logic.refreshStackMap();
        fillerSimExtracts.set(0);
        logic.detectAndSendChanges(false);
        assertEquals(0, fillerSimExtracts.get());

        ChainResult plan = new ChainResult(
                Arrays.asList(stepOf(makeBirch, birch, coal),
                        stepOf(shaped, new ItemStack(Items.STICK, 4), oak, ItemStack.EMPTY, ItemStack.EMPTY, oak)),
                Collections.singletonMap(oak, 2), false);
        assertTrue(logic.trySubstituteChain(plan, null).canExecute);
        assertEquals(0, fillerSimExtracts.get());
    }

    @Test
    void pickFromStorageDoesNotReExtractFailedExactTagSlotsInFallbackPass() {
        AtomicInteger slot0Extracts = new AtomicInteger();
        ItemStackHandler inv = new ItemStackHandler(2) {
            @Override
            public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
                if (simulate && slot == 0) slot0Extracts.incrementAndGet();
                return super.extractItem(slot, amount, simulate);
            }
        };
        ItemStack plain = new ItemStack(Items.IRON_INGOT);
        ItemStack tagged = new ItemStack(Items.IRON_INGOT);
        tagged.getOrCreateSubCompound("k").setInteger("v", 1);
        inv.setStackInSlot(0, plain.copy());
        inv.setStackInSlot(1, tagged.copy());
        Ingredient needTagged = new Ingredient(new ItemStack[] { plain }) {
            @Override
            public boolean apply(ItemStack stack) {
                return stack != null && stack.hasTagCompound();
            }
        };
        IRecipe target = shapeless(new ItemStack(Items.DIAMOND), needTagged);
        CraftingRecipeLogic logic = logicWithCached(inv, matrixOf(plain), target);
        logic.refreshStackMap();
        slot0Extracts.set(0);
        assertEquals(Items.DIAMOND, logic.consumeRecipeItemsWithResult(null).getItem());
        assertEquals(1, slot0Extracts.get());
    }

    private static ShapedRecipes shaped2x2(ItemStack out, Ingredient... ings) {
        return new ShapedRecipes("", 2, 2, NonNullList.from(Ingredient.EMPTY, ings), out);
    }
}
