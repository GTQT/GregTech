package gregtech.api.metatileentity.multiblock.nuclear.ic;

import gregtech.api.GregTechAPI;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.items.behaviors.AbstractMaterialPartBehavior;
import gregtech.common.items.behaviors.nuclear.ComponentHeatExchangerBehavior;
import gregtech.common.items.behaviors.nuclear.CoolantCellBehavior;
import gregtech.common.items.behaviors.nuclear.FuelRodBehavior;
import gregtech.common.items.behaviors.nuclear.HeatVentBehavior;
import gregtech.common.items.behaviors.nuclear.IrradiationTargetBehavior;
import gregtech.common.items.behaviors.nuclear.NeutronReflectorBehavior;
import gregtech.common.items.behaviors.nuclear.ReactorPlatingBehavior;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NuclearReactorSimulatorPrecisionTest {

    private static IModuleManager prevModule;
    private static MarkerMaterialRegistry prevMarker;
    private static Material prevStone;
    private static ItemStack fuel;
    private static ItemStack halfReflector;
    private static ItemStack vent;
    private static ItemStack coolant;
    private static ItemStack compExch;
    private static ItemStack plating;
    private static ItemStack targetExact;
    private static ItemStack targetHigh;

    @BeforeAll
    static void init() {
        Bootstrap.register();
        prevModule = RecipeUnitTestFixtures.initHeadless();
        prevMarker = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) Materials.Stone = MarkerMaterials.Empty;
        ResourceLocation key = new ResourceLocation("gregtech", "test_ic_sim_prec_item");
        Item existing = ForgeRegistries.ITEMS.getValue(key);
        StandardMetaItem item = existing instanceof StandardMetaItem ? (StandardMetaItem) existing :
                createAndRegister(key);
        fuel = new ItemStack(item, 1, 1);
        halfReflector = new ItemStack(item, 1, 2);
        vent = new ItemStack(item, 1, 3);
        coolant = new ItemStack(item, 1, 4);
        compExch = new ItemStack(item, 1, 5);
        plating = new ItemStack(item, 1, 6);
        targetExact = new ItemStack(item, 1, 7);
        targetHigh = new ItemStack(item, 1, 8);
    }

    private static StandardMetaItem createAndRegister(ResourceLocation key) {
        StandardMetaItem item = new StandardMetaItem((short) 0);
        item.setRegistryName(key);
        item.addItem(1, "p_fuel").addComponents(
                new FuelRodBehavior(50, Materials.Uranium, 30, 50, 0.4f, new ItemStack(Items.COAL)));
        item.addItem(2, "p_refl").addComponents(new NeutronReflectorBehavior(50, Materials.Iron, 0.5f));
        item.addItem(3, "p_vent").addComponents(new HeatVentBehavior(50, Materials.Iron, 30));
        item.addItem(4, "p_cool").addComponents(new CoolantCellBehavior(Materials.Water, 500, 50));
        item.addItem(5, "p_cexch").addComponents(new ComponentHeatExchangerBehavior(50, Materials.Iron, 100));
        item.addItem(6, "p_plate").addComponents(new ReactorPlatingBehavior(5, Materials.Iron, 2000, 0.3f));
        item.addItem(7, "p_texact").addComponents(new IrradiationTargetBehavior(44, 10, new ItemStack(Items.DIAMOND)));
        item.addItem(8, "p_thigh").addComponents(new IrradiationTargetBehavior(45, 10, new ItemStack(Items.EMERALD)));
        ForgeRegistries.ITEMS.register(item);
        return item;
    }

    @AfterAll
    static void cleanup() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarker;
        RecipeUnitTestFixtures.restoreModuleManager(prevModule);
    }

    @Test
    void fuelOutputAndReflectorBonus_matchExactMultiplierAndFlux() {
        NuclearReactorSimulator sim = new NuclearReactorSimulator(2, 2);
        sim.placeComponent(0, 0, fuel);
        sim.placeComponent(1, 0, halfReflector);
        sim.placeComponent(0, 1, targetExact);
        sim.placeComponent(1, 1, targetHigh);
        assertTrue(sim.simulateTick());
        assertEquals(1, sim.getTickCount());
        assertEquals(55L, sim.getCurrentOutput());
        assertEquals(33, sim.getCurrentHeat());
        assertEquals(44, sim.getCurrentNeutronFlux());
        assertEquals(1.1f, sim.getEfficiency(), 1e-6f);
        assertTrue(sim.isTransOut());
        assertEquals(1, sim.getListToTransfer().size());
        assertEquals(Items.DIAMOND, sim.getListToTransfer().get(0).getItem());
        assertFalse(sim.getComponent(1, 1).isEmpty());
    }

    @Test
    void clearingGrid_resetsAllComponentCountsCachesAndTickCounterAdvances() {
        NuclearReactorSimulator sim = new NuclearReactorSimulator(3, 2);
        sim.placeComponent(0, 0, fuel);
        sim.placeComponent(1, 0, vent);
        sim.placeComponent(2, 0, coolant);
        sim.placeComponent(0, 1, halfReflector);
        sim.placeComponent(1, 1, compExch);
        sim.placeComponent(2, 1, plating);
        assertTrue(sim.simulateTick());
        assertEquals(12000, sim.getMaxHeatCapacity());
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 2; y++) sim.removeComponent(x, y);
        }
        sim.setHeat(0);
        assertTrue(sim.simulateTick());
        assertEquals(2, sim.getTickCount());
        assertEquals(0, sim.getTotalFuelRods() + sim.getTotalHeatVents() + sim.getTotalCoolantCells());
        assertEquals(0, sim.getTotalHeatExchangers() + sim.getTotalReflectors() + sim.getTotalPlating());
        assertEquals(NuclearReactorSimulator.BASE_HEAT_CAPACITY, sim.getMaxHeatCapacity());
        assertEquals(0.0f, sim.getExplosionResistance(), 1e-6f);
    }

    @Test
    void writeToNBT_persistsAllFieldsAndReadClearsStaleQueues() {
        NuclearReactorSimulator sim = new NuclearReactorSimulator(2, 1);
        sim.placeComponent(0, 0, fuel);
        sim.placeComponent(1, 0, plating);
        sim.getListToAdd().add(vent.copy());
        sim.setTransIn(true);
        sim.setHeat(11600);
        assertFalse(sim.simulateTick());
        NBTTagCompound tag = sim.writeToNBT(new NBTTagCompound());
        assertEquals(12000, tag.getInteger("MaxHeatCapacity"));
        assertEquals(50L, tag.getLong("CurrentOutput"));
        assertTrue(tag.getBoolean("IsActive"));
        assertTrue(tag.getBoolean("HasMeltdown"));
        assertEquals(1, tag.getInteger("TickCount"));
        assertEquals(1000L, tag.getLong("TotalEnergyProduced"));
        assertEquals(0.0f, tag.getFloat("AverageReflectorBonus"), 1e-6f);
        assertEquals(0.3f, tag.getFloat("ExplosionResistance"), 1e-6f);
        assertFalse(tag.getBoolean("TransOut"));
        assertTrue(tag.getBoolean("TransIn"));

        sim.getListToTransfer().add(new ItemStack(Items.GOLD_INGOT));
        sim.readFromNBT(tag);
        assertTrue(sim.getListToTransfer().isEmpty());
        assertEquals(1, sim.getListToAdd().size());
    }

    @Test
    void activeMeltdownAndWearBoundaries_matchExactThresholds() {
        NuclearReactorSimulator activeLow = new NuclearReactorSimulator(1, 1);
        activeLow.setHeat(1010);
        assertTrue(activeLow.simulateTick());
        assertFalse(activeLow.isActive());
        activeLow.setHeat(1012);
        assertTrue(activeLow.simulateTick());
        assertTrue(activeLow.isActive());

        NuclearReactorSimulator melt = new NuclearReactorSimulator(1, 1);
        melt.setHeat(9595);
        assertFalse(melt.simulateTick());
        assertTrue(melt.hasMeltdown());

        NuclearReactorSimulator idleVent = new NuclearReactorSimulator(1, 1);
        idleVent.placeComponent(0, 0, vent);
        assertTrue(idleVent.simulateTick());
        assertEquals(0, AbstractMaterialPartBehavior.getPartDamage(idleVent.getComponent(0, 0)));
        idleVent.setHeat(10);
        assertTrue(idleVent.simulateTick());
        assertEquals(1, AbstractMaterialPartBehavior.getPartDamage(idleVent.getComponent(0, 0)));
    }
}
