package gregtech.common.metatileentities.storage;

import gregtech.api.capability.impl.ItemHandlerDelegate;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.pipenet.longdist.LongDistanceNetwork;
import gregtech.api.transfer.item.TransactionalItemStorage;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.api.util.TaskScheduler;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.pipelike.itempipe.longdistance.LDItemPipeType;
import gregtech.common.pipelike.itempipe.longdistance.MetaTileEntityLDItemEndpoint;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.ItemHandlerTestSupport;
import gregtech.testutil.LongDistanceTestWorld;
import gregtech.testutil.LongDistanceTestWorld.CapTile;
import gregtech.testutil.LongDistanceTestWorld.CapabilityScope;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Collections;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class LongDistanceWorkbenchCommitEdgeTest {

    private static final BlockPos IN_POS = new BlockPos(0, 64, 0), OUT_POS = new BlockPos(31, 64, 0), DST_POS = new BlockPos(32, 64, 0);

    private LongDistanceTestWorld world;
    private CapabilityScope capScope;

    @BeforeEach void setUp() { capScope = new CapabilityScope(); world = new LongDistanceTestWorld(false); }

    @AfterEach void tearDown() {
        LongDistanceNetwork.WorldData.onWorldUnload(world);
        TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
        capScope.close();
    }

    @Test void unmarkedRemappingDelegateCannotBorrowRollbackFromWrongSlot() {
        ItemStackHandler physical = new ItemStackHandler(2), source = new ItemStackHandler(1), later = new ItemStackHandler(1);
        putRemote(new SwappingInsertOnlyDelegate(physical));
        source.setStackInSlot(0, new ItemStack(Items.DIAMOND, 2));
        later.setStackInSlot(0, new ItemStack(Items.COAL, 62));
        TransactionalItemStorage srcS = TransactionalItemStorage.of(source), ldS = combineStorage(wirePair("e1"));
        TransactionalItemStorage laterS = TransactionalItemStorage.of(later);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(2, srcS.extract(0, 2, tx).getCount());
            assertTrue(ldS.insert(0, new ItemStack(Items.DIAMOND, 2), tx).isEmpty());
            assertTrue(laterS.insert(0, new ItemStack(Items.COAL, 2), tx).isEmpty());
            assertTrue(later.insertItem(0, new ItemStack(Items.COAL, 2), false).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertTrue(physical.getStackInSlot(0).isEmpty() && physical.getStackInSlot(1).isEmpty());
        assertEquals(2, source.getStackInSlot(0).getCount());
        assertTrue(srcS.drainRollbackOverflow().isEmpty() && ldS.drainRollbackOverflow().isEmpty());
    }

    @Test void remoteBecomingOpaqueAfterParticipantOrderingRejectsWrite() {
        ItemStackHandler opaqueBacking = new ItemStackHandler(9), source = new ItemStackHandler(1), last = new ItemStackHandler(1);
        IItemHandler opaqueRemote = plainHandler(opaqueBacking, false);
        putRemote(new ItemStackHandler(9));
        source.setStackInSlot(0, new ItemStack(Items.DIAMOND, 2));
        last.setStackInSlot(0, new ItemStack(Items.COAL, 62));
        ItemStackHandler first = new ItemStackHandler(1) {
            @NotNull @Override public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean sim) {
                ItemStack rem = super.insertItem(slot, stack, sim);
                if (!sim) putRemote(opaqueRemote);
                return rem;
            }
        };
        TransactionalItemStorage srcS = TransactionalItemStorage.of(source), firstS = TransactionalItemStorage.of(first);
        TransactionalItemStorage ldS = combineStorage(wirePair("e2")), lastS = TransactionalItemStorage.of(last);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(2, srcS.extract(0, 2, tx).getCount());
            assertTrue(firstS.insert(0, new ItemStack(Items.COAL, 1), tx).isEmpty());
            assertTrue(ldS.insert(0, new ItemStack(Items.DIAMOND, 2), tx).isEmpty());
            assertTrue(lastS.insert(0, new ItemStack(Items.COAL, 2), tx).isEmpty());
            assertTrue(last.insertItem(0, new ItemStack(Items.COAL, 2), false).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertTrue(opaqueBacking.getStackInSlot(0).isEmpty() && first.getStackInSlot(0).isEmpty());
        assertEquals(2, source.getStackInSlot(0).getCount());
        assertTrue(srcS.drainRollbackOverflow().isEmpty() && ldS.drainRollbackOverflow().isEmpty());
    }

    @Test void partialInsertCannotSwitchRollbackTargetBetweenRetries() {
        ItemStackHandler remoteB = new ItemStackHandler(9), source = new ItemStackHandler(1);
        remoteB.setStackInSlot(0, new ItemStack(Items.ENDER_PEARL, 15));
        AtomicBoolean swapArmed = new AtomicBoolean();
        ItemStackHandler remoteA = new ItemStackHandler(9) {
            @NotNull @Override public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean sim) {
                ItemStack rem = super.insertItem(slot, stack, sim);
                if (!sim && slot == 0 && swapArmed.get()) putRemote(remoteB);
                return rem;
            }
        };
        remoteA.setStackInSlot(0, new ItemStack(Items.ENDER_PEARL, 13));
        putRemote(remoteA);
        source.setStackInSlot(0, new ItemStack(Items.ENDER_PEARL, 3));
        TransactionalItemStorage srcS = TransactionalItemStorage.of(source), ldS = combineStorage(wirePair("e3"));
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(3, srcS.extract(0, 3, tx).getCount());
            assertTrue(ldS.insert(0, new ItemStack(Items.ENDER_PEARL, 3), tx).isEmpty());
            remoteA.setStackInSlot(0, new ItemStack(Items.ENDER_PEARL, 15));
            swapArmed.set(true);
            assertFalse(tx.tryCommit());
        }
        assertEquals(15, remoteA.getStackInSlot(0).getCount());
        assertEquals(15, remoteB.getStackInSlot(0).getCount());
        assertEquals(3, source.getStackInSlot(0).getCount());
        assertTrue(srcS.drainRollbackOverflow().isEmpty() && ldS.drainRollbackOverflow().isEmpty());
    }

    @Test void unmarkedDelegateWithStateDependentExtractCannotDuplicateOnRollback() {
        checkStateDependentExtract(0, 0, "e4a"); checkStateDependentExtract(1, 0, "e4b");
        checkStateDependentExtract(2, 0, "e4c"); checkStateDependentExtract(3, 0, "e4d");
    }

    @Test void plainHandlerSlotOneStateDependentExtractCannotDuplicateOnRollback() {
        checkStateDependentExtract(4, 1, "e5");
    }

    private void checkStateDependentExtract(int outerKind, int slot, String prefix) {
        ItemStackHandler remote = new ItemStackHandler(9), source = new ItemStackHandler(1);
        remote.setStackInSlot(slot, new ItemStack(Items.ENDER_PEARL, 14));
        source.setStackInSlot(0, new ItemStack(Items.ENDER_PEARL, 2));
        IItemHandler unmarked = new ItemHandlerDelegate(remote) {
            @NotNull @Override public ItemStack extractItem(int s, int amt, boolean sim) {
                return getStackInSlot(s).getCount() == 16 ? ItemStack.EMPTY : super.extractItem(s, amt, sim);
            }
        };
        IItemHandler target = outerKind == 0 ? unmarked : outerKind == 1 ? new ItemHandlerDelegate(unmarked) :
                outerKind == 2 ? ItemHandlerTestSupport.wrapWithFilterCover(unmarked, ItemFilterMode.FILTER_INSERT, Items.ENDER_PEARL) :
                        outerKind == 3 ? new ItemHandlerList(unmarked) : plainHandler(remote, true);
        putRemote(target);
        TransactionalItemStorage srcS = TransactionalItemStorage.of(source), ldS = combineStorage(wirePair(prefix));
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(2, srcS.extract(0, 2, tx).getCount());
            assertTrue(ldS.insert(slot, new ItemStack(Items.ENDER_PEARL, 2), tx).isEmpty());
            assertTrue(remote.insertItem(slot, new ItemStack(Items.ENDER_PEARL, 1), false).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertEquals(15, remote.getStackInSlot(slot).getCount());
        assertEquals(2, source.getStackInSlot(0).getCount());
        assertTrue(srcS.drainRollbackOverflow().isEmpty() && ldS.drainRollbackOverflow().isEmpty());
    }

    private void putRemote(IItemHandler handler) { world.putTile(DST_POS, new CapTile<>(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, handler), true); }

    private IItemHandler wirePair(String prefix) {
        MetaTileEntityLDItemEndpoint epIn = new MetaTileEntityLDItemEndpoint(new ResourceLocation("gregtech", prefix + "_in"));
        MetaTileEntityLDItemEndpoint epOut = new MetaTileEntityLDItemEndpoint(new ResourceLocation("gregtech", prefix + "_out"));
        world.wirePair(LDItemPipeType.INSTANCE, IN_POS, epIn, OUT_POS, epOut);
        return epIn.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.WEST);
    }

    private static TransactionalItemStorage combineStorage(IItemHandler access) { return TransactionalItemStorage.of(QuantumWorkbenchInventory.combine(Collections.singletonList(access))); }

    private static IItemHandler plainHandler(ItemStackHandler backing, boolean extractBelow16) {
        return new IItemHandler() {
            @Override public int getSlots() { return backing.getSlots(); }
            @NotNull @Override public ItemStack getStackInSlot(int s) { return backing.getStackInSlot(s); }
            @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) { return backing.insertItem(s, st, sim); }
            @NotNull @Override public ItemStack extractItem(int s, int amt, boolean sim) { return extractBelow16 && getStackInSlot(s).getCount() != 16 ? backing.extractItem(s, amt, sim) : ItemStack.EMPTY; }
            @Override public int getSlotLimit(int s) { return backing.getSlotLimit(s); }
        };
    }

    private static final class SwappingInsertOnlyDelegate extends ItemHandlerDelegate {
        SwappingInsertOnlyDelegate(IItemHandler delegate) { super(delegate); }
        @NotNull @Override public ItemStack getStackInSlot(int slot) { return super.getStackInSlot(1 - slot); }
        @NotNull @Override public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean sim) { return super.insertItem(1 - slot, stack, sim); }
        @NotNull @Override public ItemStack extractItem(int slot, int amount, boolean sim) { return ItemStack.EMPTY; }
        @Override public int getSlotLimit(int slot) { return super.getSlotLimit(1 - slot); }
        @Override public boolean isItemValid(int slot, @NotNull ItemStack stack) { return super.isItemValid(1 - slot, stack); }
    }
}
