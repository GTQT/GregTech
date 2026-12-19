package gregtech.api.items.materialitem;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.items.metaitem.ElectricItemMath;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.DustProperty;
import gregtech.api.unification.material.properties.MaterialToolProperty;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.unification.material.registry.MaterialRegistry;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class MetaPrefixItemLogicTest {

    private static IModuleManager prevModule;
    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;
    private static MaterialRegistry registry;
    private static Material fuelMat;
    private static Material toolMat;
    private static MetaPrefixItem dustItem;
    private static MetaPrefixItem ingotItem;

    @BeforeAll
    static void setUp() {
        prevModule = RecipeUnitTestFixtures.initHeadless();
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) {
            Materials.Stone = MarkerMaterials.Empty;
        }
        registry = Mockito.mock(MaterialRegistry.class);
        fuelMat = Mockito.mock(Material.class);
        DustProperty dust = new DustProperty(2, 1600);
        when(fuelMat.getProperty(PropertyKey.DUST)).thenReturn(dust);
        when(fuelMat.getMaterialRGB()).thenReturn(0xAA5500);
        toolMat = Mockito.mock(Material.class);
        MaterialToolProperty tool = new MaterialToolProperty(4.0F, 2.0F, 100, 3);
        when(toolMat.getProperty(PropertyKey.TOOL)).thenReturn(tool);
        when(registry.getObjectById(1)).thenReturn(fuelMat);
        when(registry.getObjectById(2)).thenReturn(toolMat);
        dustItem = new MetaPrefixItem(registry, OrePrefix.dust);
        ingotItem = new MetaPrefixItem(registry, OrePrefix.ingot);
    }

    @AfterAll
    static void tearDown() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
        RecipeUnitTestFixtures.restoreModuleManager(prevModule);
    }

    @Test
    void burnTimeScalesWithoutOverflowAndHandlesMissingProperty() {
        ItemStack fuel = new ItemStack(dustItem, 1, 1);
        assertEquals(ElectricItemMath.scaledBurnTime(1600L, OrePrefix.dust.getMaterialAmount(fuelMat), GTValues.M),
                dustItem.getItemBurnTime(fuel));
        assertEquals(-1, dustItem.getItemBurnTime(new ItemStack(dustItem, 1, 99)));
        DustProperty huge = new DustProperty(2, Integer.MAX_VALUE);
        Material hugeMat = Mockito.mock(Material.class);
        when(hugeMat.getProperty(PropertyKey.DUST)).thenReturn(huge);
        when(registry.getObjectById(3)).thenReturn(hugeMat);
        MetaPrefixItem blockItem = new MetaPrefixItem(registry, OrePrefix.block);
        assertEquals(Integer.MAX_VALUE, blockItem.getItemBurnTime(new ItemStack(blockItem, 1, 3)));
    }

    @Test
    void tryGetMaterialStackLimitAndBeaconPaymentMatchCurrentContract() {
        ItemStack dustStack = new ItemStack(dustItem, 1, 1);
        assertSame(fuelMat, MetaPrefixItem.tryGetMaterial(dustStack));
        assertNull(MetaPrefixItem.tryGetMaterial(new ItemStack(Items.STICK)));
        assertSame(OrePrefix.dust, dustItem.getOrePrefix());
        assertEquals(OrePrefix.dust.maxStackSize, dustItem.getItemStackLimit(dustStack));
        assertFalse(ingotItem.isBeaconPayment(new ItemStack(ingotItem, 1, 2)));
        assertTrue(dustItem.isBeaconPayment(new ItemStack(dustItem, 1, 2)));
        assertFalse(dustItem.isBeaconPayment(new ItemStack(dustItem, 1, 1)));
    }
}
