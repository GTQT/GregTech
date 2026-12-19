package gregtech.common.covers.filter.readers;

import gregtech.api.modules.IModuleManager;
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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BaseFilterReaderTest {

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
    void inventoryTagSlotValidationAndReadStackWork() {
        ItemStack first = new ItemStack(Items.PAPER);
        ItemStack second = new ItemStack(Items.BOOK);
        BaseFilterReader reader = new BaseFilterReader(first, 3);

        assertSame(first, reader.getContainer());
        assertEquals(3, reader.getSize());
        assertFalse(reader.validateSlotIndex(-1));
        assertTrue(reader.validateSlotIndex(0));
        assertTrue(reader.validateSlotIndex(2));
        assertFalse(reader.validateSlotIndex(3));
        assertEquals(3, reader.getInventoryNbt().tagCount());
        assertTrue(reader.getTagAt(-1).isEmpty());
        assertTrue(reader.getTagAt(3).isEmpty());
        assertTrue(reader.getTagAt(1).isEmpty());

        reader.readStack(second);
        assertSame(second, reader.getContainer());
        assertSame(reader.getStackTag(), reader.serializeNBT());
    }

    @Test
    void maxTransferRateClampsAndNotifiesOnlyOnChange() {
        AtomicInteger rateChanges = new AtomicInteger();
        BaseFilterReader reader = new BaseFilterReader(new ItemStack(Items.PAPER), 2) {
            @Override
            public void onTransferRateChange() {
                rateChanges.incrementAndGet();
            }
        };

        reader.setMaxTransferRate(0);
        assertEquals(1, reader.getMaxTransferRate());
        reader.setMaxTransferRate(32);
        assertEquals(32, reader.getMaxTransferRate());
        assertEquals(1, rateChanges.get());
        reader.setMaxTransferRate(32);
        assertEquals(1, rateChanges.get());
    }

    @Test
    void blacklistTogglesTagLimitsRateAndTriggersDirty() {
        AtomicInteger dirty = new AtomicInteger();
        AtomicInteger rateChanges = new AtomicInteger();
        BaseFilterReader reader = new BaseFilterReader(new ItemStack(Items.PAPER), 2) {
            @Override
            public void onTransferRateChange() {
                rateChanges.incrementAndGet();
            }
        };
        reader.markDirty();
        reader.setDirtyNotifiable(dirty::incrementAndGet);
        reader.setMaxTransferRate(32);

        reader.setBlacklistFilter(true);
        assertTrue(reader.isBlacklistFilter());
        assertEquals(1, reader.getMaxTransferRate());
        assertEquals(2, rateChanges.get());
        assertEquals(1, dirty.get());

        reader.setBlacklistFilter(true);
        assertEquals(1, dirty.get());
        reader.setBlacklistFilter(false);
        assertFalse(reader.isBlacklistFilter());
        assertEquals(32, reader.getMaxTransferRate());
        assertFalse(reader.getStackTag().hasKey("IsBlacklist"));
    }

    @Test
    void deserializeAndHandleLegacyNbtRestoreBlacklistFlag() {
        BaseFilterReader reader = new BaseFilterReader(new ItemStack(Items.PAPER), 1);
        NBTTagCompound tag = new NBTTagCompound();
        reader.deserializeNBT(tag);
        assertFalse(reader.isBlacklistFilter());

        tag.setBoolean("IsBlacklist", true);
        reader.deserializeNBT(tag);
        assertTrue(reader.isBlacklistFilter());

        NBTTagCompound legacy = new NBTTagCompound();
        reader.handleLegacyNBT(legacy);
        assertTrue(reader.isBlacklistFilter());

        legacy.setBoolean("IsBlacklist", false);
        reader.handleLegacyNBT(legacy);
        assertFalse(reader.isBlacklistFilter());
    }
}
