package gregtech.common.covers.filter;

import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SimpleItemFilterTest {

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
    void whitelistAndBlacklistMatchItemAndTestItemAgree() {
        SimpleItemFilter filter = new SimpleItemFilter(new ItemStack(Items.PAPER));
        filter.setMaxTransferSize(64);
        filter.getFilterReader().setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 12));
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 1);
        ItemStack gold = new ItemStack(Items.GOLD_INGOT, 1);

        assertEquals(IFilter.FilterType.ITEM, filter.getType());
        assertTrue(filter.testItem(iron));
        assertFalse(filter.testItem(gold));
        MatchResult hit = filter.matchItem(iron);
        assertTrue(hit.isMatched());
        assertEquals(0, hit.getFilterIndex());
        assertEquals(12, hit.getItemStack().getCount());
        assertFalse(filter.matchItem(gold).isMatched());

        filter.setBlacklistFilter(true);
        assertFalse(filter.matchItem(iron).isMatched());
        assertTrue(filter.matchItem(gold).isMatched());
        assertFalse(filter.test(iron));
        assertTrue(filter.test(gold));
    }

    @Test
    void ignoreDamageControlsMetadataMatching() {
        SimpleItemFilter filter = new SimpleItemFilter(new ItemStack(Items.PAPER));
        filter.getFilterReader().setStackInSlot(0, new ItemStack(Items.DIAMOND_SWORD, 1, 1));
        ItemStack sameMeta = new ItemStack(Items.DIAMOND_SWORD, 1, 1);
        ItemStack otherMeta = new ItemStack(Items.DIAMOND_SWORD, 1, 4);

        filter.getFilterReader().setIgnoreDamage(true);
        assertTrue(filter.testItem(sameMeta));
        assertTrue(filter.testItem(otherMeta));

        filter.getFilterReader().setIgnoreDamage(false);
        assertTrue(filter.testItem(sameMeta));
        assertFalse(filter.testItem(otherMeta));
        assertFalse(filter.testItem(new ItemStack(Items.COAL)));
    }

    @Test
    void ignoreNbtControlsTagEqualityMatching() {
        SimpleItemFilter filter = new SimpleItemFilter(new ItemStack(Items.PAPER));
        ItemStack tagged = new ItemStack(Items.DIAMOND_SWORD, 1, 0);
        NBTTagCompound tagA = new NBTTagCompound();
        tagA.setInteger("tier", 1);
        tagged.setTagCompound(tagA);
        filter.getFilterReader().setStackInSlot(0, tagged);

        ItemStack differentTag = new ItemStack(Items.DIAMOND_SWORD, 1, 0);
        NBTTagCompound tagB = new NBTTagCompound();
        tagB.setInteger("tier", 2);
        differentTag.setTagCompound(tagB);

        filter.getFilterReader().setIgnoreNBT(true);
        assertTrue(filter.testItem(differentTag));

        filter.getFilterReader().setIgnoreNBT(false);
        assertTrue(filter.testItem(tagged.copy()));
        assertFalse(filter.testItem(differentTag));
    }

    @Test
    void transferLimitCapsToFilterSlotAndTransferSize() {
        SimpleItemFilter filter = new SimpleItemFilter(new ItemStack(Items.PAPER));
        filter.setMaxTransferSize(64);
        filter.getFilterReader().setStackInSlot(2, new ItemStack(Items.IRON_INGOT, 10));

        assertEquals(10, filter.getTransferLimit(2, 32));
        assertEquals(4, filter.getTransferLimit(2, 4));
        assertEquals(10, filter.getTransferLimit(new ItemStack(Items.IRON_INGOT), 32));
        assertEquals(6, filter.getTransferLimit(new ItemStack(Items.IRON_INGOT), 6));
        assertEquals(0, filter.getTransferLimit(new ItemStack(Items.COAL), 32));
        assertEquals(0, filter.getTransferLimit(-1, 32));
    }
}
