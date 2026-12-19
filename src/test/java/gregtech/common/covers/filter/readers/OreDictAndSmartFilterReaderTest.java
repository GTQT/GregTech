package gregtech.common.covers.filter.readers;

import gregtech.api.modules.IModuleManager;
import gregtech.api.util.oreglob.OreGlob;
import gregtech.common.covers.filter.SmartItemFilter;
import gregtech.common.covers.filter.oreglob.impl.ImpossibleOreGlob;
import gregtech.common.covers.filter.oreglob.impl.OreGlobParser;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OreDictAndSmartFilterReaderTest {

    private static IModuleManager prevModules;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        OreGlob.setCompiler((expr, ignoreCase) -> new OreGlobParser(expr, ignoreCase).compile());
    }

    @AfterAll
    static void cleanup() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void oreDictReaderCompilesExpressionAndClearsResultWhenEmpty() {
        AtomicInteger dirty = new AtomicInteger();
        OreDictFilterReader reader = new OreDictFilterReader(new ItemStack(Items.PAPER));
        reader.setDirtyNotifiable(dirty::incrementAndGet);

        assertEquals("", reader.getExpression());
        assertTrue(reader.isCaseSensitive());
        assertTrue(reader.shouldMatchAll());
        assertSame(ImpossibleOreGlob.getInstance(), reader.getGlob());
        assertNull(reader.getResult());

        reader.setExpression("ingot*");
        reader.setExpression("ingot*");
        assertNotNull(reader.getResult());
        assertTrue(reader.getGlob().matches("ingotIron"));
        assertFalse(reader.getGlob().matches("INGOTIRON"));

        reader.setExpression("");
        assertNull(reader.getResult());
        assertSame(ImpossibleOreGlob.getInstance(), reader.getGlob());
        assertEquals(2, dirty.get());
    }

    @Test
    void oreDictReaderCaseSensitiveAndMatchAllFlagsMarkDirtyOnChange() {
        AtomicInteger dirty = new AtomicInteger();
        OreDictFilterReader reader = new OreDictFilterReader(new ItemStack(Items.PAPER));
        reader.setDirtyNotifiable(dirty::incrementAndGet);
        reader.setExpression("ingot*");

        reader.setCaseSensitive(false);
        reader.setCaseSensitive(false);
        assertTrue(reader.getGlob().matches("INGOTIRON"));
        reader.setMatchAll(false);
        reader.setMatchAll(false);
        assertFalse(reader.shouldMatchAll());

        reader.setCaseSensitive(true);
        reader.setMatchAll(true);
        assertTrue(reader.isCaseSensitive());
        assertTrue(reader.shouldMatchAll());
        assertEquals(5, dirty.get());
    }

    @Test
    void oreDictReaderDeserializeAndLegacyNbtRestoreFields() {
        OreDictFilterReader reader = new OreDictFilterReader(new ItemStack(Items.PAPER));
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("OreDictionaryFilter", "plate*");
        tag.setBoolean("caseSensitive", false);
        tag.setBoolean("matchAll", false);
        reader.deserializeNBT(tag);

        assertEquals("plate*", reader.getExpression());
        assertFalse(reader.isCaseSensitive());
        assertFalse(reader.shouldMatchAll());

        NBTTagCompound legacyFilter = new NBTTagCompound();
        legacyFilter.setString("OreDictionaryFilter", "dust*");
        legacyFilter.setBoolean("caseSensitive", true);
        legacyFilter.setBoolean("matchAll", true);
        NBTTagCompound root = new NBTTagCompound();
        root.setTag(BaseFilterReader.KEY_LEGACY_FILTER, legacyFilter);

        OreDictFilterReader legacyReader = new OreDictFilterReader(new ItemStack(Items.PAPER));
        legacyReader.handleLegacyNBT(root);
        assertEquals("dust*", legacyReader.getExpression());
        assertTrue(legacyReader.isCaseSensitive());
        assertTrue(legacyReader.shouldMatchAll());
    }

    @Test
    void smartItemFilterReaderDefaultsSetsAndRestoresMode() {
        AtomicInteger dirty = new AtomicInteger();
        SmartItemFilterReader reader = new SmartItemFilterReader(new ItemStack(Items.PAPER));
        reader.setDirtyNotifiable(dirty::incrementAndGet);

        assertEquals(SmartItemFilter.SmartFilteringMode.ELECTROLYZER, reader.getFilteringMode());
        reader.setFilteringMode(SmartItemFilter.SmartFilteringMode.SIFTER);
        assertEquals(SmartItemFilter.SmartFilteringMode.SIFTER, reader.getFilteringMode());
        assertTrue(dirty.get() >= 2);

        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setBoolean("IsBlacklist", true);
        nbt.setInteger("FilterMode", SmartItemFilter.SmartFilteringMode.CENTRIFUGE.ordinal());
        reader.deserializeNBT(nbt);
        assertEquals(SmartItemFilter.SmartFilteringMode.CENTRIFUGE, reader.getFilteringMode());
        assertTrue(reader.isBlacklistFilter());

        NBTTagCompound legacyFilter = new NBTTagCompound();
        legacyFilter.setInteger("FilterMode", SmartItemFilter.SmartFilteringMode.ELECTROLYZER.ordinal());
        NBTTagCompound root = new NBTTagCompound();
        root.setBoolean("IsBlacklist", false);
        root.setTag(BaseFilterReader.KEY_LEGACY_FILTER, legacyFilter);
        reader.handleLegacyNBT(root);
        assertEquals(SmartItemFilter.SmartFilteringMode.ELECTROLYZER, reader.getFilteringMode());
        assertFalse(reader.isBlacklistFilter());
    }
}
