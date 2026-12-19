package gregtech.common.covers.filter.readers;

import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SimpleItemFilterReaderTest {

    private static IModuleManager prevModules;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void cleanup() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void ignoreDamageAndIgnoreNbtToggleTagsAndDirtyFlag() {
        AtomicInteger dirty = new AtomicInteger();
        SimpleItemFilterReader reader = new SimpleItemFilterReader(new ItemStack(Items.PAPER), 3);
        reader.setDirtyNotifiable(dirty::incrementAndGet);

        assertEquals(3, reader.getSlots());
        assertTrue(reader.isIgnoreDamage());
        assertTrue(reader.isIgnoreNBT());
        reader.setIgnoreDamage(true);
        reader.setIgnoreNBT(true);
        assertEquals(0, dirty.get());

        reader.setIgnoreDamage(false);
        reader.setIgnoreNBT(false);
        assertFalse(reader.isIgnoreDamage());
        assertFalse(reader.isIgnoreNBT());
        assertEquals(2, dirty.get());

        reader.setIgnoreDamage(true);
        reader.setIgnoreNBT(true);
        assertTrue(reader.isIgnoreDamage());
        assertTrue(reader.isIgnoreNBT());
        assertFalse(reader.getStackTag().hasKey(SimpleItemFilterReader.RESPECT_DAMAGE));
        assertFalse(reader.getStackTag().hasKey(SimpleItemFilterReader.RESPECT_NBT));
    }

    @Test
    void setStackInSlotDoesNotMutateCallerAndPreservesLargeCounts() {
        SimpleItemFilterReader reader = new SimpleItemFilterReader(new ItemStack(Items.PAPER), 3);
        reader.setMaxTransferRate(300);
        ItemStack oversized = new ItemStack(Items.IRON_INGOT, 400);

        reader.setStackInSlot(0, oversized);
        assertEquals(400, oversized.getCount());
        assertEquals(300, reader.getStackInSlot(0).getCount());
        assertEquals(300, reader.getSlotLimit(0));

        reader.setStackInSlot(1, new ItemStack(Items.COAL, 12));
        assertEquals(12, reader.getStackInSlot(1).getCount());
        reader.setStackInSlot(1, ItemStack.EMPTY);
        assertTrue(reader.getStackInSlot(1).isEmpty());
        reader.setStackInSlot(9, new ItemStack(Items.GOLD_INGOT, 5));
        assertTrue(reader.getStackInSlot(9).isEmpty());

        reader.setMaxTransferRate(100);
        assertEquals(100, reader.getStackInSlot(0).getCount());
        reader.setBlacklistFilter(true);
        assertEquals(1, reader.getStackInSlot(0).getCount());
    }

    @Test
    void setAndGetPreserveNegativeSignedByteCountsAbove127() {
        SimpleItemFilterReader reader = new SimpleItemFilterReader(new ItemStack(Items.PAPER), 3);
        reader.setMaxTransferRate(1024);
        int[] counts = { 128, 255, 256 };
        for (int i = 0; i < counts.length; i++) {
            ItemStack input = new ItemStack(Items.IRON_INGOT, counts[i]);
            reader.setStackInSlot(i, input);
            ItemStack loaded = reader.getStackInSlot(i);
            assertEquals(Items.IRON_INGOT, loaded.getItem());
            assertEquals(counts[i], loaded.getCount());
        }
    }

    @Test
    void insertItemValidatesSlotMergesAndRespectsSimulate() {
        SimpleItemFilterReader reader = new SimpleItemFilterReader(new ItemStack(Items.PAPER), 2);
        reader.setMaxTransferRate(10);
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 6);

        assertSame(iron, reader.insertItem(-1, iron, false));
        assertSame(iron, reader.insertItem(2, iron, false));
        assertTrue(reader.insertItem(0, ItemStack.EMPTY, false).isEmpty());

        assertTrue(reader.insertItem(0, iron, true).isEmpty());
        assertTrue(reader.getStackInSlot(0).isEmpty());

        assertTrue(reader.insertItem(0, iron, false).isEmpty());
        ItemStack overflow = reader.insertItem(0, new ItemStack(Items.IRON_INGOT, 8), false);
        assertEquals(4, overflow.getCount());
        assertEquals(10, reader.getStackInSlot(0).getCount());
        ItemStack full = reader.insertItem(0, new ItemStack(Items.IRON_INGOT, 1), false);
        assertEquals(1, full.getCount());
        ItemStack incompatible = new ItemStack(Items.COAL, 2);
        assertSame(incompatible, reader.insertItem(0, incompatible, false));
    }

    @Test
    void extractItemRejectsNonPositiveAmountAndRespectsSimulate() {
        SimpleItemFilterReader reader = new SimpleItemFilterReader(new ItemStack(Items.PAPER), 2);
        reader.setMaxTransferRate(16);
        reader.setStackInSlot(0, new ItemStack(Items.DIAMOND, 10));

        assertTrue(reader.extractItem(0, 0, false).isEmpty());
        assertTrue(reader.extractItem(0, -5, false).isEmpty());
        assertEquals(10, reader.getStackInSlot(0).getCount());
        assertTrue(reader.extractItem(1, 5, false).isEmpty());

        assertEquals(4, reader.extractItem(0, 4, true).getCount());
        assertEquals(10, reader.getStackInSlot(0).getCount());

        assertEquals(4, reader.extractItem(0, 4, false).getCount());
        assertEquals(6, reader.getStackInSlot(0).getCount());
        assertEquals(6, reader.extractItem(0, 12, true).getCount());
        assertEquals(6, reader.getStackInSlot(0).getCount());
        assertEquals(6, reader.extractItem(0, 12, false).getCount());
        assertTrue(reader.getStackInSlot(0).isEmpty());
    }
}
