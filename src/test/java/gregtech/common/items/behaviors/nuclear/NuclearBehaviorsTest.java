package gregtech.common.items.behaviors.nuclear;

import gregtech.api.GregTechAPI;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.items.behaviors.AbstractMaterialPartBehavior;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NuclearBehaviorsTest {

    private static IModuleManager prevModule;
    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;
    private static StandardMetaItem metaItem;
    private static NuclearComponentBehavior component;
    private static CoolantCellBehavior coolant;
    private static FuelRodBehavior fuelRod;
    private static ItemStack componentStack;
    private static ItemStack coolantStack;
    private static ItemStack fuelStack;
    private static ItemStack plainMetaStack;

    @BeforeAll
    static void init() {
        Bootstrap.register();
        prevModule = RecipeUnitTestFixtures.initHeadless();
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) {
            Materials.Stone = MarkerMaterials.Empty;
        }
        component = new NuclearComponentBehavior(0);
        coolant = new CoolantCellBehavior(Materials.Water, 0, -5);
        fuelRod = new FuelRodBehavior(100, Materials.Uranium, -10, -20, -1.0F, new ItemStack(Items.COAL, 1, 7));
        metaItem = new StandardMetaItem((short) 0);
        metaItem.setRegistryName("gregtech", "test_nuclear_behaviors_item");
        componentStack = metaItem.addItem(1, "test_nuc_comp").addComponents(component).getStackForm();
        coolantStack = metaItem.addItem(2, "test_coolant").addComponents(coolant).getStackForm();
        fuelStack = metaItem.addItem(3, "test_fuel_rod").addComponents(fuelRod).getStackForm();
        plainMetaStack = metaItem.addItem(4, "test_nuc_plain").getStackForm();
    }

    @AfterAll
    static void cleanup() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
        RecipeUnitTestFixtures.restoreModuleManager(prevModule);
    }

    @Test
    void nuclearComponent_clampsMaxDurabilityPercentAndShrinksOnExhaustion() {
        assertEquals(1, component.getPartMaxDurability(componentStack));
        assertEquals(1, component.getMaxStackSize(componentStack, 64));
        assertTrue(component.consumesDurability());
        assertFalse(component.wearsOnlyWhileWorking());
        assertEquals(1, component.getDurabilityCostForStep(50));

        NuclearComponentBehavior normal = new NuclearComponentBehavior(100);
        ItemStack stack = new ItemStack(Items.IRON_INGOT);
        assertEquals(1.0D, normal.getDurabilityPercent(stack), 1.0E-9);
        assertTrue(normal.applyDamage(stack, 25));
        assertEquals(0.75D, normal.getDurabilityPercent(stack), 1.0E-9);
        assertFalse(normal.applyDamage(stack, Integer.MAX_VALUE));
        assertTrue(stack.isEmpty());
    }

    @Test
    void coolantCell_preservesNonShrinkingContractAndClampsStats() {
        assertEquals(1, coolant.getHeatCapacity(coolantStack));
        assertEquals(1, coolant.getCoolingRate());
        assertTrue(coolant.wearsOnlyWhileWorking());
        assertEquals(0, coolant.getDurabilityCostForStep(-5));
        assertEquals(42, coolant.getDurabilityCostForStep(42));

        CoolantCellBehavior cell = new CoolantCellBehavior(Materials.Water, 100, 10);
        ItemStack stack = new ItemStack(Items.WATER_BUCKET);
        assertTrue(cell.applyDamage(stack, 60));
        assertEquals(60, AbstractMaterialPartBehavior.getPartDamage(stack));
        assertFalse(cell.applyDamage(stack, 50));
        assertEquals(1, stack.getCount());
    }

    @Test
    void fuelRod_clampsNegativeOutputsAndTransformsMetaOnExhaustion() {
        assertEquals(0, fuelRod.getHeatOutput());
        assertEquals(0, fuelRod.getEnergyOutput());
        assertEquals(0.0F, fuelRod.getNeutronEmission());

        ItemStack stack = new ItemStack(Items.IRON_INGOT, 1, 2);
        assertTrue(fuelRod.applyDamage(stack, 40));
        assertEquals(40, AbstractMaterialPartBehavior.getPartDamage(stack));

        assertFalse(fuelRod.applyDamage(stack, Integer.MAX_VALUE));
        assertEquals(1, stack.getCount());
        assertEquals(7, stack.getItemDamage());
        assertTrue(stack.getTagCompound().isEmpty());
    }

    @Test
    void getInstanceFor_resolvesRegisteredBehaviorsAndRejectsPlainItems() {
        assertSame(component, NuclearComponentBehavior.getInstanceFor(componentStack));
        assertSame(coolant, CoolantCellBehavior.getInstanceFor(coolantStack));
        assertSame(fuelRod, FuelRodBehavior.getInstanceFor(fuelStack));
        assertNull(NuclearComponentBehavior.getInstanceFor(new ItemStack(Items.STICK)));
        assertNull(CoolantCellBehavior.getInstanceFor(new ItemStack(Items.STICK)));
        assertNull(FuelRodBehavior.getInstanceFor(new ItemStack(Items.STICK)));
        ItemStack invalidMeta = new ItemStack(metaItem, 1, 999);
        assertNull(NuclearComponentBehavior.getInstanceFor(invalidMeta));
        assertNull(CoolantCellBehavior.getInstanceFor(invalidMeta));
        assertNull(FuelRodBehavior.getInstanceFor(invalidMeta));
        assertNull(NuclearComponentBehavior.getInstanceFor(plainMetaStack));
        assertNull(CoolantCellBehavior.getInstanceFor(componentStack));
        assertNull(FuelRodBehavior.getInstanceFor(coolantStack));
    }

    @Test
    void nuclearComponent_getDurabilityPercentReturnsZeroForNonPositiveMax() {
        NuclearComponentBehavior zeroMax = new NuclearComponentBehavior(10) {
            @Override
            public int getPartMaxDurability(ItemStack itemStack) {
                return 0;
            }
        };
        ItemStack stack = new ItemStack(Items.IRON_INGOT);
        assertEquals(0.0D, zeroMax.getDurabilityPercent(stack), 1.0E-9);
        assertEquals(1.0D, component.getDurabilityPercent(stack), 1.0E-9);
    }
}
