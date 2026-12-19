package gregtech.api.metatileentity.multiblock.nuclear.ic;

import gregtech.api.GregTechAPI;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.items.behaviors.nuclear.FuelRodBehavior;
import gregtech.common.items.behaviors.nuclear.NeutronReflectorBehavior;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NuclearReactorSimulatorGridTest {

    private static IModuleManager prevModule;
    private static MarkerMaterialRegistry prevMarker;
    private static Material prevStone;
    private static ItemStack fuelStack;
    private static ItemStack reflectorStack;

    @BeforeAll
    static void init() {
        Bootstrap.register();
        prevModule = RecipeUnitTestFixtures.initHeadless();
        prevMarker = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) {
            Materials.Stone = MarkerMaterials.Empty;
        }
        StandardMetaItem item = new StandardMetaItem((short) 0);
        item.setRegistryName("gregtech", "test_ic_sim_grid_item");
        fuelStack = item.addItem(1, "ic_grid_fuel")
                .addComponents(new FuelRodBehavior(100, Materials.Uranium, 20, 40, 1.0f, new ItemStack(Items.COAL)))
                .getStackForm();
        reflectorStack = item.addItem(2, "ic_grid_refl")
                .addComponents(new NeutronReflectorBehavior(50, Materials.Iron, 1.0f))
                .getStackForm();
    }

    @AfterAll
    static void cleanup() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarker;
        RecipeUnitTestFixtures.restoreModuleManager(prevModule);
    }

    @Test
    void gridPositionAndBounds_rejectInvalidCoordinatesAndOccupiedSlots() {
        GridPosition pos = new GridPosition(3, 5);
        assertEquals(3, pos.x);
        assertEquals(5, pos.y);

        NuclearReactorSimulator sim = new NuclearReactorSimulator(2, 2);
        assertTrue(sim.isValidPosition(0, 0));
        assertFalse(sim.isValidPosition(-1, 0));
        assertFalse(sim.isValidPosition(2, 0));
        assertFalse(sim.placeComponent(2, 0, fuelStack));
        assertTrue(sim.placeComponent(0, 0, fuelStack));
        assertFalse(sim.placeComponent(0, 0, fuelStack));
        assertTrue(sim.getComponent(-1, 0).isEmpty());
        assertTrue(sim.removeComponent(-1, 0).isEmpty());
        assertFalse(sim.removeComponent(0, 0).isEmpty());
        assertTrue(sim.getComponent(0, 0).isEmpty());
    }

    @Test
    void resize_preservesOverlapNoOpsSameSizeAndClampsNonPositive() {
        NuclearReactorSimulator sim = new NuclearReactorSimulator(2, 2);
        sim.placeComponent(0, 0, fuelStack);
        sim.placeComponent(1, 1, reflectorStack);
        sim.resize(2, 2);
        assertFalse(sim.getComponent(1, 1).isEmpty());

        sim.resize(2, 3);
        assertEquals(2, sim.getGridWidth());
        assertEquals(3, sim.getGridHeight());
        sim.resize(3, 3);
        assertEquals(3, sim.getGridWidth());
        assertEquals(3, sim.getGridHeight());
        assertFalse(sim.getComponent(1, 1).isEmpty());

        sim.resize(1, 0);
        assertEquals(1, sim.getGridWidth());
        assertEquals(1, sim.getGridHeight());
        assertFalse(sim.getComponent(0, 0).isEmpty());
    }

    @Test
    void transIn_fillsRowByRowAndStopsAfterQueueDrains() {
        NuclearReactorSimulator sim = new NuclearReactorSimulator(2, 1);
        sim.placeComponent(0, 0, reflectorStack);
        sim.getListToAdd().add(fuelStack.copy());
        sim.getListToAdd().add(fuelStack.copy());
        sim.setTransIn(true);

        assertTrue(sim.simulateTick());
        assertTrue(sim.isTransIn());
        assertEquals(1, sim.getListToAdd().size());
        assertFalse(sim.getComponent(1, 0).isEmpty());
        assertEquals(1, sim.getTotalFuelRods());
        assertEquals(1.2f, sim.getEfficiency(), 1e-6f);
        sim.removeComponent(0, 0);
        assertTrue(sim.simulateTick());
        assertFalse(sim.isTransIn());
        assertTrue(sim.getListToAdd().isEmpty());
    }

    @Test
    void thresholdsMeltdownAndEfficiency_shortCircuitAfterMeltdown() {
        NuclearReactorSimulator sim = new NuclearReactorSimulator(2, 2);
        assertEquals(0.0f, sim.getEfficiency(), 1e-6f);
        assertEquals(8000, sim.getOverheatingThreshold());
        assertEquals(9500, sim.getMeltdownThreshold());
        sim.setHeat(8000);
        assertFalse(sim.isOverHeat());
        sim.setHeat(9700);
        assertTrue(sim.isOverHeat());
        assertFalse(sim.simulateTick());
        assertTrue(sim.hasMeltdown());
        sim.getListToAdd().add(fuelStack.copy());
        sim.setTransIn(true);
        assertFalse(sim.simulateTick());
        assertEquals(1, sim.getListToAdd().size());
    }

    @Test
    void energyPerStepAndActiveFlag_followFuelOutputAndHeatThreshold() {
        NuclearReactorSimulator sim = new NuclearReactorSimulator(1, 1);
        sim.placeComponent(0, 0, fuelStack);
        assertTrue(sim.simulateTick());
        assertEquals(40L, sim.getCurrentOutput());
        assertEquals(800L, sim.getEnergyPerStep());
        assertEquals(800L, sim.getTotalEnergyProduced());
        assertTrue(sim.isActive());
        assertEquals(1.0f, sim.getEfficiency(), 1e-6f);

        NuclearReactorSimulator hotIdle = new NuclearReactorSimulator(1, 1);
        hotIdle.setHeat(1100);
        assertTrue(hotIdle.simulateTick());
        assertTrue(hotIdle.isActive());
    }
}
