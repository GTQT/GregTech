package gregtech.api.unification;

import gregtech.api.GregTechAPI;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.properties.DustProperty;
import gregtech.api.unification.material.properties.GemProperty;
import gregtech.api.unification.material.properties.IngotProperty;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.unification.material.registry.MaterialRegistry;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.unification.stack.MaterialStack;
import gregtech.api.unification.stack.UnificationEntry;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.oredict.OreDictionary.OreRegisterEvent;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;

import static gregtech.api.GTValues.M;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OreDictUnifierLookupTest {

    private static IModuleManager prevModules;
    private static IMaterialRegistryManager prevMaterials;
    private static MarkerMaterialRegistry prevMarkers;
    private static Material metalMat;
    private static Material gemMat;
    private static Material dustMat;
    private static ItemStack INGOT_STACK;
    private static ItemStack INGOT_ALT;
    private static ItemStack DUST_STACK;
    private static ItemStack DUST_SMALL_STACK;
    private static ItemStack DUST_TINY_STACK;
    private static ItemStack NUGGET_STACK;
    private static ItemStack GEM_STACK;
    private static ItemStack STONE_STACK;
    private static ItemStack NO_UNIF_STACK;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        INGOT_STACK = new ItemStack(Items.IRON_INGOT, 1, 0);
        INGOT_ALT = new ItemStack(Items.GOLD_INGOT, 1, 0);
        DUST_STACK = new ItemStack(Items.SUGAR, 1, 0);
        DUST_SMALL_STACK = new ItemStack(Items.GLOWSTONE_DUST, 1, 0);
        DUST_TINY_STACK = new ItemStack(Items.GUNPOWDER, 1, 0);
        NUGGET_STACK = new ItemStack(Items.GOLD_NUGGET, 1, 0);
        GEM_STACK = new ItemStack(Items.DIAMOND, 1, 0);
        STONE_STACK = new ItemStack(Items.FLINT, 1, 0);
        NO_UNIF_STACK = new ItemStack(Items.BONE, 1, 0);
        prevMaterials = GregTechAPI.materialManager;
        prevMarkers = GregTechAPI.markerMaterialRegistry;

        metalMat = new Material(new ResourceLocation("test", "ut_lkp_metal")) {};
        metalMat.getProperties().setProperty(PropertyKey.INGOT, new IngotProperty());
        gemMat = new Material(new ResourceLocation("test", "ut_lkp_gem")) {};
        gemMat.getProperties().setProperty(PropertyKey.DUST, new DustProperty());
        gemMat.getProperties().setProperty(PropertyKey.GEM, new GemProperty());
        dustMat = new Material(new ResourceLocation("test", "ut_lkp_dust")) {};
        dustMat.getProperties().setProperty(PropertyKey.DUST, new DustProperty());

        MaterialRegistry reg = Mockito.mock(MaterialRegistry.class);
        IMaterialRegistryManager mgr = Mockito.mock(IMaterialRegistryManager.class);
        Mockito.when(reg.getObject("ut_lkp_metal")).thenReturn(metalMat);
        Mockito.when(reg.getObject("ut_lkp_gem")).thenReturn(gemMat);
        Mockito.when(reg.getObject("ut_lkp_dust")).thenReturn(dustMat);
        Mockito.when(mgr.getRegistries()).thenReturn(Collections.singletonList(reg));
        GregTechAPI.materialManager = mgr;
        GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();

        OreDictUnifier.onItemRegistration(new OreRegisterEvent("ingotUtLkpMetal", INGOT_STACK));
        OreDictUnifier.onItemRegistration(new OreRegisterEvent("ingotUtLkpMetal", INGOT_ALT));
        OreDictUnifier.onItemRegistration(new OreRegisterEvent("dustUtLkpDust", DUST_STACK));
        OreDictUnifier.onItemRegistration(new OreRegisterEvent("dustSmallUtLkpDust", DUST_SMALL_STACK));
        OreDictUnifier.onItemRegistration(new OreRegisterEvent("dustTinyUtLkpDust", DUST_TINY_STACK));
        OreDictUnifier.onItemRegistration(new OreRegisterEvent("nuggetUtLkpMetal", NUGGET_STACK));
        OreDictUnifier.onItemRegistration(new OreRegisterEvent("gemUtLkpGem", GEM_STACK));
        OreDictUnifier.onItemRegistration(new OreRegisterEvent("stone", STONE_STACK));
        OreDictUnifier.onItemRegistration(new OreRegisterEvent("paneGlass", NO_UNIF_STACK));
    }

    @AfterAll
    static void cleanup() {
        OreDictUnifier.unregisterOre("ingotUtLkpMetal", INGOT_STACK, new UnificationEntry(OrePrefix.ingot, metalMat));
        OreDictUnifier.unregisterOre("ingotUtLkpMetal", INGOT_ALT, new UnificationEntry(OrePrefix.ingot, metalMat));
        OreDictUnifier.unregisterOre("dustUtLkpDust", DUST_STACK, new UnificationEntry(OrePrefix.dust, dustMat));
        OreDictUnifier.unregisterOre("dustSmallUtLkpDust", DUST_SMALL_STACK, new UnificationEntry(OrePrefix.dustSmall, dustMat));
        OreDictUnifier.unregisterOre("dustTinyUtLkpDust", DUST_TINY_STACK, new UnificationEntry(OrePrefix.dustTiny, dustMat));
        OreDictUnifier.unregisterOre("nuggetUtLkpMetal", NUGGET_STACK, new UnificationEntry(OrePrefix.nugget, metalMat));
        OreDictUnifier.unregisterOre("gemUtLkpGem", GEM_STACK, new UnificationEntry(OrePrefix.gem, gemMat));
        OreDictUnifier.unregisterOre("stone", STONE_STACK, new UnificationEntry(OrePrefix.stone, null));
        OreDictUnifier.unregisterOre("paneGlass", NO_UNIF_STACK, new UnificationEntry(OrePrefix.paneGlass, null));
        GregTechAPI.materialManager = prevMaterials;
        GregTechAPI.markerMaterialRegistry = prevMarkers;
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void lookupMaterialPrefixAndEntryCoverEmptyAndRegisteredStacks() {
        assertNull(OreDictUnifier.getMaterial(ItemStack.EMPTY));
        assertNull(OreDictUnifier.getPrefix(ItemStack.EMPTY));
        assertNull(OreDictUnifier.getUnificationEntry(ItemStack.EMPTY));
        assertNull(OreDictUnifier.getMaterial(new ItemStack(Items.APPLE)));
        MaterialStack metalStack = OreDictUnifier.getMaterial(INGOT_STACK);
        assertNotNull(metalStack);
        assertSame(metalMat, metalStack.material);
        assertEquals(M, metalStack.amount);
        assertSame(OrePrefix.ingot, OreDictUnifier.getPrefix(INGOT_STACK));
        assertEquals(new UnificationEntry(OrePrefix.ingot, metalMat), OreDictUnifier.getUnificationEntry(INGOT_STACK));
    }

    @Test
    void getUnificatedAndOverloadsReturnCopiesWithCount() {
        assertTrue(OreDictUnifier.getUnificated(ItemStack.EMPTY).isEmpty());
        ItemStack unknown = new ItemStack(Items.APPLE, 3);
        assertSame(unknown, OreDictUnifier.getUnificated(unknown));
        assertSame(NO_UNIF_STACK, OreDictUnifier.getUnificated(NO_UNIF_STACK));
        ItemStack unified = OreDictUnifier.getUnificated(new ItemStack(Items.GOLD_INGOT, 5));
        assertEquals(5, unified.getCount());
        assertSame(Items.IRON_INGOT, unified.getItem());
        assertEquals(1, OreDictUnifier.get(new UnificationEntry(OrePrefix.ingot, metalMat)).getCount());
        assertEquals(7, OreDictUnifier.get(OrePrefix.ingot, metalMat, 7).getCount());
        assertEquals(1, OreDictUnifier.get("ingotUtLkpMetal").getCount());
        assertTrue(OreDictUnifier.get("missing_ore_name").isEmpty());
        assertTrue(OreDictUnifier.getAll(new UnificationEntry(OrePrefix.gem, dustMat)).isEmpty());
    }

    @Test
    void getDustIngotIngotOrDustAndGemResolveCorrectlyAndHandleNulls() {
        assertTrue(OreDictUnifier.getDust(null, M).isEmpty());
        assertTrue(OreDictUnifier.getDust(metalMat, M).isEmpty());
        assertEquals(2, OreDictUnifier.getDust(new MaterialStack(dustMat, M * 2)).getCount());
        assertSame(Items.GLOWSTONE_DUST, OreDictUnifier.getDust(dustMat, M / 4).getItem());
        assertSame(Items.GUNPOWDER, OreDictUnifier.getDust(dustMat, M / 9).getItem());
        assertTrue(OreDictUnifier.getDust(dustMat, M / 10).isEmpty());
        assertTrue(OreDictUnifier.getIngot(null, M).isEmpty() && OreDictUnifier.getIngot(dustMat, M).isEmpty());
        assertEquals(3, OreDictUnifier.getIngot(new MaterialStack(metalMat, M * 3)).getCount());
        assertTrue(OreDictUnifier.getIngot(metalMat, M * 9).isEmpty());
        assertSame(Items.GOLD_NUGGET, OreDictUnifier.getIngot(metalMat, M / 9).getItem());
        assertTrue(OreDictUnifier.getIngot(metalMat, M / 10).isEmpty());
        assertSame(Items.IRON_INGOT, OreDictUnifier.getIngotOrDust(new MaterialStack(metalMat, M)).getItem());
        assertSame(Items.SUGAR, OreDictUnifier.getIngotOrDust(dustMat, M).getItem());
        assertTrue(OreDictUnifier.getGem(null).isEmpty());
        ItemStack gem = OreDictUnifier.getGem(new MaterialStack(gemMat, M));
        assertTrue(gem.getItem() == Items.DIAMOND && gem.getCount() == 1);
        assertTrue(OreDictUnifier.getGem(new MaterialStack(gemMat, M * 2)).isEmpty());
        OreDictUnifier.registerOre(ItemStack.EMPTY, OrePrefix.dust, dustMat);
        OreDictUnifier.registerOre(ItemStack.EMPTY, "custom", dustMat);
        OreDictUnifier.registerOre(ItemStack.EMPTY, "rawOre");
    }

    @Test
    void selfReferencingStonePrefixFallsBackToPrefixMaterialType() {
        UnificationEntry entry = OreDictUnifier.getUnificationEntry(STONE_STACK);
        assertNotNull(entry);
        assertSame(OrePrefix.stone, entry.orePrefix);
        assertNull(entry.material);
    }
}
