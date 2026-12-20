package gregtech.api.unification;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.MarkerMaterial;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.unification.material.registry.MaterialRegistry;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.unification.stack.ItemAndMetadata;
import gregtech.api.unification.stack.ItemVariantMap;
import gregtech.api.unification.stack.UnificationEntry;
import gregtech.common.ConfigHolder;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.oredict.OreDictionary.OreRegisterEvent;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OreDictUnifierRegistrationTest {

    private static IModuleManager prevModules;
    private static IMaterialRegistryManager prevMaterials;
    private static MarkerMaterialRegistry prevMarkers;
    private static String[] prevPriorities;
    private static Material testMat;

    @BeforeAll
    static void init() throws ReflectiveOperationException {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        prevMaterials = GregTechAPI.materialManager;
        prevMarkers = GregTechAPI.markerMaterialRegistry;
        prevPriorities = ConfigHolder.compat.modPriorities;

        MaterialRegistry reg = Mockito.mock(MaterialRegistry.class);
        IMaterialRegistryManager mgr = Mockito.mock(IMaterialRegistryManager.class);
        testMat = new Material(new ResourceLocation("test", "ut_reg_mat")) {};
        Mockito.when(reg.getObject("ut_reg_mat")).thenReturn(testMat);
        Mockito.when(mgr.getRegistries()).thenReturn(Collections.singletonList(reg));
        GregTechAPI.materialManager = mgr;
        Constructor<MarkerMaterialRegistry> ctor = MarkerMaterialRegistry.class.getDeclaredConstructor();
        ctor.setAccessible(true);
        GregTechAPI.markerMaterialRegistry = ctor.newInstance();
    }

    @AfterEach
    void resetConfig() {
        ConfigHolder.compat.modPriorities = prevPriorities;
        OreDictUnifier.resetStackComparator();
    }

    @AfterAll
    static void cleanup() {
        GregTechAPI.materialManager = prevMaterials;
        GregTechAPI.markerMaterialRegistry = prevMarkers;
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void registersSingleVariantAndSubtypeItemsWithDefensiveCopies() {
        ItemStack iron = new ItemStack(Items.COAL, 1, 0);
        ItemStack dyeRed = new ItemStack(Items.DYE, 1, 1);
        ItemStack dyeWild = new ItemStack(Items.DYE, 1, GTValues.W);
        UnificationEntry entry = new UnificationEntry(OrePrefix.dust, testMat);
        try {
            OreDictUnifier.onItemRegistration(new OreRegisterEvent("dustUtRegMat", iron));
            OreDictUnifier.onItemRegistration(new OreRegisterEvent("dustUtRegMat", dyeRed));
            OreDictUnifier.onItemRegistration(new OreRegisterEvent("dyeRed", dyeWild));
            assertTrue(OreDictUnifier.hasOreDictionaryEntry(Items.COAL));
            assertTrue(OreDictUnifier.hasOreDictionary(iron, "dustUtRegMat"));
            assertTrue(OreDictUnifier.hasOreDictionary(new ItemStack(Items.DYE, 1, 4), "dyeRed"));
            assertFalse(OreDictUnifier.hasOreDictionary(dyeWild, "dustUtRegMat"));
            assertEquals(Collections.singleton("dustUtRegMat"), OreDictUnifier.getOreDictionaryNames(iron));
            assertTrue(OreDictUnifier.getOreDictionaryNames(new ItemStack(Items.DYE, 1, 1)).contains("dyeRed"));
            List<ItemStack> copies = OreDictUnifier.getAllWithOreDictionaryName("dustUtRegMat");
            assertEquals(2, copies.size());
            copies.get(0).setCount(64);
            assertEquals(1, OreDictUnifier.getAllWithOreDictionaryName("dustUtRegMat").get(0).getCount());
        } finally {
            OreDictUnifier.unregisterOre("dustUtRegMat", iron, entry);
            OreDictUnifier.unregisterOre("dustUtRegMat", dyeRed, entry);
            OreDictUnifier.unregisterOre("dyeRed", dyeWild, null);
        }
    }

    @Test
    void deduplicatesUnificationItemsAndSortsByComparator() {
        ItemStack stack = new ItemStack(Items.STICK, 1, 0);
        ItemStack unreg = new ItemStack(new Item(), 1, 0);
        UnificationEntry entry = new UnificationEntry(OrePrefix.dust, testMat);
        try {
            ConfigHolder.compat.modPriorities = new String[0];
            OreDictUnifier.resetStackComparator();
            OreDictUnifier.onItemRegistration(new OreRegisterEvent("dustUtRegMat", stack));
            OreDictUnifier.onItemRegistration(new OreRegisterEvent("dustUtRegMat", stack.copy()));
            OreDictUnifier.onItemRegistration(new OreRegisterEvent("dustUtRegMat", unreg));
            assertEquals(2, OreDictUnifier.getAll(entry).size());
            assertSame(unreg.getItem(), OreDictUnifier.getAll(entry).get(0).getItem());
            assertSame(unreg.getItem(), OreDictUnifier.getAllWithOreDictionaryName("dustUtRegMat").get(0).getItem());
        } finally {
            OreDictUnifier.unregisterOre("dustUtRegMat", stack, entry);
            OreDictUnifier.unregisterOre("dustUtRegMat", unreg, entry);
        }
    }

    @Test
    void resolvesMarkersAndRunsPrefixHandlers() throws ReflectiveOperationException {
        ItemStack stack = new ItemStack(Items.STICK, 1, 0);
        MarkerMaterial marker = MarkerMaterial.create("ut_reg_marker");
        UnificationEntry markerEntry = new UnificationEntry(OrePrefix.dust, marker);
        OrePrefix hookPrefix = OrePrefix.Builder.of("utRegHook", 1).build();
        UnificationEntry hookEntry = new UnificationEntry(hookPrefix, testMat);
        List<Material> seen = new ArrayList<>();
        hookPrefix.addProcessingHandler((p, m) -> seen.add(m));
        try {
            OreDictUnifier.onItemRegistration(new OreRegisterEvent("dustUtRegMarker", stack));
            OreDictUnifier.onItemRegistration(new OreRegisterEvent("utRegHookUtRegMat", stack));
            OrePrefix.runMaterialHandlers();
            assertEquals(1, OreDictUnifier.getAll(markerEntry).size());
            assertEquals(Collections.singletonList(testMat), seen);
        } finally {
            OreDictUnifier.unregisterOre("dustUtRegMarker", stack, markerEntry);
            OreDictUnifier.unregisterOre("utRegHookUtRegMat", stack, hookEntry);
            Method unreg = OrePrefix.class.getDeclaredMethod("unregisterPrefix", String.class);
            unreg.setAccessible(true);
            unreg.invoke(null, "utRegHook");
        }
    }

    @Test
    void handlesOreDictionaryEntryLookupsAndEmptyQueries() {
        ItemStack stack = new ItemStack(Items.BRICK, 1, 0);
        assertTrue(OreDictUnifier.getOreDictionaryNames(ItemStack.EMPTY).isEmpty());
        assertTrue(OreDictUnifier.getOreDictionaryNames(stack).isEmpty());
        assertFalse(OreDictUnifier.hasOreDictionary(ItemStack.EMPTY, "any"));
        assertFalse(OreDictUnifier.hasOreDictionary(stack, "any"));
        assertNull(OreDictUnifier.getOreDictionaryEntry(Items.BRICK));
        assertTrue(OreDictUnifier.getOreDictionaryEntryOrEmpty(Items.BRICK).isEmpty());
        assertTrue(OreDictUnifier.getAllWithOreDictionaryName("no_such_ore_ut").isEmpty());
        try {
            OreDictUnifier.onItemRegistration(new OreRegisterEvent("utCustomBrick", stack));
            ItemVariantMap<Set<String>> view = OreDictUnifier.getOreDictionaryEntry(Items.BRICK);
            assertNotNull(view);
            assertThrows(UnsupportedOperationException.class, () -> view.get(stack).add("hack"));
            assertFalse(OreDictUnifier.getOreDictionaryEntryOrEmpty(Items.BRICK).isEmpty());
        } finally {
            OreDictUnifier.unregisterOre("utCustomBrick", stack, null);
        }
    }

    @Test
    void comparatorHandlesEmptyAndConfiguredModPrioritiesSafely() {
        ConfigHolder.compat.modPriorities = new String[0];
        OreDictUnifier.resetStackComparator();
        Comparator<ItemAndMetadata> emptyCmp = OreDictUnifier.getSimpleItemStackComparator();
        Item unregistered = new Item();
        assertTrue(emptyCmp.compare(new ItemAndMetadata(unregistered, 0), new ItemAndMetadata(Items.COAL, 0)) < 0);

        ConfigHolder.compat.modPriorities = new String[] { "minecraft" };
        OreDictUnifier.resetStackComparator();
        Comparator<ItemStack> stackCmp = OreDictUnifier.getItemStackComparator();
        assertEquals(0, stackCmp.compare(new ItemStack(Items.COAL), new ItemStack(Items.IRON_INGOT)));
    }
}
