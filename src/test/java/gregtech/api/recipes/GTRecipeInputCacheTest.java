package gregtech.api.recipes;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.api.recipes.ingredients.GTRecipeItemInput;
import gregtech.common.ConfigHolder;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTRecipeInputCacheTest {

    private static IModuleManager prevModules;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterEach
    void tearDown() {
        GTRecipeInputCache.disableCache(null);
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void deduplicateAndDeduplicateInputsRespectEnabledAndCachedStates() {
        GTRecipeInput a = new GTRecipeItemInput(new ItemStack(Items.STICK, 2));
        GTRecipeInput b = new GTRecipeItemInput(new ItemStack(Items.STICK, 2));
        List<GTRecipeInput> rawList = Arrays.asList(a, b);
        assertFalse(GTRecipeInputCache.isCacheEnabled());
        assertSame(a, GTRecipeInputCache.deduplicate(a));
        assertSame(rawList, GTRecipeInputCache.deduplicateInputs(rawList));

        GTRecipeInputCache.enableCache(8192);
        GTRecipeInputCache.enableCache(16384);
        assertTrue(GTRecipeInputCache.isCacheEnabled());
        assertTrue(GTRecipeInputCache.deduplicateInputs(Collections.emptyList()).isEmpty());

        GTRecipeInput cachedA = GTRecipeInputCache.deduplicate(a);
        assertSame(a, cachedA);
        assertTrue(a.isCached());
        assertSame(a, GTRecipeInputCache.deduplicate(b));
        assertFalse(b.isCached());
        assertSame(a, GTRecipeInputCache.deduplicate(a));

        GTRecipeInput c = new GTRecipeItemInput(new ItemStack(Items.COAL, 1));
        GTRecipeInput d = new GTRecipeItemInput(new ItemStack(Items.COAL, 1));
        List<GTRecipeInput> deduped = GTRecipeInputCache.deduplicateInputs(Arrays.asList(c, d));
        assertNotSame(rawList, deduped);
        assertSame(c, deduped.get(0));
        assertSame(c, deduped.get(1));
    }

    @Test
    void expectedAmountClampsAndDisableCacheRespectsThreshold() {
        NBTTagCompound tag = new NBTTagCompound();
        assertEquals(8192, GTRecipeInputCache.getExpectedInstanceAmount(tag));
        tag.setInteger("expectedIngredientInstances", 100);
        assertEquals(8192, GTRecipeInputCache.getExpectedInstanceAmount(tag));
        tag.setInteger("expectedIngredientInstances", 25000);
        assertEquals(25000, GTRecipeInputCache.getExpectedInstanceAmount(tag));
        tag.setInteger("expectedIngredientInstances", Integer.MAX_VALUE);
        assertEquals(1 << 30, GTRecipeInputCache.getExpectedInstanceAmount(tag));

        NBTTagCompound persist = new NBTTagCompound();
        GTRecipeInputCache.enableCache(8192);
        GTRecipeInputCache.deduplicate(new GTRecipeItemInput(new ItemStack(Items.APPLE)));
        assertFalse(GTRecipeInputCache.disableCache(persist));
        assertFalse(GTRecipeInputCache.isCacheEnabled());
        assertFalse(persist.hasKey("expectedIngredientInstances"));
        assertFalse(GTRecipeInputCache.disableCache(persist));
    }

    private static void populateUnique(int count) {
        GTRecipeInputCache.enableCache(8192);
        for (int i = 0; i < count; i++) {
            ItemStack s = new ItemStack(Items.STICK);
            NBTTagCompound t = new NBTTagCompound();
            t.setInteger("i", i);
            s.setTagCompound(t);
            GTRecipeInputCache.deduplicate(new GTRecipeItemInput(s));
        }
    }

    @Test
    void disableCachePersistsAtExactMinimumBoundaryAndSkipsUnchanged() {
        boolean prevDebug = ConfigHolder.misc.debug;
        NBTTagCompound persist = new NBTTagCompound();
        ConfigHolder.misc.debug = true;
        try {
            populateUnique(8191);
            assertFalse(GTRecipeInputCache.disableCache(persist));
            assertFalse(persist.hasKey("expectedIngredientInstances"));
            populateUnique(8193);
            assertTrue(GTRecipeInputCache.disableCache(persist));
            assertEquals(8193, persist.getInteger("expectedIngredientInstances"));
            populateUnique(8192);
            assertTrue(GTRecipeInputCache.disableCache(persist));
            assertEquals(8192, persist.getInteger("expectedIngredientInstances"));
            populateUnique(8192);
            assertFalse(GTRecipeInputCache.disableCache(persist));
            ConfigHolder.misc.debug = false;
            GTRecipeInputCache.enableCache(8192);
            assertFalse(GTRecipeInputCache.disableCache(null));
        } finally {
            GTRecipeInputCache.disableCache(null);
            ConfigHolder.misc.debug = prevDebug;
        }
    }

    @Test
    void calculateOptimalExpectedSizeHandlesBoundariesWithoutOverflow() {
        assertEquals(8192, GTRecipeInputCache.calculateOptimalExpectedSize(0));
        assertEquals(8192, GTRecipeInputCache.calculateOptimalExpectedSize(8192));
        assertEquals(8192, GTRecipeInputCache.calculateOptimalExpectedSize(12288));
        assertEquals(16384, GTRecipeInputCache.calculateOptimalExpectedSize(12289));
        assertEquals(1 << 29, GTRecipeInputCache.calculateOptimalExpectedSize(805_306_368));
        assertEquals(1 << 29, GTRecipeInputCache.calculateOptimalExpectedSize(805_306_369));
        assertEquals(1 << 29, GTRecipeInputCache.calculateOptimalExpectedSize(1 << 30));
    }
}
