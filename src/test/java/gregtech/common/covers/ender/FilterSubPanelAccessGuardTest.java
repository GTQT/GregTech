package gregtech.common.covers.ender;

import gregtech.api.modules.IModuleManager;
import gregtech.api.mui.sync.GTFluidSyncHandler;
import gregtech.api.util.oreglob.OreGlob;
import gregtech.common.covers.filter.OreDictionaryItemFilter;
import gregtech.common.covers.filter.SimpleFluidFilter;
import gregtech.common.covers.filter.SimpleItemFilter;
import gregtech.common.covers.filter.SmartItemFilter;
import gregtech.common.covers.filter.oreglob.impl.OreGlobParser;
import gregtech.common.mui.widget.GTFluidSlot;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.value.sync.BooleanSyncValue;
import com.cleanroommc.modularui.value.sync.EnumSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.PhantomItemSlotSH;
import com.cleanroommc.modularui.value.sync.StringSyncValue;
import com.cleanroommc.modularui.value.sync.SyncHandler;
import com.cleanroommc.modularui.widget.Widget;
import com.cleanroommc.modularui.widgets.CycleButtonWidget;
import com.cleanroommc.modularui.widgets.slot.PhantomItemSlot;
import com.cleanroommc.modularui.widgets.textfield.BaseTextFieldWidget;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FilterSubPanelAccessGuardTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void initHeadless() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        OreGlob.setCompiler((expr, ignoreCase) -> new OreGlobParser(expr, ignoreCase).compile());
    }

    @AfterAll
    static void restoreHeadless() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void simpleItemFilterSubPanelRejectsServerEditsAfterAccessRevoked() throws IOException {
        AtomicBoolean canEdit = new AtomicBoolean(true);
        SimpleItemFilter filter = new SimpleItemFilter(new ItemStack(Items.PAPER));
        List<BooleanSyncValue> toggles = new ArrayList<>();
        List<PhantomItemSlotSH> slots = new ArrayList<>();
        collectWidgets(filter.createWidgets(serverSyncManager(), canEdit::get), toggles, slots, new ArrayList<>(),
                new ArrayList<>());
        assertEquals(3, toggles.size());
        toggles.forEach(t -> t.setBoolValue(true, true, false));
        slots.get(0).getSlot().putStack(new ItemStack(Items.DIAMOND));
        assertTrue(filter.isBlacklistFilter() && filter.getFilterReader().isIgnoreDamage() &&
                filter.getFilterReader().isIgnoreNBT());
        assertEquals(Items.DIAMOND, filter.getFilterReader().getStackInSlot(0).getItem());

        canEdit.set(false);
        toggles.forEach(t -> t.setBoolValue(false, true, false));
        slots.get(0).getSlot().putStack(new ItemStack(Items.COAL));
        sendPhantomItemPacket(slots.get(0), new ItemStack(Items.IRON_INGOT));
        assertTrue(filter.isBlacklistFilter() && filter.getFilterReader().isIgnoreDamage() &&
                filter.getFilterReader().isIgnoreNBT());
        assertEquals(Items.DIAMOND, filter.getFilterReader().getStackInSlot(0).getItem());
        assertFalse(slots.get(0).getSlot().isItemValid(new ItemStack(Items.COAL)));
        assertFalse(slots.get(0).getSlot().canTakeStack(null));
    }

    @Test
    void simpleFluidFilterSubPanelRejectsServerEditsAfterAccessRevoked() {
        AtomicBoolean canEdit = new AtomicBoolean(true);
        SimpleFluidFilter filter = new SimpleFluidFilter(new ItemStack(Items.PAPER));
        List<GTFluidSyncHandler> fluidHandlers = new ArrayList<>();
        List<BooleanSyncValue> toggles = new ArrayList<>();
        collectWidgets(filter.createWidgets(serverSyncManager(), canEdit::get), toggles, new ArrayList<>(),
                fluidHandlers, new ArrayList<>());
        toggles.get(0).setBoolValue(true, true, false);
        assertTrue(filter.isBlacklistFilter());

        canEdit.set(false);
        toggles.get(0).setBoolValue(false, true, false);
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            GTFluidSyncHandler.writeFluidStack(buf, new FluidStack(FluidRegistry.WATER, 1000));
            fluidHandlers.get(0).readOnServer(GTFluidSyncHandler.TRY_CLICK_CONTAINER, buf);
        } finally {
            buf.release();
        }
        assertTrue(filter.isBlacklistFilter());
        assertNull(filter.getFilterReader().getFluidStack(0));
    }

    @Test
    @SuppressWarnings("unchecked")
    void smartItemFilterSubPanelRejectsServerEditsAfterAccessRevoked() {
        PanelSyncManager psm = serverSyncManager();
        AtomicBoolean canEdit = new AtomicBoolean(true);
        SmartItemFilter smart = new SmartItemFilter(new ItemStack(Items.PAPER));
        List<BooleanSyncValue> toggles = new ArrayList<>();
        collectWidgets(smart.createWidgets(psm, canEdit::get), toggles, new ArrayList<>(),
                new ArrayList<>(), new ArrayList<>());
        ArgumentCaptor<SyncHandler> modeCap = ArgumentCaptor.forClass(SyncHandler.class);
        verify(psm).syncValue(eq("filter_mode"), modeCap.capture());
        EnumSyncValue<SmartItemFilter.SmartFilteringMode> modeVal =
                (EnumSyncValue<SmartItemFilter.SmartFilteringMode>) modeCap.getValue();
        modeVal.setValue(SmartItemFilter.SmartFilteringMode.CENTRIFUGE, true, false);
        toggles.get(0).setBoolValue(true, true, false);
        assertEquals(SmartItemFilter.SmartFilteringMode.CENTRIFUGE, smart.getFilteringMode());
        assertTrue(smart.isBlacklistFilter());

        canEdit.set(false);
        modeVal.setValue(SmartItemFilter.SmartFilteringMode.SIFTER, true, false);
        toggles.get(0).setBoolValue(false, true, false);
        assertEquals(SmartItemFilter.SmartFilteringMode.CENTRIFUGE, smart.getFilteringMode());
        assertTrue(smart.isBlacklistFilter());
    }

    @Test
    void oreDictFilterSubPanelRejectsServerEditsAfterAccessRevoked() {
        AtomicBoolean canEdit = new AtomicBoolean(true);
        OreDictionaryItemFilter ore = new OreDictionaryItemFilter(new ItemStack(Items.PAPER));
        List<BooleanSyncValue> toggles = new ArrayList<>();
        List<StringSyncValue> exprValues = new ArrayList<>();
        collectWidgets(ore.createWidgets(serverSyncManager(), canEdit::get), toggles, new ArrayList<>(),
                new ArrayList<>(), exprValues);
        assertEquals(3, toggles.size());
        assertEquals(1, exprValues.size());
        exprValues.get(0).setStringValue("plate*", true, false);
        toggles.forEach(t -> t.setBoolValue(!t.getBoolValue(), true, false));
        assertEquals("plate*", ore.getFilterReader().getExpression());
        assertTrue(ore.isBlacklistFilter() && !ore.getFilterReader().isCaseSensitive() &&
                !ore.getFilterReader().shouldMatchAll());

        canEdit.set(false);
        exprValues.get(0).setStringValue("ingot*", true, false);
        toggles.forEach(t -> t.setBoolValue(!t.getBoolValue(), true, false));
        assertEquals("plate*", ore.getFilterReader().getExpression());
        assertTrue(ore.isBlacklistFilter() && !ore.getFilterReader().isCaseSensitive() &&
                !ore.getFilterReader().shouldMatchAll());
    }

    private static PanelSyncManager serverSyncManager() {
        PanelSyncManager psm = mock(PanelSyncManager.class);
        when(psm.isClient()).thenReturn(false);
        return psm;
    }

    private static void sendPhantomItemPacket(PhantomItemSlotSH handler, ItemStack stack) throws IOException {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            buf.writeItemStack(stack);
            handler.readOnServer(PhantomItemSlotSH.SYNC_ITEM_SIMPLE, buf);
        } finally {
            buf.release();
        }
    }

    private static void collectWidgets(IWidget w, List<BooleanSyncValue> bools, List<PhantomItemSlotSH> slots,
                                       List<GTFluidSyncHandler> fluids, List<StringSyncValue> strings) {
        if (w instanceof CycleButtonWidget cb) {
            Object v = cb.isSynced() ? cb.getSyncHandler() : cb.getValue();
            if (v instanceof BooleanSyncValue bv) bools.add(bv);
        }
        if (w instanceof PhantomItemSlot ps) slots.add(ps.getSyncHandler());
        if (w instanceof GTFluidSlot fs && fs.getSyncHandler() instanceof GTFluidSyncHandler fh) fluids.add(fh);
        if (w instanceof BaseTextFieldWidget<?> tf) {
            Object v = tf.isSynced() ? tf.getSyncHandler() : tf.getValue();
            if (v instanceof StringSyncValue sv) strings.add(sv);
        }
        if (w instanceof Widget<?> widget && widget.hasChildren()) {
            for (IWidget child : widget.getChildren()) {
                collectWidgets(child, bools, slots, fluids, strings);
            }
        }
    }
}
