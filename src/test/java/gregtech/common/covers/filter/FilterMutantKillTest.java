package gregtech.common.covers.filter;

import gregtech.api.modules.IModuleManager;
import gregtech.api.util.IDirtyNotifiable;
import gregtech.common.covers.filter.readers.OreDictFilterReader;
import gregtech.common.covers.filter.readers.SimpleItemFilterReader;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.value.BoolValue;
import com.cleanroommc.modularui.value.sync.BooleanSyncValue;
import com.cleanroommc.modularui.value.sync.EnumSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.PhantomItemSlotSH;
import com.cleanroommc.modularui.widget.Widget;
import com.cleanroommc.modularui.widgets.CycleButtonWidget;
import com.cleanroommc.modularui.widgets.slot.PhantomItemSlot;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FilterMutantKillTest {

    private static IModuleManager prevModules;
    private static Fluid water;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        water = RecipeUnitTestFixtures.testFluid("gt_unit_filter_kill_water");
    }

    @AfterAll
    static void cleanup() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void baseFilterDispatchesFluidTransferLimitAndMarksDirtyOnReadFromNbt() {
        AtomicInteger dirty = new AtomicInteger();
        SimpleFluidFilter filter = new SimpleFluidFilter(new ItemStack(Items.PAPER)) {
            @Override public int getTransferLimit(FluidStack stack, int transferSize) { return 7; }
        };
        filter.setDirtyNotifiable(dirty::incrementAndGet);
        assertEquals(7, filter.getTransferLimit((Object) new FluidStack(water, 100), 10));
        filter.readFromNBT(new NBTTagCompound());
        assertTrue(dirty.get() >= 1);
    }

    @Test
    void simpleItemFilterWidgetTogglesFlipFlagsAndServerGuardBlocksPacket() throws IOException {
        SimpleItemFilter filter = new SimpleItemFilter(new ItemStack(Items.PAPER));
        PanelSyncManager psm = mock(PanelSyncManager.class);
        when(psm.isClient()).thenReturn(false);
        List<BooleanSyncValue> bools = new ArrayList<>();
        collect(filter.createWidgets(psm, () -> true), bools, new ArrayList<>());
        for (BooleanSyncValue bv : bools) bv.setBoolValue(false, true, false);
        assertFalse(filter.getFilterReader().isIgnoreDamage());
        assertFalse(filter.getFilterReader().isIgnoreNBT());

        List<PhantomItemSlotSH> deniedSlots = new ArrayList<>();
        collect(filter.createWidgets(psm, () -> false), new ArrayList<>(), deniedSlots);
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            buf.writeItemStack(new ItemStack(Items.IRON_INGOT));
            deniedSlots.get(0).readOnServer(PhantomItemSlotSH.SYNC_ITEM_SIMPLE, buf);
        } finally {
            buf.release();
        }
        assertTrue(filter.getFilterReader().getStackInSlot(0).isEmpty());
    }

    @Test
    void smartItemFilterBoolValueAndModeNameWork() {
        SmartItemFilter smart = new SmartItemFilter(new ItemStack(Items.PAPER));
        EnumSyncValue<SmartItemFilter.SmartFilteringMode> sync = new EnumSyncValue<>(
                SmartItemFilter.SmartFilteringMode.class, () -> SmartItemFilter.SmartFilteringMode.ELECTROLYZER,
                m -> {});
        BoolValue.Dynamic dyn = smart.boolValueOf(sync, SmartItemFilter.SmartFilteringMode.ELECTROLYZER);
        assertNotNull(dyn);
        assertTrue(dyn.getBoolValue());
        assertFalse(smart.boolValueOf(sync, SmartItemFilter.SmartFilteringMode.CENTRIFUGE).getBoolValue());
        assertEquals("cover.smart_item_filter.filtering_mode.centrifuge",
                SmartItemFilter.SmartFilteringMode.CENTRIFUGE.getName());
    }

    @Test
    void oreDictFilterReaderDeserializesSuperAndLegacyFlags() {
        IDirtyNotifiable noop = () -> {};
        OreDictFilterReader reader = new OreDictFilterReader(new ItemStack(Items.PAPER));
        reader.setDirtyNotifiable(noop);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean("IsBlacklist", true);
        reader.deserializeNBT(tag);
        assertTrue(reader.isBlacklistFilter());

        NBTTagCompound legacy = new NBTTagCompound();
        legacy.setBoolean("IsBlacklist", false);
        NBTTagCompound inner = new NBTTagCompound();
        inner.setBoolean("caseSensitive", false);
        inner.setBoolean("matchAll", false);
        legacy.setTag("Filter", inner);
        OreDictFilterReader legacyReader = new OreDictFilterReader(new ItemStack(Items.PAPER));
        legacyReader.setBlacklistFilter(true);
        legacyReader.handleLegacyNBT(legacy);
        assertFalse(legacyReader.isBlacklistFilter());
        assertFalse(legacyReader.isCaseSensitive());
        assertFalse(legacyReader.shouldMatchAll());
    }

    @Test
    void simpleItemFilterReaderPartialInsertRespectsExistingCountAndLimit() {
        SimpleItemFilterReader itemReader = new SimpleItemFilterReader(new ItemStack(Items.PAPER), 1);
        itemReader.setMaxTransferRate(5);
        itemReader.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));
        assertEquals(0, itemReader.insertItem(0, new ItemStack(Items.IRON_INGOT, 2), false).getCount());
        assertEquals(4, itemReader.getStackInSlot(0).getCount());
        assertEquals(2, itemReader.insertItem(0, new ItemStack(Items.IRON_INGOT, 3), false).getCount());
        assertEquals(5, itemReader.getStackInSlot(0).getCount());
    }

    private static void collect(IWidget w, List<BooleanSyncValue> bools, List<PhantomItemSlotSH> phantoms) {
        if (w instanceof CycleButtonWidget cb) {
            Object v = cb.isSynced() ? cb.getSyncHandler() : cb.getValue();
            if (v instanceof BooleanSyncValue bv) bools.add(bv);
        }
        if (w instanceof PhantomItemSlot ps) phantoms.add(ps.getSyncHandler());
        if (w instanceof Widget<?> widget && widget.hasChildren()) {
            for (IWidget child : widget.getChildren()) collect(child, bools, phantoms);
        }
    }
}
