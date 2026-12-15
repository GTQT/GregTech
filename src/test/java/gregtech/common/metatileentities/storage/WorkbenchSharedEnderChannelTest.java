package gregtech.common.metatileentities.storage;

import gregtech.api.transfer.item.TransactionalItemStorage;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.api.util.ItemContainerSwitchShim;
import gregtech.api.util.virtualregistry.VirtualContainerRegistry;
import gregtech.common.covers.CoverItemFilter;
import gregtech.common.covers.ItemFilterMode;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.Collections;

import static gregtech.testutil.ItemHandlerTestSupport.filterCover;
import static gregtech.testutil.ItemHandlerTestSupport.wrapWithFilterCover;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchSharedEnderChannelTest {

    private static final String CH_A = "EILink#64A10001";
    private static final String CH_B = "EILink#64A10002";
    private static Capability<IItemHandler> prevCap;

    @BeforeAll static void init() { prevCap = ItemHandlerTestSupport.initItemHandlerCapability(); }
    @AfterAll static void restore() { ItemHandlerTestSupport.restoreItemHandlerCapability(prevCap); }
    @AfterEach void cleanupChannels() { del(CH_A); del(CH_B); }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void complementaryFiltersAuthorizeBothItemsInBothOrders(boolean reversed) {
        var container = open(CH_A);
        var shim1 = new ItemContainerSwitchShim(container);
        var shim2 = new ItemContainerSwitchShim(container);
        assertNotNull(shim1.getInventoryIdentity());
        assertFalse(shim1.getInventoryIdentity() instanceof IItemHandler);
        var iron = wrapWithFilterCover(shim1, ItemFilterMode.FILTER_BOTH, Items.IRON_INGOT);
        var coal = wrapWithFilterCover(shim2, ItemFilterMode.FILTER_BOTH, Items.COAL);
        var view = QuantumWorkbenchInventory.combine(reversed ? Arrays.asList(coal, iron) : Arrays.asList(iron, coal));
        assertEquals(9, view.getSlots());
        assertFalse(view.isSlotModifiable(0) || view.isSlotInsertReversible(0));
        assertTrue(view.hasReturnStorage(0));
        assertTrue(view.insertItem(0, new ItemStack(Items.IRON_INGOT, 2), false).isEmpty());
        assertTrue(view.insertItem(1, new ItemStack(Items.COAL, 3), false).isEmpty());
        assertEquals(1, view.insertItem(2, new ItemStack(Items.DIAMOND), false).getCount());
        view.setStackInSlot(2, new ItemStack(Items.DIAMOND));
        assertTrue(container.getStackInSlot(2).isEmpty());
        container.setStackInSlot(2, new ItemStack(Items.DIAMOND));
        assertEquals(1, view.extractItem(0, 1, false).getCount());
        assertEquals(1, view.extractItem(1, 1, false).getCount());
        assertTrue(view.extractItem(2, 1, false).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void unidirectionalRoutesSupportFullSlotBorrowAndRejectOnRevocation(boolean revokeReturn) {
        var container = open(CH_A);
        container.setStackInSlot(0, new ItemStack(Items.COAL, 64));
        CoverItemFilter ex = filterCover(ItemFilterMode.FILTER_EXTRACT, Items.COAL);
        CoverItemFilter ret = filterCover(ItemFilterMode.FILTER_INSERT, Items.COAL);
        var cap = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
        var storage = TransactionalItemStorage.of(QuantumWorkbenchInventory.combine(Arrays.asList(
                ex.getCapability(cap, new ItemContainerSwitchShim(container)),
                ret.getCapability(cap, new ItemContainerSwitchShim(container)))));
        try (var tx = Transaction.openOuter()) {
            assertTrue(storage.insert(0, storage.extract(0, 1, tx), tx).isEmpty());
            assertTrue(tx.tryCommit());
        }
        try (var tx = Transaction.openOuter()) {
            assertTrue(storage.insert(0, storage.extract(0, 1, tx), tx).isEmpty());
            (revokeReturn ? ret : ex).setFilterMode(
                    revokeReturn ? ItemFilterMode.FILTER_EXTRACT : ItemFilterMode.FILTER_INSERT);
            assertFalse(tx.tryCommit());
        }
        assertEquals(64, container.getStackInSlot(0).getCount());
    }

    @Test
    void midTransactionChannelSwitchRejectsBothExtractAndReturnedBorrow() {
        var chA = open(CH_A);
        var chB = open(CH_B);
        chA.setStackInSlot(0, new ItemStack(Items.IRON_SWORD, 1));
        chA.setStackInSlot(1, new ItemStack(Items.COAL, 2));
        chB.setStackInSlot(0, new ItemStack(Items.IRON_SWORD, 1));
        chB.setStackInSlot(1, new ItemStack(Items.COAL, 2));
        var shim = new ItemContainerSwitchShim(chA);
        var storage = TransactionalItemStorage.of(QuantumWorkbenchInventory.combine(Collections.singletonList(shim)));
        try (var tx = Transaction.openOuter()) {
            assertTrue(storage.insert(0, storage.extract(0, 1, tx), tx).isEmpty());
            shim.changeInventory(chB);
            assertFalse(tx.tryCommit());
        }
        shim.changeInventory(chA);
        try (var tx = Transaction.openOuter()) {
            assertEquals(1, storage.extract(1, 1, tx).getCount());
            shim.changeInventory(chB);
            assertFalse(tx.tryCommit());
        }
        assertEquals(2, chA.getStackInSlot(1).getCount());
        assertEquals(2, chB.getStackInSlot(1).getCount());
    }

    @Test
    void rescanTracksChannelSwitchSplitMergeAndDynamicShimResize() {
        var chA = open(CH_A);
        var chB = open(CH_B);
        chA.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 1));
        chB.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 1));
        var s1 = new ItemContainerSwitchShim(chA);
        var s2 = new ItemContainerSwitchShim(chA);
        var merged = QuantumWorkbenchInventory.combine(Arrays.asList(s1, s2));
        assertEquals(9, merged.getSlots());
        assertTrue(merged.isSlotModifiable(0) && !QuantumWorkbenchInventory.needsRescan(merged));
        s2.changeInventory(chB);
        assertTrue(QuantumWorkbenchInventory.needsRescan(merged));
        var split = QuantumWorkbenchInventory.combine(Arrays.asList(s1, s2));
        assertEquals(18, split.getSlots());
        s2.changeInventory(chA);
        assertTrue(QuantumWorkbenchInventory.needsRescan(split) && split.getStackInSlot(9).isEmpty());
        assertFalse(split.isSlotModifiable(9));
        split.setStackInSlot(9, new ItemStack(Items.DIAMOND));
        assertEquals(Items.IRON_INGOT, chA.getStackInSlot(0).getItem());
        assertEquals(9, QuantumWorkbenchInventory.combine(Arrays.asList(s1, s2)).getSlots());

        var resizable = new ItemStackHandler(9);
        resizable.setStackInSlot(5, new ItemStack(Items.COAL));
        var dynView = QuantumWorkbenchInventory.combine(Collections.singletonList(new ItemContainerSwitchShim(resizable)));
        resizable.setSize(1);
        assertTrue(QuantumWorkbenchInventory.needsRescan(dynView));
        assertTrue(dynView.getStackInSlot(5).isEmpty() && dynView.extractItem(5, 1, false).isEmpty());
        assertFalse(dynView.isSlotModifiable(5));
    }

    @Test
    void coverModeFlipDuringRealCommitRollsBackChannelWithoutDuplication() {
        var chA = open(CH_A);
        chA.setStackInSlot(0, new ItemStack(Items.COAL, 1));
        var source = new ItemStackHandler(1);
        source.setStackInSlot(0, new ItemStack(Items.COAL, 1));
        var safeDest = new ItemStackHandler(1);
        CoverItemFilter cover = filterCover(ItemFilterMode.FILTER_BOTH, Items.COAL);
        var filtered = cover.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, new ItemContainerSwitchShim(chA));
        var failing = new ItemStackHandler(1) {
            @Override public @NotNull ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) {
                if (sim) return ItemStack.EMPTY;
                cover.setFilterMode(ItemFilterMode.FILTER_INSERT);
                return st;
            }
        };
        var sSource = TransactionalItemStorage.of(source);
        var sView = TransactionalItemStorage.of(QuantumWorkbenchInventory.combine(Collections.singletonList(filtered)));
        try (var tx = Transaction.openOuter()) {
            assertTrue(sView.insert(0, sSource.extract(0, 1, tx), tx).isEmpty());
            assertTrue(TransactionalItemStorage.of(safeDest).insert(0, new ItemStack(Items.STICK, 4), tx).isEmpty());
            assertTrue(TransactionalItemStorage.of(failing).insert(0, new ItemStack(Items.APPLE, 1), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertTrue(sView.drainRollbackOverflow().isEmpty() && safeDest.getStackInSlot(0).isEmpty());
        assertEquals(1, source.getStackInSlot(0).getCount());
        assertEquals(1, chA.getStackInSlot(0).getCount());
    }

    @ParameterizedTest
    @ValueSource(strings = { "FILTER_BOTH", "FILTER_INSERT" })
    void filteredEnderEntranceAllowsMultiSlotEmptyInsertsInOneTransaction(ItemFilterMode mode) {
        var chA = open(CH_A);
        var filtered = wrapWithFilterCover(new ItemContainerSwitchShim(chA), mode, Items.COAL);
        var storage = TransactionalItemStorage.of(QuantumWorkbenchInventory.combine(Collections.singletonList(filtered)));
        try (var tx = Transaction.openOuter()) {
            assertTrue(storage.insert(0, new ItemStack(Items.COAL, 1), tx).isEmpty());
            assertTrue(storage.insert(1, new ItemStack(Items.COAL, 1), tx).isEmpty());
            assertEquals(1, storage.insert(2, new ItemStack(Items.DIAMOND, 1), tx).getCount());
            assertTrue(tx.tryCommit());
        }
        assertEquals(1, chA.getStackInSlot(0).getCount());
        assertEquals(1, chA.getStackInSlot(1).getCount());
        assertTrue(chA.getStackInSlot(2).isEmpty());
    }

    private static IItemHandlerModifiable open(String key) { return VirtualContainerRegistry.getContainerCreate(key, null); }
    private static void del(String key) { var m = VirtualContainerRegistry.getContainerMap().get(null); if (m != null && m.containsKey(key)) VirtualContainerRegistry.delContainer(key, null, true); }
}
