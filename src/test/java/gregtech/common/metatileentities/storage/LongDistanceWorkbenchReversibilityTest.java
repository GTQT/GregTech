package gregtech.common.metatileentities.storage;

import gregtech.api.capability.impl.ItemHandlerDelegate;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.pipenet.longdist.LongDistanceNetwork;
import gregtech.api.transfer.item.TransactionalItemStorage;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.api.util.TaskScheduler;
import gregtech.common.covers.CoverItemVoiding;
import gregtech.common.pipelike.itempipe.longdistance.LDItemPipeType;
import gregtech.common.pipelike.itempipe.longdistance.MetaTileEntityLDItemEndpoint;
import gregtech.testutil.HeadlessMteTestExtension;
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
import org.mockito.Mockito;

import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class LongDistanceWorkbenchReversibilityTest {

    private static final BlockPos IN_1 = new BlockPos(0, 64, 0), OUT_1 = new BlockPos(31, 64, 0), DST_1 = new BlockPos(32, 64, 0);

    private LongDistanceTestWorld world;
    private CapabilityScope capScope;

    @BeforeEach void setUp() { capScope = new CapabilityScope(); world = new LongDistanceTestWorld(false); }

    @AfterEach void tearDown() {
        LongDistanceNetwork.WorldData.onWorldUnload(world);
        TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
        capScope.close();
    }

    @Test void depthSixteenAcceptedAndDepthSeventeenExcludedFailClosed() {
        ItemStackHandler buffer = new ItemStackHandler(9);
        putRemote(DST_1, buffer);
        IItemHandler view16 = QuantumWorkbenchInventory.combine(Collections.singletonList(wrapDelegates(wirePair(IN_1, OUT_1, "r1a"), 16)));
        assertEquals(9, view16.getSlots());
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(TransactionalItemStorage.of(view16).insert(0, new ItemStack(Items.STICK, 2), tx).isEmpty() && tx.tryCommit());
        }
        assertEquals(2, buffer.getStackInSlot(0).getCount());
        putRemote(DST_1, voidingHandler());
        assertEquals(0, QuantumWorkbenchInventory.combine(Collections.singletonList(new OpaqueSlotFilter(wrapDelegates(wirePair(IN_1, OUT_1, "r1b"), 16)))).getSlots());
    }

    @Test void multiSlotReversibleRemoteBufferAndTwoHopChainSucceed() {
        ItemStackHandler remote = new ItemStackHandler(9), hopRemote = new ItemStackHandler(9);
        putRemote(DST_1, remote);
        TransactionalItemStorage s1 = combineStorage(wirePair(IN_1, OUT_1, "r2a"));
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(s1.insert(0, new ItemStack(Items.STICK, 1), tx).isEmpty() && s1.insert(1, new ItemStack(Items.STICK, 3), tx).isEmpty() && tx.tryCommit());
        }
        assertTrue(remote.getStackInSlot(0).getCount() == 1 && remote.getStackInSlot(1).getCount() == 3);
        putRemote(new BlockPos(65, 64, 0), hopRemote);
        putRemote(DST_1, wirePair(new BlockPos(33, 64, 0), new BlockPos(64, 64, 0), "r2c"));
        TransactionalItemStorage s2 = combineStorage(wirePair(IN_1, OUT_1, "r2b"));
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(s2.insert(0, new ItemStack(Items.BUCKET, 1), tx).isEmpty() && s2.insert(1, new ItemStack(Items.DIAMOND, 2), tx).isEmpty() && tx.tryCommit());
        }
        assertTrue(hopRemote.getStackInSlot(0).getItem() == Items.BUCKET && hopRemote.getStackInSlot(1).getCount() == 2);
    }

    @Test
    void laterParticipantFailureRollsBackBothRemoteSlotsCleanly() {
        AtomicInteger writes = new AtomicInteger();
        ItemStackHandler remote = new ItemStackHandler(9) {
            @NotNull @Override public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean sim) {
                if (!sim) writes.incrementAndGet();
                return super.insertItem(slot, stack, sim);
            }
        };
        putRemote(DST_1, remote);
        ItemStackHandler source = new ItemStackHandler(1), later = new ItemStackHandler(1);
        source.setStackInSlot(0, new ItemStack(Items.STICK, 4));
        later.setStackInSlot(0, new ItemStack(Items.COAL, 62));
        TransactionalItemStorage srcS = TransactionalItemStorage.of(source), ldS = combineStorage(wirePair(IN_1, OUT_1, "r3"));
        TransactionalItemStorage laterS = TransactionalItemStorage.of(later);
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(4, srcS.extract(0, 4, tx).getCount());
            assertTrue(ldS.insert(0, new ItemStack(Items.STICK, 1), tx).isEmpty());
            assertTrue(ldS.insert(1, new ItemStack(Items.STICK, 3), tx).isEmpty());
            assertTrue(laterS.insert(0, new ItemStack(Items.COAL, 2), tx).isEmpty());
            assertTrue(later.insertItem(0, new ItemStack(Items.COAL, 2), false).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertEquals(2, writes.get());
        assertTrue(remote.getStackInSlot(0).isEmpty() && remote.getStackInSlot(1).isEmpty());
        assertEquals(4, source.getStackInSlot(0).getCount());
        assertTrue(srcS.drainRollbackOverflow().isEmpty() && ldS.drainRollbackOverflow().isEmpty());
    }

    @Test
    void sixteenStackablePreCommitContentionRollsBackPartialInsertCleanly() {
        ItemStackHandler remote = new ItemStackHandler(9), source = new ItemStackHandler(1);
        remote.setStackInSlot(0, new ItemStack(Items.ENDER_PEARL, 14));
        source.setStackInSlot(0, new ItemStack(Items.ENDER_PEARL, 2));
        putRemote(DST_1, remote);
        TransactionalItemStorage srcS = TransactionalItemStorage.of(source), ldS = combineStorage(wirePair(IN_1, OUT_1, "r4"));
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(2, srcS.extract(0, 2, tx).getCount());
            assertTrue(ldS.insert(0, new ItemStack(Items.ENDER_PEARL, 2), tx).isEmpty());
            assertTrue(remote.insertItem(0, new ItemStack(Items.ENDER_PEARL, 1), false).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertEquals(15, remote.getStackInSlot(0).getCount());
        assertEquals(2, source.getStackInSlot(0).getCount());
        assertTrue(srcS.drainRollbackOverflow().isEmpty() && ldS.drainRollbackOverflow().isEmpty());
    }

    @Test
    void nonReversibleRemoteHandlerStillEnforcesSingleOpaqueWriteRules() {
        ItemStackHandler backing = new ItemStackHandler(9), source = new ItemStackHandler(1), revDest = new ItemStackHandler(1);
        source.setStackInSlot(0, new ItemStack(Items.DIAMOND, 2));
        revDest.setStackInSlot(0, new ItemStack(Items.COAL, 62));
        putRemote(DST_1, insertOnly(backing));
        TransactionalItemStorage ldS = combineStorage(wirePair(IN_1, OUT_1, "r5")), srcS = TransactionalItemStorage.of(source), revS = TransactionalItemStorage.of(revDest);
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(ldS.insert(0, new ItemStack(Items.STICK, 2), tx).isEmpty() && tx.tryCommit());
        }
        assertEquals(2, backing.getStackInSlot(0).getCount());
        try (Transaction tx = Transaction.openOuter()) {
            assertTrue(ldS.insert(0, new ItemStack(Items.STICK, 1), tx).isEmpty() && ldS.insert(1, new ItemStack(Items.STICK, 1), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertTrue(backing.getStackInSlot(0).getCount() == 2 && backing.getStackInSlot(1).isEmpty());
        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(1, srcS.extract(0, 1, tx).getCount());
            assertTrue(ldS.insert(2, new ItemStack(Items.DIAMOND, 1), tx).isEmpty() && revS.insert(0, new ItemStack(Items.COAL, 2), tx).isEmpty());
            assertTrue(revDest.insertItem(0, new ItemStack(Items.COAL, 2), false).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertTrue(backing.getStackInSlot(2).isEmpty() && source.getStackInSlot(0).getCount() == 2);
    }

    private void putRemote(BlockPos pos, IItemHandler handler) { world.putTile(pos, new CapTile<>(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, handler), true); }

    private IItemHandler wirePair(BlockPos in, BlockPos out, String prefix) {
        MetaTileEntityLDItemEndpoint epIn = new MetaTileEntityLDItemEndpoint(new ResourceLocation("gregtech", prefix + "_in"));
        MetaTileEntityLDItemEndpoint epOut = new MetaTileEntityLDItemEndpoint(new ResourceLocation("gregtech", prefix + "_out"));
        world.wirePair(LDItemPipeType.INSTANCE, in, epIn, out, epOut);
        return epIn.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.WEST);
    }

    private static TransactionalItemStorage combineStorage(IItemHandler access) { return TransactionalItemStorage.of(QuantumWorkbenchInventory.combine(Collections.singletonList(access))); }
    private static IItemHandler wrapDelegates(IItemHandler inner, int layers) { for (int i = 0; i < layers; i++) inner = new ItemHandlerDelegate(inner); return inner; }

    private static IItemHandler voidingHandler() {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_ld_rev_void"), (d, v, s) -> null, ItemStack.EMPTY);
        return new CoverItemVoiding(def, Mockito.mock(CoverableView.class), EnumFacing.NORTH)
                .getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, new ItemStackHandler(9));
    }

    private static IItemHandler insertOnly(ItemStackHandler b) {
        return new IItemHandler() {
            @Override public int getSlots() { return b.getSlots(); }
            @NotNull @Override public ItemStack getStackInSlot(int s) { return b.getStackInSlot(s); }
            @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) { return b.insertItem(s, st, sim); }
            @NotNull @Override public ItemStack extractItem(int s, int amt, boolean sim) { return ItemStack.EMPTY; }
            @Override public int getSlotLimit(int s) { return b.getSlotLimit(s); }
        };
    }

    private static final class OpaqueSlotFilter extends ItemHandlerDelegate implements ItemHandlerDelegate.SlotPreservingFilter {
        OpaqueSlotFilter(IItemHandler delegate) { super(delegate); }
    }
}
