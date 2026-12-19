package gregtech.api.metatileentity.multiblock.nuclear.ic;

import gregtech.api.GregTechAPI;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.items.behaviors.nuclear.FuelRodBehavior;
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

class NuclearReactorSimulatorNbtTest {

    private static IModuleManager prevModule;
    private static MarkerMaterialRegistry prevMarker;
    private static Material prevStone;
    private static ItemStack fuel;
    private static ItemStack plating;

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
        ResourceLocation key = new ResourceLocation("gregtech", "test_ic_sim_nbt_item");
        Item existing = ForgeRegistries.ITEMS.getValue(key);
        if (existing instanceof StandardMetaItem) {
            StandardMetaItem meta = (StandardMetaItem) existing;
            fuel = new ItemStack(meta, 1, 1);
            plating = new ItemStack(meta, 1, 2);
            return;
        }
        StandardMetaItem item = new StandardMetaItem((short) 0);
        item.setRegistryName(key);
        fuel = item.addItem(1, "nbt_fuel").addComponents(
                new FuelRodBehavior(100, Materials.Uranium, 20, 40, 1.0f, new ItemStack(Items.COAL))).getStackForm();
        plating = item.addItem(2, "nbt_plate").addComponents(
                new ReactorPlatingBehavior(5, Materials.Iron, 3000, 0.4f)).getStackForm();
        ForgeRegistries.ITEMS.register(item);
    }

    @AfterAll
    static void cleanup() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarker;
        RecipeUnitTestFixtures.restoreModuleManager(prevModule);
    }

    @Test
    void readFromNBT_restoresEfficiencyAndComponentCountsImmediately() {
        NuclearReactorSimulator original = new NuclearReactorSimulator(3, 2);
        original.placeComponent(0, 0, fuel);
        original.placeComponent(1, 0, plating);
        original.setHeat(450);
        NBTTagCompound tag = original.writeToNBT(new NBTTagCompound());
        tag.setFloat("AverageReflectorBonus", 0.4f);

        NuclearReactorSimulator loaded = new NuclearReactorSimulator(1, 1);
        loaded.readFromNBT(tag);
        assertEquals(3, loaded.getGridWidth());
        assertEquals(2, loaded.getGridHeight());
        assertEquals(450, loaded.getCurrentHeat());
        assertEquals(1, loaded.getTotalFuelRods());
        assertEquals(1, loaded.getTotalPlating());
        assertEquals(13000, loaded.getMaxHeatCapacity());
        assertEquals(0.4f, loaded.getExplosionResistance(), 1e-6f);
        assertEquals(1.4f, loaded.getEfficiency(), 1e-6f);
    }

    @Test
    void readFromNBT_clampsNegativeHeatAndPreservesQueues() {
        NuclearReactorSimulator original = new NuclearReactorSimulator(2, 2);
        original.getListToTransfer().add(new ItemStack(Items.DIAMOND));
        original.getListToAdd().add(fuel.copy());
        original.getListToAdd().add(ItemStack.EMPTY);
        original.setTransOut(false);
        original.setTransIn(false);
        NBTTagCompound tag = original.writeToNBT(new NBTTagCompound());
        tag.setInteger("CurrentHeat", -500);

        NuclearReactorSimulator loaded = new NuclearReactorSimulator(2, 2);
        loaded.readFromNBT(tag);
        assertEquals(0, loaded.getCurrentHeat());
        assertTrue(loaded.isTransOut());
        assertTrue(loaded.isTransIn());
        assertEquals(1, loaded.getListToTransfer().size());
        assertEquals(1, loaded.getListToAdd().size());
        assertFalse(loaded.hasMeltdown());
    }

    @Test
    void readFromNBT_skipsEmptyGridEntriesAndClampsSize() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("GridWidth", 2);
        tag.setInteger("GridHeight", 0);
        NBTTagCompound grid = new NBTTagCompound();
        grid.setTag("0,0", new NBTTagCompound());
        tag.setTag("ComponentGrid", grid);

        NuclearReactorSimulator loaded = new NuclearReactorSimulator(2, 2);
        loaded.readFromNBT(tag);
        assertEquals(2, loaded.getGridWidth());
        assertEquals(1, loaded.getGridHeight());
        assertEquals(NuclearReactorSimulator.BASE_HEAT_CAPACITY, loaded.getMaxHeatCapacity());
        assertTrue(loaded.getComponent(0, 0).isEmpty());
        assertEquals(0.0f, loaded.getEfficiency(), 1e-6f);
    }
}
