package gregtech.common.covers.filter.readers;

import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SimpleItemFilterReaderNbtTest {

    private static IModuleManager prevModules;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void cleanup() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @ParameterizedTest
    @CsvSource({
            "true,  true",
            "false, true",
            "true,  false",
            "false, false"
    })
    void serializeAndDeserializeRoundTripIgnoreFlags(boolean ignoreDamage, boolean ignoreNbt) {
        SimpleItemFilterReader source = new SimpleItemFilterReader(new ItemStack(Items.PAPER), 2);
        source.setIgnoreDamage(ignoreDamage);
        source.setIgnoreNBT(ignoreNbt);
        NBTTagCompound nbt = source.serializeNBT().copy();

        SimpleItemFilterReader target = new SimpleItemFilterReader(new ItemStack(Items.PAPER), 2);
        target.setIgnoreDamage(!ignoreDamage);
        target.setIgnoreNBT(!ignoreNbt);
        target.deserializeNBT(nbt);

        if (!ignoreDamage) {
            assertFalse(target.isIgnoreDamage());
        }
        if (!ignoreNbt) {
            assertFalse(target.isIgnoreNBT());
        }
        assertEquals(source.getStackTag().getBoolean(SimpleItemFilterReader.RESPECT_DAMAGE),
                !source.isIgnoreDamage());
        assertEquals(source.getStackTag().getBoolean(SimpleItemFilterReader.RESPECT_NBT),
                !source.isIgnoreNBT());
    }

    @Test
    void deserializeExplicitFalseKeysEnablesIgnoreFlags() {
        SimpleItemFilterReader reader = new SimpleItemFilterReader(new ItemStack(Items.PAPER), 1);
        reader.setIgnoreDamage(false);
        reader.setIgnoreNBT(false);

        NBTTagCompound explicitFalse = new NBTTagCompound();
        explicitFalse.setBoolean(SimpleItemFilterReader.RESPECT_DAMAGE, false);
        explicitFalse.setBoolean(SimpleItemFilterReader.RESPECT_NBT, false);
        reader.deserializeNBT(explicitFalse);

        assertTrue(reader.isIgnoreDamage());
        assertTrue(reader.isIgnoreNBT());
    }

    @Test
    void handleLegacyNbtRestoresBigStackSizesAndSkipsOutOfBoundsSlots() {
        ItemStackHandler legacyInv = new ItemStackHandler(4);
        legacyInv.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 1));
        legacyInv.setStackInSlot(3, new ItemStack(Items.GOLD_INGOT, 1));

        NBTTagCompound itemTag = legacyInv.serializeNBT();
        NBTTagCompound bigSizes = new NBTTagCompound();
        bigSizes.setInteger("0", 256);
        itemTag.setTag(SimpleItemFilterReader.LEGACY_STACK_SIZE, bigSizes);

        NBTTagCompound legacyFilter = new NBTTagCompound();
        legacyFilter.setTag(SimpleItemFilterReader.LEGACY_ITEM_KEY, itemTag);
        NBTTagCompound root = new NBTTagCompound();
        root.setTag(BaseFilterReader.KEY_LEGACY_FILTER, legacyFilter);

        SimpleItemFilterReader reader = new SimpleItemFilterReader(new ItemStack(Items.PAPER), 2);
        reader.handleLegacyNBT(root);

        assertEquals(Items.IRON_INGOT, reader.getStackInSlot(0).getItem());
        assertEquals(256, reader.getStackInSlot(0).getCount());
        assertTrue(reader.getStackInSlot(1).isEmpty());
    }

    @Test
    void tagIntCountKeepsAirUnknownIdAndNegativeCountsEmpty() {
        SimpleItemFilterReader reader = new SimpleItemFilterReader(new ItemStack(Items.PAPER), 3);
        NBTTagCompound airTag = new NBTTagCompound();
        airTag.setString("id", "minecraft:air");
        airTag.setInteger(SimpleItemFilterReader.COUNT, 200);
        reader.getInventoryNbt().set(0, airTag);

        NBTTagCompound unknownTag = new NBTTagCompound();
        unknownTag.setString("id", "gt_issue12:no_such_item");
        unknownTag.setInteger(SimpleItemFilterReader.COUNT, 200);
        reader.getInventoryNbt().set(1, unknownTag);

        NBTTagCompound negTag = new ItemStack(Items.IRON_INGOT, 1).serializeNBT();
        negTag.setInteger(SimpleItemFilterReader.COUNT, -200);
        reader.getInventoryNbt().set(2, negTag);

        assertTrue(reader.getStackInSlot(0).isEmpty());
        assertTrue(reader.getStackInSlot(1).isEmpty());
        assertTrue(reader.getStackInSlot(2).isEmpty());
    }
}
