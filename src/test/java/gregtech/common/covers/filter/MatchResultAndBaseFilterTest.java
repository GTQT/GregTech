package gregtech.common.covers.filter;

import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.api.util.IDirtyNotifiable;
import gregtech.common.covers.filter.readers.BaseFilterReader;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widget.Widget;
import io.netty.buffer.Unpooled;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MatchResultAndBaseFilterTest {

    private static IModuleManager prevModules;
    private static Fluid water;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        water = RecipeUnitTestFixtures.testFluid("gt_issue12_match_water");
    }

    @AfterAll
    static void cleanup() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void matchResultConstantsAndTypeSafeGettersWork() {
        ItemStack stack = new ItemStack(Items.IRON_INGOT, 3);
        FluidStack fluid = new FluidStack(water, 500);
        MatchResult itemRes = MatchResult.create(true, stack, 4);
        MatchResult fluidRes = MatchResult.create(false, fluid, 2);
        MatchResult strRes = MatchResult.create(true, "other", 1);

        assertFalse(MatchResult.NONE.isMatched());
        assertEquals(-1, MatchResult.NONE.getFilterIndex());
        assertTrue(MatchResult.ANY.isMatched());
        assertSame(stack, itemRes.getItemStack());
        assertSame(stack, itemRes.getMatchedObject());
        assertNull(itemRes.getFluidStack());
        assertEquals(4, itemRes.getFilterIndex());
        assertSame(fluid, fluidRes.getFluidStack());
        assertTrue(fluidRes.getItemStack().isEmpty());
        assertTrue(strRes.getItemStack().isEmpty());
        assertNull(strRes.getFluidStack());
    }

    @Test
    void baseFilterDispatchesMatchTestAndLimitByType() {
        ItemStack stack = new ItemStack(Items.GOLD_INGOT);
        FluidStack fluid = new FluidStack(water, 100);
        BaseFilter error = BaseFilter.ERROR_FILTER;

        assertEquals(IFilter.FilterType.ITEM, error.getType());
        assertTrue(error.getContainerStack().isEmpty());
        assertSame(error, BaseFilter.getFilterFromStack(new ItemStack(Items.PAPER)));
        assertFalse(error.match(stack).isMatched() || error.match(fluid).isMatched() || error.match("x").isMatched());
        assertFalse(error.test(stack) || error.test(fluid) || error.test("x"));
        assertEquals(0, error.getTransferLimit((Object) stack, 16));
        assertEquals(0, error.getTransferLimit((Object) fluid, 16));
        assertEquals(0, error.getTransferLimit("x", 16));
        StandardMetaItem noFactory = new StandardMetaItem();
        noFactory.addItem(1, "no_factory_item");
        assertSame(error, BaseFilter.getFilterFromStack(new ItemStack(noFactory, 1, 1)));
        assertSame(error, BaseFilter.getFilterFromStack(new ItemStack(noFactory, 1, 99)));
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            error.writeInitialSyncData(buf);
            error.readInitialSyncData(buf);
        } finally {
            buf.release();
        }
    }

    @Test
    void baseFilterBlacklistDirtyAndReadFromNbtPropagate() {
        AtomicInteger dirtyCalls = new AtomicInteger();
        IDirtyNotifiable dirty = dirtyCalls::incrementAndGet;
        BaseFilter filter = new StubFilter(new ItemStack(Items.PAPER));
        filter.markDirty();
        assertEquals(0, dirtyCalls.get());

        filter.setDirtyNotifiable(dirty);
        filter.setMaxTransferSize(12);
        assertEquals(12, filter.getMaxTransferSize());
        assertFalse(filter.showGlobalTransferLimitSlider());

        filter.setBlacklistFilter(true);
        assertTrue(filter.isBlacklistFilter());
        assertTrue(filter.showGlobalTransferLimitSlider());
        assertTrue(filter.test("unmatched"));
        assertTrue(dirtyCalls.get() >= 1);

        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean("IsBlacklist", false);
        filter.readFromNBT(tag);
        assertFalse(filter.isBlacklistFilter());
    }

    @Test
    void baseFilterCustomSubclassRoutesItemAndFluidHooks() {
        ItemStack stack = new ItemStack(Items.DIAMOND);
        FluidStack fluid = new FluidStack(water, 250);
        BaseFilter filter = new DiamondWaterFilter(new ItemStack(Items.PAPER));

        assertTrue(filter.test(stack));
        assertTrue(filter.test(fluid));
        assertFalse(filter.test(new ItemStack(Items.COAL)));
        assertEquals(7, filter.getTransferLimit(stack, 64));
        assertEquals(9, filter.getTransferLimit(fluid, 64));
        filter.setBlacklistFilter(true);
        assertFalse(filter.test(stack));
        assertTrue(filter.test(new ItemStack(Items.COAL)));
    }

    private static class DiamondWaterFilter extends StubFilter {

        DiamondWaterFilter(ItemStack stack) { super(stack); }

        @Override public boolean testItem(ItemStack toTest) { return toTest.getItem() == Items.DIAMOND; }
        @Override public boolean testFluid(FluidStack toTest) { return toTest.getFluid() == water; }
        @Override public int getTransferLimit(ItemStack s, int transferSize) { return 7; }
        @Override public int getTransferLimit(FluidStack f, int transferSize) { return 9; }
    }

    private static class StubFilter extends BaseFilter {

        private final BaseFilterReader reader;

        StubFilter(ItemStack stack) { this.reader = new BaseFilterReader(stack, 1); }

        @Override public BaseFilterReader getFilterReader() { return reader; }
        @Override public @NotNull ModularPanel createPopupPanel(PanelSyncManager sm, String name) {
            throw new UnsupportedOperationException();
        }
        @Override public @NotNull ModularPanel createPanel(PanelSyncManager sm) {
            throw new UnsupportedOperationException();
        }
        @Override public @NotNull Widget<?> createWidgets(PanelSyncManager sm) {
            throw new UnsupportedOperationException();
        }
        @Override public FilterType getType() { return FilterType.ITEM; }
    }
}
