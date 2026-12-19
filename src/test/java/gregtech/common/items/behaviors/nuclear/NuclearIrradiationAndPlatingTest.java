package gregtech.common.items.behaviors.nuclear;

import gregtech.api.GregTechAPI;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NuclearIrradiationAndPlatingTest {

    private static IModuleManager prevModule;
    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;
    private static StandardMetaItem metaItem;
    private static IrradiationTargetBehavior target;
    private static NeutronReflectorBehavior reflector;
    private static ReactorPlatingBehavior plating;
    private static ItemStack targetStack;
    private static ItemStack reflectorStack;
    private static ItemStack platingStack;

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
        target = new IrradiationTargetBehavior(100, 10, new ItemStack(Items.DIAMOND, 2));
        reflector = new NeutronReflectorBehavior(50, Materials.Iron, Float.NaN);
        plating = new ReactorPlatingBehavior(0, Materials.Iron, -10, Float.NaN);
        metaItem = new StandardMetaItem((short) 0);
        metaItem.setRegistryName("gregtech", "test_nuclear_irrad_plating_item");
        targetStack = metaItem.addItem(1, "test_target").addComponents(target).getStackForm();
        reflectorStack = metaItem.addItem(2, "test_reflector").addComponents(reflector).getStackForm();
        platingStack = metaItem.addItem(3, "test_plating").addComponents(plating).getStackForm();
    }

    @AfterAll
    static void cleanup() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
        RecipeUnitTestFixtures.restoreModuleManager(prevModule);
    }

    @Test
    void irradiationTarget_gatesOnMinimumFluxPreventsOverflowAndCopiesProduct() {
        ItemStack stack = new ItemStack(Items.IRON_INGOT);
        assertEquals(100, target.getRequiredExposure());
        assertEquals(10, target.getMinimumNeutronFlux());
        assertEquals(0, target.getExposure(stack));
        assertFalse(target.advanceExposure(stack, 9));
        assertEquals(0, target.getExposure(stack));

        assertFalse(target.advanceExposure(stack, 40));
        assertEquals(40, target.getExposure(stack));
        assertTrue(target.advanceExposure(stack, Integer.MAX_VALUE));
        assertEquals(100, target.getExposure(stack));
        assertTrue(target.applyDamage(stack, 999));

        ItemStack prod1 = target.getIrradiatedProduct();
        prod1.setCount(1);
        ItemStack prod2 = target.getIrradiatedProduct();
        assertNotSame(prod1, prod2);
        assertEquals(2, prod2.getCount());
    }

    @Test
    void irradiationTarget_clampsNegativeExposureTagToZero() {
        ItemStack stack = new ItemStack(Items.IRON_INGOT);
        stack.getOrCreateSubCompound("ReactorData").setInteger("IrradiationExposure", -50);
        assertEquals(0, target.getExposure(stack));
        assertNull(IrradiationTargetBehavior.getInstanceFor(ItemStack.EMPTY));
        assertSame(target, IrradiationTargetBehavior.getInstanceFor(targetStack));
    }

    @Test
    void neutronReflector_rejectsNanAndClampsEfficiency() {
        assertEquals(0.0F, reflector.getReflectionEfficiency());
        assertEquals(1, reflector.getDurabilityCost());
        assertTrue(reflector.wearsOnlyWhileWorking());
        assertSame(reflector, NeutronReflectorBehavior.getInstanceFor(reflectorStack));
        assertNull(NeutronReflectorBehavior.getInstanceFor(new ItemStack(Items.STICK)));

        NeutronReflectorBehavior over = new NeutronReflectorBehavior(10, Materials.Iron, 2.5F);
        NeutronReflectorBehavior under = new NeutronReflectorBehavior(10, Materials.Iron, -0.5F);
        assertEquals(1.0F, over.getReflectionEfficiency());
        assertEquals(0.0F, under.getReflectionEfficiency());
    }

    @Test
    void reactorPlating_neverConsumesDurabilityAndRejectsNanResistance() {
        assertEquals(1, plating.getPartMaxDurability(platingStack));
        assertEquals(0, plating.getHeatCapacityBoost());
        assertEquals(0.0F, plating.getExplosionResistance());
        assertFalse(plating.consumesDurability());
        assertSame(plating, ReactorPlatingBehavior.getInstanceFor(platingStack));
        assertNull(ReactorPlatingBehavior.getInstanceFor(new ItemStack(Items.STICK)));

        ReactorPlatingBehavior strong = new ReactorPlatingBehavior(5, Materials.Iron, 500, 2.5F);
        assertEquals(500, strong.getHeatCapacityBoost());
        assertEquals(1.0F, strong.getExplosionResistance());
        ReactorPlatingBehavior nonFinite = new ReactorPlatingBehavior(5, Materials.Iron, 500, Float.POSITIVE_INFINITY);
        assertEquals(0.0F, nonFinite.getExplosionResistance());
    }

    @Test
    void getInstanceFor_rejectsInvalidMetaAndMismatchedNuclearBehaviors() {
        ItemStack invalidMeta = new ItemStack(metaItem, 1, 999);
        assertNull(IrradiationTargetBehavior.getInstanceFor(new ItemStack(Items.STICK)));
        assertNull(IrradiationTargetBehavior.getInstanceFor(invalidMeta));
        assertNull(IrradiationTargetBehavior.getInstanceFor(reflectorStack));
        assertNull(NeutronReflectorBehavior.getInstanceFor(invalidMeta));
        assertNull(NeutronReflectorBehavior.getInstanceFor(targetStack));
        assertNull(ReactorPlatingBehavior.getInstanceFor(invalidMeta));
        assertNull(ReactorPlatingBehavior.getInstanceFor(reflectorStack));
    }
}
