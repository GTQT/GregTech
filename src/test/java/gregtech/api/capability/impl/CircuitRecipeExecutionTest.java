package gregtech.api.capability.impl;

import gregtech.api.capability.CircuitOrder;
import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.ingredients.IntCircuitIngredient;
import gregtech.common.items.MetaItems;
import gregtech.testutil.CircuitOrderMachine;
import gregtech.testutil.HeadlessRecipeTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.Isolated;

import java.util.Arrays;

import static gregtech.api.capability.CircuitCommitResult.COMMITTED;
import static gregtech.api.capability.CircuitIntent.CLEAR;
import static gregtech.api.capability.CircuitIntent.UNMANAGED;
import static gregtech.api.capability.CircuitIntent.set;
import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Isolated
@ExtendWith(HeadlessRecipeTestExtension.class)
class CircuitRecipeExecutionTest {

    private static MetaItem<?>.MetaValueItem previous;
    private static RecipeMap<SimpleRecipeBuilder> map;

    @BeforeAll
    static void registerRecipes() {
        previous = MetaItems.INTEGRATED_CIRCUIT;
        MetaItems.INTEGRATED_CIRCUIT = new StandardMetaItem().addItem(1, "test_order_circuit");
        map = CircuitOrderMachine.testMap("test_circuit_execution");
        for (int number : new int[] { 4, 9 }) {
            map.recipeBuilder().input(Items.REDSTONE).notConsumable(new IntCircuitIngredient(number))
                    .output(Items.PAPER, number).duration(20).EUt(16).buildAndRegister();
        }
        map.recipeBuilder().input(Blocks.PLANKS, 6).input(Items.BOOK, 3)
                .output(Blocks.BOOKSHELF).duration(20).EUt(16).buildAndRegister();
        map.recipeBuilder().input(Blocks.PLANKS, 8).notConsumable(new IntCircuitIngredient(8))
                .output(Blocks.CHEST).duration(20).EUt(16).buildAndRegister();
        assertEquals(4, map.getRecipeList().size());
    }

    @AfterAll
    static void restore() {
        try {
            if (map != null) map.getRecipeList().forEach(map::removeRecipe);
        } finally {
            MetaItems.INTEGRATED_CIRCUIT = previous;
        }
    }

    private static CircuitOrder dust(int config) {
        return new CircuitOrder(set(config), singletonList(new ItemStack(Items.REDSTONE)), emptyList());
    }

    @Test
    void configuredZeroAndClearSelectDifferentRecipes() {
        Recipe plain = RecipeUnitTestFixtures.recipe(20, 16);
        Recipe zero = RecipeUnitTestFixtures.recipeWithStacks(
                singletonList(new IntCircuitIngredient(0).setNonConsumable()), emptyList(), emptyList(), emptyList());
        assertTrue(CLEAR.matches(plain));
        assertFalse(CLEAR.matches(zero));
        assertFalse(set(0).matches(plain));
        assertTrue(set(0).matches(zero));
        assertFalse(set(32).matches(zero));
        assertTrue(UNMANAGED.matches(plain));
        assertTrue(UNMANAGED.matches(zero));
    }

    @Test
    void simulationLeavesItemsCircuitAndPendingStateUntouched() {
        CircuitOrderMachine machine = new CircuitOrderMachine(map);
        machine.ghost.setCircuitValue(4);
        assertTrue(machine.simulate(dust(9)).isAccepted());
        assertTrue(machine.simulate(dust(9)).isAccepted());
        assertTrue(machine.items.getStackInSlot(0).isEmpty());
        assertEquals(4, machine.ghost.getCircuitValue());
        assertSame(UNMANAGED, machine.inspect().getPendingIntent());
        assertTrue(machine.getNotifiedItemInputList().isEmpty());
        assertEquals(COMMITTED, machine.tryCommit(dust(9)));
        assertEquals(1, machine.items.getStackInSlot(0).getCount());
    }

    @Test
    void differentOrderWaitsForConsumptionThenReplacesCachedFourWithNine() {
        CircuitOrderMachine machine = new CircuitOrderMachine(map);
        AbstractRecipeLogic logic = machine.getRecipeLogic();
        assertEquals(COMMITTED, machine.tryCommit(dust(4)));
        assertFalse(machine.simulate(dust(9)).isAccepted());
        assertNotEquals(COMMITTED, machine.tryCommit(dust(9)));
        assertEquals(4, machine.ghost.getCircuitValue());
        assertEquals(1, machine.items.getStackInSlot(0).getCount());
        logic.trySearchNewRecipe();
        assertEquals(4, logic.getItemOutputs().get(0).getCount());
        assertSame(UNMANAGED, machine.inspect().getPendingIntent());
        assertEquals(COMMITTED, machine.tryCommit(dust(9)));
        assertEquals(4, logic.getItemOutputs().get(0).getCount());
        logic.completeRecipe();
        assertFalse(logic.checkPreviousRecipe());
        logic.trySearchNewRecipe();
        assertEquals(9, logic.getItemOutputs().get(0).getCount());
        assertTrue(machine.items.getStackInSlot(0).isEmpty());
    }

