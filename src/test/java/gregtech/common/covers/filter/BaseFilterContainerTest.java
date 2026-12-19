package gregtech.common.covers.filter;

import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.api.util.IDirtyNotifiable;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BaseFilterContainerTest {

    private static IModuleManager prevModules;
    private static StandardMetaItem metaItem;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        metaItem = new StandardMetaItem();
        metaItem.setRegistryName(new ResourceLocation("gt_issue12_filter_test", "container_meta"));
        metaItem.addItem(1, "item_filter_a").addComponents(IFilter.factory(SimpleItemFilter::new));
        metaItem.addItem(2, "item_filter_b").addComponents(IFilter.factory(OreDictionaryItemFilter::new));
        ForgeRegistries.ITEMS.register(metaItem);
    }

    @AfterAll
    static void cleanup() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void insertSimulateAndOccupiedSlotPreserveCurrentFilter() {
        AtomicInteger changes = new AtomicInteger();
        BaseFilterContainer container = new TestContainer(changes::incrementAndGet);
        ItemStack first = new ItemStack(metaItem, 1, 1);
        ItemStack second = new ItemStack(metaItem, 1, 2);

        assertEquals(1, container.getSlotLimit(0));
        assertTrue(container.isItemValid(0, first));
        assertFalse(container.isItemValid(0, new ItemStack(Items.COAL)));
        assertTrue(container.insertItem(0, first, true).isEmpty());
        assertFalse(container.hasFilter());

        assertTrue(container.insertItem(0, first, false).isEmpty());
        BaseFilter installed = container.getFilter();
        assertTrue(installed instanceof SimpleItemFilter);

        ItemStack rejected = container.insertItem(0, second, false);
        assertEquals(1, rejected.getCount());
        assertSame(installed, container.getFilter());
        assertTrue(container.getFilterStack().isItemEqual(first));
    }

    @Test
    void extractSimulateKeepsFilterAndRealExtractClearsIt() {
        AtomicInteger dirty = new AtomicInteger();
        BaseFilterContainer container = new TestContainer(dirty::incrementAndGet);
        ItemStack first = new ItemStack(metaItem, 1, 1);

        assertTrue(container.extractItem(0, 1, false).isEmpty());
        container.setFilterStack(first);
        BaseFilter installed = container.getFilter();
        assertNotNull(installed);

        ItemStack simulated = container.extractItem(0, 1, true);
        assertFalse(simulated.isEmpty());
        assertSame(installed, container.getFilter());

        ItemStack extracted = container.extractItem(0, 1, false);
        assertFalse(extracted.isEmpty());
        assertNull(container.getFilter());
        assertFalse(container.hasFilter());
    }

    @Test
    void setFilterHandlesErrorFilterAndCallbacks() {
        AtomicInteger dirty = new AtomicInteger();
        AtomicInteger instanceChanges = new AtomicInteger();
        BaseFilterContainer container = new TestContainer(dirty::incrementAndGet);
        container.setOnFilterInstanceChange(instanceChanges::incrementAndGet);

        container.setFilter(BaseFilter.ERROR_FILTER);
        assertFalse(container.hasFilter());
        assertEquals(1, instanceChanges.get());

        SimpleItemFilter filter = new SimpleItemFilter(new ItemStack(Items.PAPER));
        container.setMaxTransferSize(16);
        container.setFilter(filter);
        assertTrue(container.hasFilter());
        assertEquals(16, filter.getMaxTransferSize());
        container.setBlacklistFilter(true);
        assertTrue(container.isBlacklistFilter());
        assertTrue(dirty.get() >= 1);
    }

    @Test
    void emptyContainerAndTransferSizeClampingBehaveCleanly() {
        AtomicInteger dirty = new AtomicInteger();
        BaseFilterContainer container = new TestContainer(dirty::incrementAndGet);
        ItemStack diamond = new ItemStack(Items.DIAMOND, 4);

        assertTrue(container.test(diamond));
        assertTrue(container.match(diamond).isMatched());
        assertSame(diamond, container.match(diamond).getMatchedObject());
        assertTrue(container.showGlobalTransferLimitSlider());

        container.setMaxTransferSize(0);
        assertEquals(1, container.getMaxTransferSize());
        container.setMaxTransferSize(32);
        container.setTransferSize(50);
        assertEquals(32, container.getTransferSize());
        assertEquals(32, container.getTransferLimit(diamond));
        assertEquals(32, container.getTransferLimit(0));

        container.setBlacklistFilter(false);
        assertEquals(32, container.getTransferLimit(0));
        assertFalse(container.isItemValid(new ItemStack(Items.COAL)));
        assertTrue(container.insertItem(0, new ItemStack(Items.COAL), false).getItem() == Items.COAL);
    }

    @Test
    void setStackInSlotSkipsIdenticalAndHandlesNonGlobalSlider() {
        AtomicInteger instanceChanges = new AtomicInteger();
        BaseFilterContainer container = new TestContainer(instanceChanges::incrementAndGet);
        container.setOnFilterInstanceChange(instanceChanges::incrementAndGet);
        ItemStack first = new ItemStack(metaItem, 1, 1);

        container.setStackInSlot(0, first);
        int afterFirst = instanceChanges.get();
        container.setStackInSlot(0, first.copy());
        assertEquals(afterFirst, instanceChanges.get());

        container.setMaxTransferSize(20);
        container.setTransferSize(5);
        assertFalse(container.showGlobalTransferLimitSlider());
        assertEquals(20, container.getMaxTransferSize());
        assertEquals(20, container.getTransferSize());
        SimpleItemFilter simple = (SimpleItemFilter) container.getFilter();
        assertNotNull(simple);
        simple.getFilterReader().setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 7));
        assertEquals(7, container.getTransferLimit(0));
        assertEquals(7, container.getTransferLimit(new ItemStack(Items.IRON_INGOT)));
    }

    @Test
    void createFilterSlotRespectsAccessGuardAndFilterValidity() {
        AtomicBoolean canEdit = new AtomicBoolean(true);
        BaseFilterContainer container = new TestContainer(() -> {});
        ItemStack valid = new ItemStack(metaItem, 1, 1);
        ItemStack invalid = new ItemStack(Items.COAL);
        container.setFilterStack(valid);

        ModularSlot unrestricted = container.createFilterSlot(null);
        assertTrue(unrestricted.isItemValid(valid) && !unrestricted.isItemValid(invalid));
        assertTrue(unrestricted.canTakeStack(null) && unrestricted.canDragIntoSlot());

        ModularSlot guarded = container.createFilterSlot(canEdit::get);
        assertTrue(guarded.isItemValid(valid) && !guarded.isItemValid(invalid));
        assertTrue(guarded.canTakeStack(null) && guarded.canDragIntoSlot());
        canEdit.set(false);
        assertFalse(guarded.isItemValid(valid) || guarded.canTakeStack(null) || guarded.canDragIntoSlot());
    }

    private static class TestContainer extends BaseFilterContainer {

        TestContainer(IDirtyNotifiable dirtyNotifiable) {
            super(dirtyNotifiable);
        }

        @Override
        protected boolean isItemValid(ItemStack stack) {
            BaseFilter filter = BaseFilter.getFilterFromStack(stack);
            return filter != BaseFilter.ERROR_FILTER && filter.getType() == IFilter.FilterType.ITEM;
        }

        @Override
        protected @NotNull IKey getFilterKey() {
            return IKey.str("test_filter");
        }
    }
}
