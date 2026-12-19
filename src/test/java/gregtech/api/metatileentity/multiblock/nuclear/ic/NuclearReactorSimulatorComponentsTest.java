package gregtech.api.metatileentity.multiblock.nuclear.ic;

import gregtech.api.GregTechAPI;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.items.behaviors.nuclear.ComponentHeatExchangerBehavior;
import gregtech.common.items.behaviors.nuclear.ComponentHeatVentBehavior;
import gregtech.common.items.behaviors.nuclear.CoolantCellBehavior;
import gregtech.common.items.behaviors.nuclear.FuelRodBehavior;
import gregtech.common.items.behaviors.nuclear.HeatExchangerBehavior;
import gregtech.common.items.behaviors.nuclear.HeatVentBehavior;
import gregtech.common.items.behaviors.nuclear.IrradiationTargetBehavior;
import gregtech.common.items.behaviors.nuclear.NeutronReflectorBehavior;
import gregtech.common.items.behaviors.nuclear.ReactorHeatExchangerBehavior;
import gregtech.common.items.behaviors.nuclear.ReactorPlatingBehavior;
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

class NuclearReactorSimulatorComponentsTest {

    private static IModuleManager prevModule;
    private static MarkerMaterialRegistry prevMarker;
    private static Material prevStone;
    private static ItemStack fuel;
    private static ItemStack weakFuel;
    private static ItemStack vent;
    private static ItemStack compVent;
    private static ItemStack exch;
    private static ItemStack compExch;
    private static ItemStack reactorExch;
    private static ItemStack coolant;
    private static ItemStack reflZero;
    private static ItemStack plating;
    private static ItemStack target;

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
        item.setRegistryName("gregtech", "test_ic_sim_comp_item");
        fuel = item.addItem(1, "c_fuel").addComponents(
                new FuelRodBehavior(1, Materials.Uranium, 200, 50, 1.0f, new ItemStack(Items.COAL))).getStackForm();
        weakFuel = item.addItem(2, "c_wfuel").addComponents(
                new FuelRodBehavior(50, Materials.Uranium, 0, 10, 0.5f, new ItemStack(Items.COAL))).getStackForm();
        vent = item.addItem(3, "c_vent").addComponents(new HeatVentBehavior(50, Materials.Iron, 30)).getStackForm();
        compVent = item.addItem(4, "c_cvent").addComponents(
                new ComponentHeatVentBehavior(50, Materials.Iron, 250)).getStackForm();
        exch = item.addItem(5, "c_exch").addComponents(new HeatExchangerBehavior(50, Materials.Iron, 40)).getStackForm();
        compExch = item.addItem(6, "c_cexch").addComponents(
                new ComponentHeatExchangerBehavior(50, Materials.Iron, 150)).getStackForm();
        reactorExch = item.addItem(7, "c_rexch").addComponents(
                new ReactorHeatExchangerBehavior(50, Materials.Iron, 20, 80)).getStackForm();
        coolant = item.addItem(8, "c_cool").addComponents(
                new CoolantCellBehavior(Materials.Water, 500, 50)).getStackForm();
        reflZero = item.addItem(9, "c_rzero").addComponents(
                new NeutronReflectorBehavior(50, Materials.Iron, 0.0f)).getStackForm();
        plating = item.addItem(10, "c_plate").addComponents(
                new ReactorPlatingBehavior(5, Materials.Iron, 2000, 0.7f)).getStackForm();
        target = item.addItem(11, "c_target").addComponents(
                new IrradiationTargetBehavior(40, 10, new ItemStack(Items.DIAMOND))).getStackForm();
    }

    @AfterAll
    static void cleanup() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarker;
        RecipeUnitTestFixtures.restoreModuleManager(prevModule);
    }

    @Test
    void ventsAndCoolant_coolReactorAndRespectAdjacentFuelRods() {
        NuclearReactorSimulator sim = new NuclearReactorSimulator(3, 1);
        sim.placeComponent(0, 0, weakFuel);
        sim.placeComponent(1, 0, compVent);
        sim.placeComponent(2, 0, vent);
        sim.setHeat(500);
        assertTrue(sim.simulateTick());
        assertEquals(1, sim.getTotalFuelRods());
        assertEquals(2, sim.getTotalHeatVents());
        assertEquals(367, sim.getCurrentHeat());

        NuclearReactorSimulator coolantSim = new NuclearReactorSimulator(2, 1);
        coolantSim.placeComponent(0, 0, coolant);
        coolantSim.placeComponent(1, 0, compVent);
        coolantSim.setHeat(200);
        assertTrue(coolantSim.simulateTick());
        assertEquals(1, coolantSim.getTotalCoolantCells());
        assertEquals(149, coolantSim.getCurrentHeat());
    }

    @Test
    void heatExchangers_requireAdjacentSinkAndCapTransfer() {
        NuclearReactorSimulator isolated = new NuclearReactorSimulator(2, 1);
        isolated.placeComponent(0, 0, exch);
        isolated.setHeat(500);
        assertTrue(isolated.simulateTick());
        assertEquals(495, isolated.getCurrentHeat());

        NuclearReactorSimulator sink = new NuclearReactorSimulator(3, 2);
        sink.placeComponent(0, 0, weakFuel);
        sink.placeComponent(1, 0, compExch);
        sink.placeComponent(2, 0, coolant);
        sink.placeComponent(0, 1, vent);
        sink.placeComponent(1, 1, exch);
        sink.placeComponent(2, 1, reactorExch);
        sink.setHeat(500);
        assertTrue(sink.simulateTick());
        assertEquals(3, sink.getTotalHeatExchangers());
        assertEquals(258, sink.getCurrentHeat());
    }

    @Test
    void platingReflectorZeroAndFuelExhaustion_updateCapacityAndQueues() {
        NuclearReactorSimulator sim = new NuclearReactorSimulator(3, 1);
        sim.placeComponent(0, 0, plating);
        sim.placeComponent(1, 0, plating);
        sim.placeComponent(2, 0, reflZero);
        assertTrue(sim.simulateTick());
        assertEquals(2, sim.getTotalPlating());
        assertEquals(14000, sim.getMaxHeatCapacity());
        assertEquals(1.0f, sim.getExplosionResistance(), 1e-6f);
        assertEquals(1, sim.getTotalReflectors());

        NuclearReactorSimulator rodSim = new NuclearReactorSimulator(1, 1);
        rodSim.placeComponent(0, 0, fuel);
        assertTrue(rodSim.simulateTick());
        assertTrue(rodSim.isTransOut());
        assertEquals(1, rodSim.getListToTransfer().size());
        assertTrue(rodSim.getComponent(0, 0).isEmpty());
    }

    @Test
    void irradiationTarget_completesWithFluxAndSkipsWithoutFlux() {
        NuclearReactorSimulator idle = new NuclearReactorSimulator(3, 1);
        idle.placeComponent(0, 0, target);
        idle.placeComponent(1, 0, new ItemStack(Items.STICK));
        idle.placeComponent(2, 0, compExch);
        assertTrue(idle.simulateTick());
        assertFalse(idle.isTransOut());
        idle.removeComponent(1, 0);
        assertTrue(idle.placeComponent(1, 0, vent));
        idle.setHeat(8200);
        assertTrue(idle.simulateTick());

        NuclearReactorSimulator active = new NuclearReactorSimulator(2, 1);
        active.placeComponent(0, 0, weakFuel);
        active.placeComponent(1, 0, target);
        assertTrue(active.simulateTick());
        assertTrue(active.isTransOut());
        assertEquals(1, active.getListToTransfer().size());
        assertEquals(Items.DIAMOND, active.getListToTransfer().get(0).getItem());
        assertTrue(active.getComponent(1, 0).isEmpty());
    }
}