    @Test
    void circuitEightSelectsChestEvenWhenPreviousBookshelfStillMatchesTheMaterials() {
        CircuitOrderMachine machine = new CircuitOrderMachine(map);
        AbstractRecipeLogic logic = machine.getRecipeLogic();
        machine.ghost.setCircuitValue(8);
        assertEquals(COMMITTED, machine.tryCommit(new CircuitOrder(CLEAR,
                Arrays.asList(new ItemStack(Blocks.PLANKS, 6), new ItemStack(Items.BOOK, 3)), emptyList())));
        assertFalse(machine.ghost.hasCircuitValue());
        logic.trySearchNewRecipe();
        Recipe bookshelf = logic.getPreviousRecipe();
        assertTrue(logic.getItemOutputs().get(0).isItemEqual(new ItemStack(Blocks.BOOKSHELF)));
        logic.completeRecipe();
        assertEquals(COMMITTED, machine.tryCommit(new CircuitOrder(set(8),
                Arrays.asList(new ItemStack(Blocks.PLANKS, 8), new ItemStack(Items.BOOK, 3)), emptyList())));
        assertTrue(bookshelf.matches(false, machine.getImportItems(), machine.getImportFluids()));
        assertFalse(logic.prepareRecipe(bookshelf));
        assertEquals(8, machine.items.getStackInSlot(0).getCount());
        assertFalse(logic.checkPreviousRecipe());
        logic.trySearchNewRecipe();
        assertTrue(logic.getItemOutputs().get(0).isItemEqual(new ItemStack(Blocks.CHEST)));
        assertEquals(3, machine.items.getStackInSlot(1).getCount());
    }

    @Test
    void lockedRecipeRequiresBothConfigurationAndRealIngredients() {
        CircuitOrderMachine machine = new CircuitOrderMachine(map);
        AbstractRecipeLogic logic = machine.getRecipeLogic();
        assertEquals(COMMITTED, machine.tryCommit(dust(4)));
        logic.trySearchNewRecipe();
        logic.completeRecipe();
        logic.setRecipeLockEnable(true);
        assertFalse(machine.simulate(dust(9)).isAccepted());
        assertNotEquals(COMMITTED, machine.tryCommit(dust(9)));
        assertFalse(machine.simulate(new CircuitOrder(set(4),
                singletonList(new ItemStack(Items.PAPER)), emptyList())).isAccepted());
        assertTrue(machine.items.getStackInSlot(0).isEmpty());
        assertEquals(COMMITTED, machine.tryCommit(dust(4)));
    }

    @Test
    void pendingOrderSurvivesReloadAndBlocksManualChangesUntilConsumption() {
        CircuitOrderMachine source = new CircuitOrderMachine(map);
        assertEquals(COMMITTED, source.tryCommit(dust(4)));
        NBTTagCompound state = new NBTTagCompound();
        source.ghost.write(state);
        CircuitOrderMachine loaded = new CircuitOrderMachine(map);
        loaded.items.deserializeNBT(source.items.serializeNBT());
        loaded.ghost.read(state);
        assertSame(set(4), loaded.inspect().getPendingIntent());
        loaded.ghost.setCircuitValue(9);
        loaded.ghost.setCustomStack(new ItemStack(Items.APPLE));
        loaded.ghost.setStackInSlot(0, ItemStack.EMPTY);
        assertEquals(4, loaded.ghost.getCircuitValue());
        assertNotEquals(COMMITTED, loaded.tryCommit(dust(9)));
        loaded.getRecipeLogic().trySearchNewRecipe();
        assertEquals(4, loaded.getRecipeLogic().getItemOutputs().get(0).getCount());
        loaded.ghost.setCircuitValue(9);
        assertEquals(9, loaded.ghost.getCircuitValue());
    }

    @Test
    void finalGuardRejectsAGhostWhoseStackNoLongerMatchesItsStoredValue() {
        CircuitOrderMachine machine = new CircuitOrderMachine(map);
        assertEquals(COMMITTED, machine.tryCommit(dust(9)));
        AbstractRecipeLogic logic = machine.getRecipeLogic();
        Recipe selected = logic.findRecipe(32L, machine.getImportItems(), machine.getImportFluids());
        assertTrue(set(9).matches(selected));
        IntCircuitIngredient.setCircuitConfiguration(machine.ghost.getStackInSlot(0), 4);
        assertEquals(9, machine.ghost.getCircuitValue());
        assertFalse(logic.prepareRecipe(selected));
        assertEquals(1, machine.items.getStackInSlot(0).getCount());
        assertSame(set(9), machine.inspect().getPendingIntent());
    }
}
