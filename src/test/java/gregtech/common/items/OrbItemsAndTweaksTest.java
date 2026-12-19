package gregtech.common.items;

import gregtech.api.GregTechAPI;
import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrbItemsAndTweaksTest {

    private static final int DIM_A = 990101;
    private static final int DIM_B = 990102;

    private static IModuleManager prevModule;
    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;
    private static OrbItems orbItems;
    private static MetaItem<?>.MetaValueItem orbA;
    private static MetaItem<?>.MetaValueItem orbB;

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
        orbItems = new OrbItems();
        orbA = orbItems.addItem(1, "display.test_planet_a");
        orbB = orbItems.addItem(2, "plain_test_orb");
    }

    @AfterEach
    void clearMappings() {
        OrbItems.setDisplayItem(DIM_A, null);
        OrbItems.setDisplayItem(DIM_B, null);
    }

    @AfterAll
    static void tearDown() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
        RecipeUnitTestFixtures.restoreModuleManager(prevModule);
    }

    @Test
    void setDisplayItemRemovesStaleForwardAndReverseMappings() {
        OrbItems.setDisplayItem(DIM_A, orbA);
        assertEquals(Integer.valueOf(DIM_A), OrbItems.getDimension(orbA.getStackForm()));
        assertTrue(orbA.isItemEqual(OrbItems.getDisplayItem(DIM_A)));

        OrbItems.setDisplayItem(DIM_B, orbA);
        assertTrue(OrbItems.getDisplayItem(DIM_A).isEmpty());
        assertEquals(Integer.valueOf(DIM_B), OrbItems.getDimension(orbA.getStackForm()));
        assertTrue(orbA.isItemEqual(OrbItems.getDisplayItem(DIM_B)));

        OrbItems.setDisplayItem(DIM_B, orbB);
        assertNull(OrbItems.getDimension(orbA.getStackForm()));
        assertEquals(Integer.valueOf(DIM_B), OrbItems.getDimension(orbB.getStackForm()));
        assertTrue(orbB.isItemEqual(OrbItems.getDisplayItem(DIM_B)));
    }

    @Test
    void getDimensionAndDisplayItemHandleMissingAndNonMetaStacks() {
        assertTrue(OrbItems.getDisplayItem(DIM_A).isEmpty());
        assertNull(OrbItems.getDimension(ItemStack.EMPTY));
        assertNull(OrbItems.getDimension(new ItemStack(Items.STICK)));
        assertNull(OrbItems.getDimension(new ItemStack(orbItems, 1, 999)));
        assertNull(OrbItems.getDimension(orbA.getStackForm()));
    }

    @Test
    void formatModelPathStripsDisplayPrefixAndFallsBackForRegularNames() {
        assertEquals("metaitems/display/test_planet_a", orbItems.formatModelPath(orbA));
        assertEquals("metaitems/plain_test_orb", orbItems.formatModelPath(orbB));
    }
}
