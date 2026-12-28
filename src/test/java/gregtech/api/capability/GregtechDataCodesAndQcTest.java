package gregtech.api.capability;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.unification.material.registry.MaterialRegistry;

import net.minecraft.init.Bootstrap;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GregtechDataCodesAndQcTest {

    private static final int TEST_PUBLIC_CODE = 990_001;
    private static final int TEST_FILTERED_OUT_CODE = 990_002;
    private static final int TEST_PRIVATE_CODE = 990_003;

    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;
    private static IMaterialRegistryManager prevMaterialManager;

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevMaterialManager = GregTechAPI.materialManager;
        IMaterialRegistryManager mockManager = mock(IMaterialRegistryManager.class);
        MaterialRegistry mockRegistry = mock(MaterialRegistry.class);
        when(mockManager.getRegistries()).thenReturn(Collections.singletonList(mockRegistry));
        GregTechAPI.materialManager = mockManager;
        prevStone = Materials.Stone;
        if (Materials.Stone == null) {
            Materials.Stone = MarkerMaterials.Empty;
        }
    }

    @AfterAll
    static void restoreRegistries() {
        Materials.Stone = prevStone;
        GregTechAPI.materialManager = prevMaterialManager;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
    }

    @AfterEach
    void cleanCodes() {
        GregtechDataCodes.NAMES.remove(TEST_PUBLIC_CODE);
        GregtechDataCodes.NAMES.remove(TEST_FILTERED_OUT_CODE);
        GregtechDataCodes.NAMES.remove(TEST_PRIVATE_CODE);
    }

    @Test
    void retiredClipboardCodesKeepSubsequentWireIds() {
        assertEquals(22, GregtechDataCodes.SYNC_TILE_MODE);
        assertFalse(GregtechDataCodes.NAMES.containsKey(24));
        assertFalse(GregtechDataCodes.NAMES.containsKey(25));
        assertEquals(26, GregtechDataCodes.INIT_CLIPBOARD_NBT);
        assertEquals("INIT_CLIPBOARD_NBT:26", GregtechDataCodes.getNameFor(26));
        assertFalse(GregtechDataCodes.NAMES.containsKey(27));
        assertEquals(28, GregtechDataCodes.PUMP_HEAD_LEVEL);
        assertEquals(29, GregtechDataCodes.IS_WORKING);
        assertEquals(119, GregtechDataCodes.UPDATE_COVER_NBT);
    }

    @Test
    void retiredMonitorCodesKeepPluginAndCoverWireIds() {
        assertEquals(74, GregtechDataCodes.UPDATE_PLUGIN_ITEM);
        assertEquals(75, GregtechDataCodes.UPDATE_PLUGIN_DATA);
        assertEquals(76, GregtechDataCodes.UPDATE_PLUGIN_CONFIG);
        assertEquals(77, GregtechDataCodes.ACTION_PLUGIN_CONFIG);
        assertFalse(GregtechDataCodes.NAMES.containsKey(78));
        assertEquals(79, GregtechDataCodes.UPDATE_ADVANCED_VALID_POS);
        assertFalse(GregtechDataCodes.NAMES.containsKey(80));
        assertFalse(GregtechDataCodes.NAMES.containsKey(81));
        assertFalse(GregtechDataCodes.NAMES.containsKey(82));
        assertEquals(83, GregtechDataCodes.UPDATE_COVER_MODE);
    }

    @Test
    void registerFieldsSkipsPrivateNonStaticAndNonFinalAndRespectsValidIds() {
        GregtechDataCodes.registerFields(SampleCodes.class, TEST_PUBLIC_CODE);

        assertEquals("PUBLIC_VALID:" + TEST_PUBLIC_CODE, GregtechDataCodes.getNameFor(TEST_PUBLIC_CODE));
        assertEquals("Unknown_DataCode:" + TEST_FILTERED_OUT_CODE,
                GregtechDataCodes.getNameFor(TEST_FILTERED_OUT_CODE));
        assertEquals("Unknown_DataCode:" + TEST_PRIVATE_CODE,
                GregtechDataCodes.getNameFor(TEST_PRIVATE_CODE));
        assertTrue(GregtechDataCodes.getNameFor(GregtechDataCodes.INITIALIZE_MTE).startsWith("INITIALIZE_MTE:"));
    }

    @Test
    void registerFieldsWithoutValidIdsIncludesAllPublicStaticFinalInts() {
        GregtechDataCodes.registerFields(SampleCodes.class);

        assertEquals("PUBLIC_VALID:" + TEST_PUBLIC_CODE, GregtechDataCodes.getNameFor(TEST_PUBLIC_CODE));
        assertEquals("FILTERED_OUT:" + TEST_FILTERED_OUT_CODE, GregtechDataCodes.getNameFor(TEST_FILTERED_OUT_CODE));
        assertEquals("Unknown_DataCode:" + TEST_PRIVATE_CODE, GregtechDataCodes.getNameFor(TEST_PRIVATE_CODE));
    }

    @Test
    void qcComponentRegistryResolvesSupportedAndUnsupportedCircuitTiers() {
        ItemStack lvStack = new ItemStack(new Item());
        ItemStack evStack = new ItemStack(new Item());
        OreDictUnifier.onItemRegistration(new OreDictionary.OreRegisterEvent("circuitLv", lvStack));
        OreDictUnifier.onItemRegistration(new OreDictionary.OreRegisterEvent("circuitEv", evStack));

        assertNull(QCComponentRegistry.get(null));
        assertNull(QCComponentRegistry.get(ItemStack.EMPTY));
        assertFalse(QCComponentRegistry.isComponent(new ItemStack(new Item())));
        assertNull(QCComponentRegistry.get(lvStack));
        assertTrue(QCComponentRegistry.isComponent(evStack));
        QCComponentStats stats = QCComponentRegistry.get(evStack);
        assertNotNull(stats);
        assertEquals(GTValues.CWT[GTValues.LuV], stats.computation());
        assertEquals(4, stats.heatConstant());
    }

    @Test
    void qcComponentRegistryHandlesHighTierAndInvalidOreNames() {
        ItemStack bareCircuit = new ItemStack(new Item());
        ItemStack bogusCircuit = new ItemStack(new Item());
        ItemStack ironIngot = new ItemStack(new Item());
        ItemStack zpmStack = new ItemStack(new Item());
        OreDictUnifier.onItemRegistration(new OreDictionary.OreRegisterEvent("circuit", bareCircuit));
        OreDictUnifier.onItemRegistration(new OreDictionary.OreRegisterEvent("circuitBogus", bogusCircuit));
        OreDictUnifier.onItemRegistration(new OreDictionary.OreRegisterEvent("ingotIron", ironIngot));
        OreDictUnifier.onItemRegistration(new OreDictionary.OreRegisterEvent("circuitZpm", zpmStack));

        assertNull(QCComponentRegistry.get(bareCircuit));
        assertNull(QCComponentRegistry.get(bogusCircuit));
        assertFalse(QCComponentRegistry.isComponent(ironIngot));
        QCComponentStats zpmStats = QCComponentRegistry.get(zpmStack);
        assertNotNull(zpmStats);
        assertEquals(GTValues.CWT[GTValues.UHV], zpmStats.computation());
        assertEquals(32, zpmStats.heatConstant());
    }

    public static final class SampleCodes {
        @SuppressWarnings("unused")
        private static final int PRIVATE_CODE = TEST_PRIVATE_CODE;
        @SuppressWarnings("unused")
        public static int NON_FINAL = 990_004;
        @SuppressWarnings("unused")
        public final int NON_STATIC = 990_005;
        public static final int PUBLIC_VALID = TEST_PUBLIC_CODE;
        public static final int FILTERED_OUT = TEST_FILTERED_OUT_CODE;
    }
}
