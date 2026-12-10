package gregtech.api.transfer.item;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.impl.ItemHandlerDelegate;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.metatileentity.registry.MTEManager;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.api.util.virtualregistry.VirtualChest;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumChest;
import gregtech.testutil.ItemHandlerTestSupport;
import gregtech.testutil.ItemHandlerTestSupport.OversizedChestStub;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReversibleNonModifiableStorageTest {

    private static Capability<IItemHandler> prevCap;
    private static MTEManager prevMteManager;

    @BeforeAll
    static void bootstrap() {
        prevCap = ItemHandlerTestSupport.initItemHandlerCapability();
        prevMteManager = GregTechAPI.mteManager;
        if (GregTechAPI.mteManager == null) {
            GregTechAPI.mteManager = MTEManager.getInstance();
        }
    }

    @AfterAll
    static void tearDown() {
        GregTechAPI.mteManager = prevMteManager;
        ItemHandlerTestSupport.restoreItemHandlerCapability(prevCap);
    }

    @Test
    void twoNonVoidingQuantumChestsCommitAndRollBackCleanly() {
        MetaTileEntityQuantumChest chestA = quantumChest("qc_a", 1000L, false);
        MetaTileEntityQuantumChest chestB = quantumChest("qc_b", 1000L, false);
        IItemHandler failingThird = failingOnRealInsert();
        TransactionalItemStorage storage = TransactionalItemStorage.of(
                new ItemHandlerList(chestA.getCombinedInventory(), chestB.getCombinedInventory(), failingThird));

        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(storage.insert(1, new ItemStack(Items.BUCKET, 1), tx).isEmpty());
            assertTrue(storage.insert(3, new ItemStack(Items.GLASS_BOTTLE, 1), tx).isEmpty());
            assertTrue(tx.tryCommit());
        }
        assertEquals(1, chestA.getCombinedInventory().getStackInSlot(1).getCount());
        assertEquals(1, chestB.getCombinedInventory().getStackInSlot(1).getCount());

        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(storage.insert(1, new ItemStack(Items.BUCKET, 1), tx).isEmpty());
            assertTrue(storage.insert(3, new ItemStack(Items.GLASS_BOTTLE, 1), tx).isEmpty());
            assertTrue(storage.insert(4, new ItemStack(Items.COAL, 1), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertEquals(1, chestA.getCombinedInventory().getStackInSlot(1).getCount());
        assertEquals(1, chestB.getCombinedInventory().getStackInSlot(1).getCount());
    }

    @Test
    void voidingQuantumChestsStayOpaqueAndFailFastWhenMultipleWouldWrite() {
        MetaTileEntityQuantumChest voidA = quantumChest("qc_void_a", 10L, true);
        MetaTileEntityQuantumChest voidB = quantumChest("qc_void_b", 10L, true);
        TransactionalItemStorage storage = TransactionalItemStorage.of(
                new ItemHandlerList(voidA.getCombinedInventory(), voidB.getCombinedInventory()));

        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(storage.insert(1, new ItemStack(Items.DIAMOND, 2), tx).isEmpty());
            assertTrue(storage.insert(3, new ItemStack(Items.GOLD_INGOT, 2), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertTrue(voidA.getCombinedInventory().getStackInSlot(1).isEmpty());
        assertTrue(voidB.getCombinedInventory().getStackInSlot(1).isEmpty());
    }

    @Test
    void virtualChestCommitsMultipleSlotsAndRollsBackThroughFilterCover() {
        VirtualChest chest = new VirtualChest(9);
        TransactionalItemStorage storage = TransactionalItemStorage.of(chest);
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(storage.insert(0, new ItemStack(Items.DIAMOND, 1), tx).isEmpty());
            assertTrue(storage.insert(1, new ItemStack(Items.GOLD_INGOT, 1), tx).isEmpty());
            assertTrue(tx.tryCommit());
        }
        assertEquals(1, chest.getStackInSlot(0).getCount());
        assertEquals(1, chest.getStackInSlot(1).getCount());

        IItemHandler filtered = ItemHandlerTestSupport.wrapWithFilterCover(
                chest, ItemFilterMode.FILTER_INSERT, Items.DIAMOND);
        TransactionalItemStorage rollbackStorage = TransactionalItemStorage.of(
                new ItemHandlerList(filtered, failingOnRealInsert()));
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(rollbackStorage.insert(0, new ItemStack(Items.DIAMOND, 3), tx).isEmpty());
            assertTrue(rollbackStorage.insert(9, new ItemStack(Items.COAL, 1), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertEquals(1, chest.getStackInSlot(0).getCount());
    }

    @Test
    void occupiedExtractReversibleNonModifiableHandlersCommitWhileEmptyOnesStayOpaque() {
        OversizedChestStub occupiedA = new OversizedChestStub(Items.DIAMOND, 10);
        OversizedChestStub occupiedB = new OversizedChestStub(Items.GOLD_INGOT, 5);
        TransactionalItemStorage occupiedStorage = TransactionalItemStorage.of(
                new ItemHandlerList(occupiedA, occupiedB));

        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(occupiedStorage.insert(0, new ItemStack(Items.DIAMOND, 4), tx).isEmpty());
            assertTrue(occupiedStorage.insert(1, new ItemStack(Items.GOLD_INGOT, 3), tx).isEmpty());
            assertTrue(tx.tryCommit());
        }
        assertEquals(14, occupiedA.count);
        assertEquals(8, occupiedB.count);

        OversizedChestStub emptyA = new OversizedChestStub(Items.DIAMOND, 0);
        OversizedChestStub emptyB = new OversizedChestStub(Items.GOLD_INGOT, 0);
        TransactionalItemStorage emptyStorage = TransactionalItemStorage.of(
                new ItemHandlerList(emptyA, emptyB));
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(emptyStorage.insert(0, new ItemStack(Items.DIAMOND, 2), tx).isEmpty());
            assertTrue(emptyStorage.insert(1, new ItemStack(Items.GOLD_INGOT, 2), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertEquals(0, emptyA.count);
        assertEquals(0, emptyB.count);
    }

    private static MetaTileEntityQuantumChest quantumChest(String name, long capacity, boolean voiding) {
        MetaTileEntityQuantumChest chest = new MetaTileEntityQuantumChest(
                new ResourceLocation("gregtech", name), 1, capacity);
        if (voiding) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setBoolean("IsVoiding", true);
            chest.readFromNBT(tag);
        }
        return chest;
    }

    private static IItemHandler failingOnRealInsert() {
        return new ItemHandlerDelegate(new ItemStackHandler(1)) {
            @NotNull @Override public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                return simulate ? ItemStack.EMPTY : stack;
            }
        };
    }
}
