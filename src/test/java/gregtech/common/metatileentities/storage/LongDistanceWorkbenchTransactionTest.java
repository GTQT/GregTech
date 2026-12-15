package gregtech.common.metatileentities.storage;

import gregtech.api.pipenet.longdist.LongDistanceNetwork;
import gregtech.api.transfer.item.TransactionalItemStorage;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.api.util.TaskScheduler;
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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class LongDistanceWorkbenchTransactionTest {

    private static final BlockPos IN_POS = new BlockPos(0, 64, 0);
    private static final BlockPos OUT_POS = new BlockPos(31, 64, 0);
    private static final BlockPos DST_POS = new BlockPos(32, 64, 0);

    private LongDistanceTestWorld world;
    private CapabilityScope capScope;

    @BeforeEach
    void setUp() {
        capScope = new CapabilityScope();
        world = new LongDistanceTestWorld(false);
    }

    @AfterEach
    void tearDown() {
        LongDistanceNetwork.WorldData.onWorldUnload(world);
        TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
        capScope.close();
    }

    @Test
    void slotZeroPreCommitContentionDoesNotLeakPartialInsert() {
        ItemStackHandler source = new ItemStackHandler(1);
        source.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));
        ItemStackHandler remote = new ItemStackHandler(9);
        remote.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 62));
        world.putTile(DST_POS, new CapTile<>(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, remote), true);

        TransactionalItemStorage srcStorage = TransactionalItemStorage.of(source);
        TransactionalItemStorage ldStorage = TransactionalItemStorage.of(
                QuantumWorkbenchInventory.combine(Collections.singletonList(wirePair("t1")[0].getCapability(
                        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.WEST))));

        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(2, srcStorage.extract(0, 2, tx).getCount());
            assertTrue(ldStorage.insert(0, new ItemStack(Items.IRON_INGOT, 2), tx).isEmpty());
            assertTrue(remote.insertItem(0, new ItemStack(Items.IRON_INGOT, 1), false).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertEquals(63, remote.getStackInSlot(0).getCount());
        assertEquals(2, source.getStackInSlot(0).getCount());
        assertTrue(srcStorage.drainRollbackOverflow().isEmpty());
        assertTrue(ldStorage.drainRollbackOverflow().isEmpty());
    }

    @Test
    void earlierReversibleParticipantFailureLeavesLongDistanceTargetUntouched() {
        ItemStackHandler source = new ItemStackHandler(1);
        source.setStackInSlot(0, new ItemStack(Items.DIAMOND, 2));
        ItemStackHandler remote = new ItemStackHandler(9);
        ItemStackHandler reversibleDest = new ItemStackHandler(1);
        reversibleDest.setStackInSlot(0, new ItemStack(Items.COAL, 62));
        world.putTile(DST_POS, new CapTile<>(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, remote), true);

        TransactionalItemStorage srcStorage = TransactionalItemStorage.of(source);
        TransactionalItemStorage ldStorage = TransactionalItemStorage.of(
                QuantumWorkbenchInventory.combine(Collections.singletonList(wirePair("t2")[0].getCapability(
                        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.WEST))));
        TransactionalItemStorage destStorage = TransactionalItemStorage.of(reversibleDest);

        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(2, srcStorage.extract(0, 2, tx).getCount());
            assertTrue(ldStorage.insert(0, new ItemStack(Items.DIAMOND, 2), tx).isEmpty());
            assertTrue(destStorage.insert(0, new ItemStack(Items.COAL, 2), tx).isEmpty());
            assertTrue(reversibleDest.insertItem(0, new ItemStack(Items.COAL, 2), false).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertTrue(remote.getStackInSlot(0).isEmpty());
        assertEquals(2, source.getStackInSlot(0).getCount());
        assertEquals(64, reversibleDest.getStackInSlot(0).getCount());
    }

    @Test
    void disconnectingLongDistanceLinkBeforeCommitFailsCleanlyWithoutLossOrDuplication() {
        ItemStackHandler source = new ItemStackHandler(1);
        source.setStackInSlot(0, new ItemStack(Items.STICK, 4));
        ItemStackHandler remote = new ItemStackHandler(9);
        world.putTile(DST_POS, new CapTile<>(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, remote), true);

        MetaTileEntityLDItemEndpoint[] pair = wirePair("t3");
        TransactionalItemStorage srcStorage = TransactionalItemStorage.of(source);
        TransactionalItemStorage ldStorage = TransactionalItemStorage.of(
                QuantumWorkbenchInventory.combine(Collections.singletonList(pair[0].getCapability(
                        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.WEST))));

        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(4, srcStorage.extract(0, 4, tx).getCount());
            assertTrue(ldStorage.insert(0, new ItemStack(Items.STICK, 4), tx).isEmpty());
            pair[1].onUnload();
            assertFalse(tx.tryCommit());
        }
        assertEquals(4, source.getStackInSlot(0).getCount());
        assertTrue(remote.getStackInSlot(0).isEmpty());
        assertTrue(srcStorage.drainRollbackOverflow().isEmpty());
        assertTrue(ldStorage.drainRollbackOverflow().isEmpty());
    }

    @Test
    void quantumChestVoidingBehindLongDistanceRejectsOverflowAndPreservesDirectVoid() {
        MetaTileEntityQuantumChest chest = QuantumStorageTestHarness.newChest();
        world.placeMte(DST_POS, chest, true);
        chest.setFrontFacing(EnumFacing.NORTH);
        chest.setVoiding(true);
        int limit = chest.getTypeValue().getSlotLimit(1);
        assertTrue(chest.getTypeValue().insertItem(1, new ItemStack(Items.BUCKET, limit - 2), false).isEmpty());

        ItemStackHandler source = new ItemStackHandler(1);
        source.setStackInSlot(0, new ItemStack(Items.BUCKET, 2));
        IItemHandler linked = wirePair("t4")[0].getCapability(
                CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.WEST);
        TransactionalItemStorage srcStorage = TransactionalItemStorage.of(source);
        TransactionalItemStorage ldStorage = TransactionalItemStorage.of(
                QuantumWorkbenchInventory.combine(Collections.singletonList(linked)));

        try (Transaction tx = Transaction.openOuter()) {
            assertEquals(2, srcStorage.extract(0, 2, tx).getCount());
            assertTrue(ldStorage.insert(1, new ItemStack(Items.BUCKET, 2), tx).isEmpty());
            assertTrue(chest.getTypeValue().insertItem(1, new ItemStack(Items.BUCKET, 1), false).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertEquals(limit - 1, chest.getTypeValue().getStackInSlot(1).getCount());
        assertEquals(2, source.getStackInSlot(0).getCount());
        assertTrue(srcStorage.drainRollbackOverflow().isEmpty());
        assertTrue(ldStorage.drainRollbackOverflow().isEmpty());
        assertTrue(linked.insertItem(1, new ItemStack(Items.BUCKET, 2), false).isEmpty());
        assertEquals(limit, chest.getTypeValue().getStackInSlot(1).getCount());
    }

    private MetaTileEntityLDItemEndpoint[] wirePair(String prefix) {
        MetaTileEntityLDItemEndpoint epIn = new MetaTileEntityLDItemEndpoint(
                new ResourceLocation("gregtech", prefix + "_in"));
        MetaTileEntityLDItemEndpoint epOut = new MetaTileEntityLDItemEndpoint(
                new ResourceLocation("gregtech", prefix + "_out"));
        world.wirePair(LDItemPipeType.INSTANCE, IN_POS, epIn, OUT_POS, epOut);
        return new MetaTileEntityLDItemEndpoint[] { epIn, epOut };
    }
}
