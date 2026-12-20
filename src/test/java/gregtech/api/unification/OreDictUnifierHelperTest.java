package gregtech.api.unification;

import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.unification.stack.UnificationEntry;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static gregtech.api.GTValues.M;
import static gregtech.api.unification.OreDictUnifierHelper.FORM_BLOCK;
import static gregtech.api.unification.OreDictUnifierHelper.FORM_DUST;
import static gregtech.api.unification.OreDictUnifierHelper.FORM_DUST_SMALL;
import static gregtech.api.unification.OreDictUnifierHelper.FORM_DUST_TINY;
import static gregtech.api.unification.OreDictUnifierHelper.FORM_INGOT;
import static gregtech.api.unification.OreDictUnifierHelper.FORM_NONE;
import static gregtech.api.unification.OreDictUnifierHelper.FORM_NUGGET;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OreDictUnifierHelperTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void cleanup() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void splitCamelCaseHandlesStandardUpperAndDigitTokens() {
        assertEquals(Arrays.asList("ore", "Basaltic", "Mineral", "Sand"),
                OreDictUnifierHelper.splitCamelCase("oreBasalticMineralSand"));
        assertEquals(Arrays.asList("A", "B", "D", "ust"),
                OreDictUnifierHelper.splitCamelCase("ABDust"));
        assertEquals(Collections.singletonList("dust"), OreDictUnifierHelper.splitCamelCase("dust"));
        assertEquals(Arrays.asList("tier1", "Cell"), OreDictUnifierHelper.splitCamelCase("tier1Cell"));
        assertEquals(Collections.emptyList(), OreDictUnifierHelper.splitCamelCase(""));
    }

    @Test
    void resolveOreNameReturnsDirectPrefixWithoutMaterialLookup() {
        List<String> lookedUp = new ArrayList<>();
        UnificationEntry entry = OreDictUnifierHelper.resolveOreName("dust",
                name -> "dust".equals(name) ? OrePrefix.dust : null,
                name -> {
                    lookedUp.add(name);
                    return null;
                });
        assertNotNull(entry);
        assertSame(OrePrefix.dust, entry.orePrefix);
        assertNull(entry.material);
        assertTrue(lookedUp.isEmpty());
    }

    @Test
    void resolveOreNameShortCircuitsWhenPrefixMissingAndResolvesMultiWord() {
        Material basaltic = new Material(new ResourceLocation("test", "basaltic_mineral_sand")) {};
        List<String> lookedUp = new ArrayList<>();
        UnificationEntry entry = OreDictUnifierHelper.resolveOreName("oreBasalticMineralSand",
                name -> "ore".equals(name) ? OrePrefix.ore : null,
                name -> {
                    lookedUp.add(name);
                    return "basaltic_mineral_sand".equals(name) ? basaltic : null;
                });
        assertNotNull(entry);
        assertSame(OrePrefix.ore, entry.orePrefix);
        assertSame(basaltic, entry.material);
        assertEquals(Collections.singletonList("basaltic_mineral_sand"), lookedUp);
        UnificationEntry second = OreDictUnifierHelper.resolveOreName("oreGraniteIron",
                name -> "ore".equals(name) ? OrePrefix.ore : ("oreGranite".equals(name) ? OrePrefix.oreGranite : null),
                name -> "iron".equals(name) ? basaltic : null);
        assertNotNull(second);
        assertSame(OrePrefix.oreGranite, second.orePrefix);
    }

    @Test
    void resolveOreNameReturnsNullWhenNoMaterialMatches() {
        assertNull(OreDictUnifierHelper.resolveOreName("oreUnknownThing",
                name -> "ore".equals(name) ? OrePrefix.ore : null,
                name -> null));
        assertNull(OreDictUnifierHelper.resolveOreName("",
                name -> null,
                name -> null));
    }

    @Test
    void selectDustFormAndCountCoverExactThresholdsAndOverflow() {
        assertEquals(FORM_NONE, OreDictUnifierHelper.selectDustForm(0, M));
        assertEquals(FORM_NONE, OreDictUnifierHelper.selectDustForm(M, 0));
        assertEquals(FORM_NONE, OreDictUnifierHelper.selectDustForm(M / 9 - 1, M));
        assertEquals(FORM_DUST, OreDictUnifierHelper.selectDustForm(M * 2, M));
        assertEquals(2, OreDictUnifierHelper.computeDustCount(FORM_DUST, M * 2, M));
        assertEquals(FORM_DUST, OreDictUnifierHelper.selectDustForm(M * 16 + 1, M));
        assertEquals(FORM_DUST_SMALL, OreDictUnifierHelper.selectDustForm(M / 4, M));
        assertEquals(1, OreDictUnifierHelper.computeDustCount(FORM_DUST_SMALL, M / 4, M));
        assertEquals(FORM_DUST_SMALL, OreDictUnifierHelper.selectDustForm(M * 8 + 1, M));
        assertEquals(32, OreDictUnifierHelper.computeDustCount(FORM_DUST_SMALL, M * 8 + 1, M));
        assertEquals(FORM_DUST_TINY, OreDictUnifierHelper.selectDustForm(M / 9, M));
        assertEquals(1, OreDictUnifierHelper.computeDustCount(FORM_DUST_TINY, M / 9, M));
        assertEquals(Integer.MAX_VALUE, OreDictUnifierHelper.computeDustCount(FORM_DUST, Long.MAX_VALUE, 1));
    }

    @Test
    void selectIngotFormAndCountCoverBlocksIngotsNuggetsAndExtremeLongs() {
        assertEquals(FORM_NONE, OreDictUnifierHelper.selectIngotForm(-5, M));
        assertEquals(FORM_NONE, OreDictUnifierHelper.selectIngotForm(M / 9 - 1, M));
        assertEquals(FORM_BLOCK, OreDictUnifierHelper.selectIngotForm(M * 9, M));
        assertEquals(1, OreDictUnifierHelper.computeIngotCount(FORM_BLOCK, M * 9, M));
        assertEquals(FORM_INGOT, OreDictUnifierHelper.selectIngotForm(M * 3, M));
        assertEquals(3, OreDictUnifierHelper.computeIngotCount(FORM_INGOT, M * 3, M));
        assertEquals(FORM_INGOT, OreDictUnifierHelper.selectIngotForm(M * 16 + 5, M));
        assertEquals(FORM_NUGGET, OreDictUnifierHelper.selectIngotForm(M / 9, M));
        assertEquals(1, OreDictUnifierHelper.computeIngotCount(FORM_NUGGET, M / 9, M));
        assertEquals(0, OreDictUnifierHelper.computeIngotCount(FORM_BLOCK, Long.MAX_VALUE, Long.MAX_VALUE / 4));
        assertEquals(0, OreDictUnifierHelper.computeIngotCount(FORM_NONE, M, M));
        assertEquals(0, OreDictUnifierHelper.computeDustCount(FORM_NONE, M, M));
        assertEquals(0, OreDictUnifierHelper.computeDustCount(FORM_DUST, 0, M));
        assertEquals(0, OreDictUnifierHelper.computeDustCount(FORM_DUST, M, 0));
        assertEquals(0, OreDictUnifierHelper.computeIngotCount(FORM_INGOT, 0, M));
        assertEquals(0, OreDictUnifierHelper.computeIngotCount(FORM_INGOT, M, 0));
        assertEquals(Integer.MAX_VALUE, OreDictUnifierHelper.computeDustCount(FORM_DUST_SMALL, Long.MAX_VALUE, 1));
    }

    @Test
    void scaleDivisionHandlesLargeUnitWithoutOverflowAndClampsStackSizes() {
        long hugeUnit = Long.MAX_VALUE - 5;
        assertEquals(FORM_NONE, OreDictUnifierHelper.selectDustForm(1, 10));
        assertEquals(FORM_DUST_TINY, OreDictUnifierHelper.selectDustForm(2, 10));
        assertEquals(FORM_DUST_TINY, OreDictUnifierHelper.selectDustForm(hugeUnit / 2 + 1, hugeUnit));
        assertEquals(4, OreDictUnifierHelper.computeDustCount(FORM_DUST_TINY, hugeUnit / 2 + 1, hugeUnit));
        assertEquals(2, OreDictUnifierHelper.computeDustCount(FORM_DUST_SMALL, hugeUnit / 2 + 10, hugeUnit));
        assertEquals(0, OreDictUnifierHelper.clampStackSize(0));
        assertEquals(0, OreDictUnifierHelper.clampStackSize(-100));
        assertEquals(Integer.MAX_VALUE, OreDictUnifierHelper.clampStackSize(Integer.MAX_VALUE + 1L));
        assertEquals(42, OreDictUnifierHelper.clampStackSize(42L));
    }

    @Test
    void compareByModNamespaceHandlesNullResourceLocations() {
        ResourceLocation a = new ResourceLocation("alpha", "item");
        ResourceLocation b = new ResourceLocation("beta", "item");
        assertTrue(OreDictUnifierHelper.compareByModNamespace(a, b) < 0);
        assertTrue(OreDictUnifierHelper.compareByModNamespace(b, a) > 0);
        assertEquals(0, OreDictUnifierHelper.compareByModNamespace(null, null));
        assertTrue(OreDictUnifierHelper.compareByModNamespace(null, a) < 0);
        assertTrue(OreDictUnifierHelper.compareByModNamespace(a, null) > 0);
    }
}
