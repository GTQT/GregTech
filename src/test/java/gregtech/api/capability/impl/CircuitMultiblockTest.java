package gregtech.api.capability.impl;

import gregtech.api.capability.CircuitOrder;
import gregtech.api.capability.CircuitQuote;
import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.metatileentity.multiblock.RecipeMapMultiblockController;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.ingredients.IntCircuitIngredient;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.common.items.MetaItems;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityItemBus;
import gregtech.testutil.CircuitOrderMachine;
import gregtech.testutil.HeadlessRecipeTestExtension;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.Isolated;

import java.util.Arrays;
import java.util.List;

import static gregtech.api.capability.CircuitCommitResult.COMMITTED;
import static gregtech.api.capability.CircuitCommitResult.REJECTED;
import static gregtech.api.capability.CircuitIntent.CLEAR;
import static gregtech.api.capability.CircuitIntent.UNMANAGED;
import static gregtech.api.capability.CircuitIntent.set;
import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Isolated
@ExtendWith(HeadlessRecipeTestExtension.class)
class CircuitMultiblockTest {

    private static RecipeMap<SimpleRecipeBuilder> map;
    private static MetaItem<?>.MetaValueItem previous;

    @BeforeAll
    static void registerRecipes() {
        previous = MetaItems.INTEGRATED_CIRCUIT;
        MetaItems.INTEGRATED_CIRCUIT = new StandardMetaItem().addItem(1, "test_multiblock_circuit");
        map = CircuitOrderMachine.testMap("test_circuit_multiblock");
        for (int config : new int[] { 4, 9 }) {
            map.recipeBuilder().input(Items.REDSTONE).notConsumable(new IntCircuitIngredient(config))
                    .output(Items.PAPER, config).duration(20).EUt(16).buildAndRegister();
        }
        map.recipeBuilder().input(Items.REDSTONE).input(Items.BOOK)
                .output(Items.STICK).duration(20).EUt(16).buildAndRegister();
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
    void sharedBusRejectsDeliveryUntilOnlyOneFormedControllerRemains() {
        Controller first = new Controller(null);
        MetaTileEntityItemBus bus = first.left;
        assertTrue(bus.simulate(dust(4)).isAccepted());
        Controller second = new Controller(bus);
        assertTrue(bus.hasMultipleFormedControllers());
        assertEquals(CircuitQuote.UNAVAILABLE, bus.simulate(dust(4)));
        assertEquals(REJECTED, bus.tryCommit(dust(4)));
        assertFalse(bus.inspect().isOccupied());
        assertEquals(GhostCircuitItemStackHandler.NO_CONFIG, bus.getGhostCircuitConfig());
        bus.removeFromMultiBlock(second);
        assertFalse(bus.hasMultipleFormedControllers());
        assertEquals(COMMITTED, bus.tryCommit(dust(4)));
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
        world.placeMte(BlockPos.ORIGIN, first);
        world.placeMte(BlockPos.ORIGIN.east(), bus);
        assertSame(first, bus.peekActiveController());
        assertSame(first, bus.getController());
    }

    @Test
    void combinedAndDistinctSearchRejectCachedPlainRecipeWhenItStillMatches() {
        for (boolean distinct : new boolean[] { false, true }) {
            Controller controller = new Controller(null);
            controller.setDistinct(distinct);
            MultiblockRecipeLogic logic = controller.getRecipeMapWorkable();
            List<ItemStack> inputs = Arrays.asList(new ItemStack(Items.REDSTONE), new ItemStack(Items.BOOK));
            assertEquals(COMMITTED, controller.left.tryCommit(new CircuitOrder(CLEAR, inputs, emptyList())));
            logic.trySearchNewRecipe();
            Recipe plain = logic.getPreviousRecipe();
            assertSame(Items.STICK, logic.getItemOutputs().get(0).getItem());
            logic.completeRecipe();
            assertEquals(COMMITTED, controller.left.tryCommit(new CircuitOrder(set(9), inputs, emptyList())));
            assertTrue(plain.matches(false, controller.left.getImportItems(), controller.getInputFluidInventory()));
            logic.trySearchNewRecipe();
            assertSame(Items.PAPER, logic.getItemOutputs().get(0).getItem());
            assertEquals(9, logic.getItemOutputs().get(0).getCount());
            assertSame(Items.BOOK, controller.left.getImportItems().getStackInSlot(1).getItem());
        }
    }

    @Test
    void schedulerBlocksMergedOrdersThenRunsBothDistinctBuses() {
        Controller controller = new Controller(null);
        MultiblockRecipeLogic logic = controller.getRecipeMapWorkable();
        logic.setThreadLimit(2);
        controller.setDistinct(true);
        assertTrue(logic.shouldSearchForRecipes());
        logic.trySearchNewRecipe();
        assertEquals(COMMITTED, controller.left.tryCommit(dust(4)));
        assertEquals(COMMITTED, controller.right.tryCommit(dust(9)));
        logic.onAbilitiesInitialized();
        controller.setDistinct(false);
        assertTrue(logic.shouldSearchForRecipes());
        logic.trySearchNewRecipe();
        assertFalse(logic.getCrossRecipeScheduler().hasActiveSlots());
        assertSame(set(4), controller.left.inspect().getPendingIntent());
        assertSame(set(9), controller.right.inspect().getPendingIntent());
        controller.setDistinct(true);
        assertTrue(logic.shouldSearchForRecipes());
        logic.trySearchNewRecipe();
        assertEquals(2, logic.getCrossRecipeScheduler().getActiveSlots().size());
        assertSame(UNMANAGED, controller.left.inspect().getPendingIntent());
        assertSame(UNMANAGED, controller.right.inspect().getPendingIntent());
    }

    private static final class Controller extends RecipeMapMultiblockController {

        final MetaTileEntityItemBus left;
        final MetaTileEntityItemBus right;

        Controller(MetaTileEntityItemBus shared) {
            super(new ResourceLocation("gregtech", "test_order_controller"), CircuitMultiblockTest.map);
            left = shared == null ? bus() : shared;
            right = bus();
            left.addToMultiBlock(this);
            right.addToMultiBlock(this);
            initializeAbilities();
            outputInventory = new ItemStackHandler(2);
            EnergyContainerHandler power = EnergyContainerHandler.receiverContainer(this, 10000L, 32L, 2L);
            power.setEnergyStored(10000L);
            energyContainer = power;
        }

        private MetaTileEntityItemBus bus() {
            return new MetaTileEntityItemBus(new ResourceLocation("gregtech", "test_order_bus"), 1, false) {
                @Override
                public MultiblockControllerBase peekActiveController() {
                    return getWorld() == null ? Controller.this : super.peekActiveController();
                }
            };
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> List<T> getAbilities(MultiblockAbility<T> ability) {
            if (ability != MultiblockAbility.IMPORT_ITEMS || left == null) return emptyList();
            return Arrays.asList((T) left.getImportItems(), (T) right.getImportItems());
        }

        @Override
        public List<IMultiblockPart> getMultiblockParts() {
            return left == null ? emptyList() : Arrays.asList(left, right);
        }

        @Override public boolean canBeDistinct() { return true; }
        @Override public boolean isStructureFormed() { return true; }
        @Override public boolean hasMaintenanceMechanics() { return false; }
        @Override public boolean hasMufflerMechanics() { return false; }
        @Override protected StructureDefinition<?> createStructureDefinition() { throw new AssertionError(); }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart part) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tile) { return new Controller(null); }
    }
}
