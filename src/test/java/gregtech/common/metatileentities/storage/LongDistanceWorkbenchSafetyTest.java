package gregtech.common.metatileentities.storage;

import gregtech.api.capability.impl.ItemHandlerDelegate;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.pipenet.longdist.LongDistanceNetwork;
import gregtech.api.transfer.item.TransactionalItemStorage;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.api.util.TaskScheduler;
import gregtech.common.covers.CoverConveyor.ConveyorMode;
import gregtech.common.covers.CoverItemVoiding;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.covers.ManualImportExportMode;
import gregtech.common.pipelike.itempipe.longdistance.LDItemPipeType;
import gregtech.common.pipelike.itempipe.longdistance.MetaTileEntityLDItemEndpoint;
import gregtech.common.pipelike.itempipe.net.ItemNetHandler;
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
import org.mockito.Mockito;

import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class LongDistanceWorkbenchSafetyTest {

    private static final BlockPos IN_1 = new BlockPos(0, 64, 0);
    private static final BlockPos OUT_1 = new BlockPos(31, 64, 0);
    private static final BlockPos DST_1 = new BlockPos(32, 64, 0);

    private LongDistanceTestWorld world;
    private CapabilityScope capScope;

    @BeforeEach
    void setUp() { capScope = new CapabilityScope(); world = new LongDistanceTestWorld(false); }

    @AfterEach
    void tearDown() {
        LongDistanceNetwork.WorldData.onWorldUnload(world);
        TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
        capScope.close();
    }

    @Test
    void dynamicTargetSwapRejectsVoidingAndPreservesManualDisposal() {
        ItemStackHandler firstBuffer = new ItemStackHandler(9);
        world.putTile(DST_1, new CapTile<>(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, firstBuffer), true);
        IItemHandler view = QuantumWorkbenchInventory.combine(Collections.singletonList(wirePair(IN_1, OUT_1, "s1")));

        assertTrue(insertTransactionally(view, 0, new ItemStack(Items.STICK, 4)).isEmpty());
        assertEquals(4, firstBuffer.getStackInSlot(0).getCount());

        world.putTile(DST_1, new CapTile<>(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, voidingHandler()), true);
        assertEquals(4, insertTransactionally(view, 0, new ItemStack(Items.STICK, 4)).getCount());
        assertTrue(view.insertItem(0, new ItemStack(Items.STICK, 2), false).isEmpty());

        ItemStackHandler secondBuffer = new ItemStackHandler(9);
        world.putTile(DST_1, new CapTile<>(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, secondBuffer), true);
        assertTrue(insertTransactionally(view, 0, new ItemStack(Items.STICK, 3)).isEmpty());
        assertEquals(3, secondBuffer.getStackInSlot(0).getCount());
    }

    @Test
    void itemNetHandlerBehindLongDistanceEndpointIsRejected() {
        AtomicInteger swallowed = new AtomicInteger();
        ItemNetHandler netHandler = new ItemNetHandler(null, null, EnumFacing.WEST) {
            @NotNull
            @Override
            public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                if (!simulate) swallowed.addAndGet(stack.getCount());
                return ItemStack.EMPTY;
            }
        };
        world.putTile(DST_1, new CapTile<>(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, netHandler), true);
        IItemHandler view = QuantumWorkbenchInventory.combine(Collections.singletonList(wirePair(IN_1, OUT_1, "s2")));

        assertEquals(4, insertTransactionally(view, 0, new ItemStack(Items.STICK, 4)).getCount());
        assertEquals(0, swallowed.get());
    }

    @Test
    void rebindableFiltersPreserveRulesBlockRemoteVoidingAndExcludeFilteredVoid() {
        ItemStackHandler buffer = new ItemStackHandler(9);
        world.putTile(DST_1, new CapTile<>(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, buffer), true);
        IItemHandler linked = wirePair(IN_1, OUT_1, "s3");
        IItemHandler wrapped = ItemHandlerTestSupport.wrapWithFilterCover(
                ItemHandlerTestSupport.wrapWithConveyorCover(
                        linked, ConveyorMode.EXPORT, ManualImportExportMode.FILTERED, Items.DIAMOND),
                ItemFilterMode.FILTER_INSERT, Items.DIAMOND);
        IItemHandler view = QuantumWorkbenchInventory.combine(Collections.singletonList(wrapped));

        assertEquals(2, insertTransactionally(view, 0, new ItemStack(Items.COAL, 2)).getCount());
        assertTrue(insertTransactionally(view, 0, new ItemStack(Items.DIAMOND, 2)).isEmpty());
        assertEquals(2, buffer.getStackInSlot(0).getCount());

        world.putTile(DST_1, new CapTile<>(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, voidingHandler()), true);
        assertEquals(2, insertTransactionally(view, 0, new ItemStack(Items.DIAMOND, 2)).getCount());

        IItemHandler multiFilteredVoid = ItemHandlerTestSupport.wrapWithFilterCover(
                ItemHandlerTestSupport.wrapWithConveyorCover(
                        voidingHandler(), ConveyorMode.EXPORT, ManualImportExportMode.UNFILTERED, null),
                ItemFilterMode.FILTER_INSERT, Items.DIAMOND);
        assertEquals(0, QuantumWorkbenchInventory.combine(Collections.singletonList(multiFilteredVoid)).getSlots());
    }

    @Test
    void nonRebindableSlotPreservingFilterFailsClosedOnLongDistanceEndpoint() {
        ItemStackHandler buffer = new ItemStackHandler(9);
        buffer.setStackInSlot(0, new ItemStack(Items.EMERALD, 1));
        world.putTile(DST_1, new CapTile<>(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, buffer), true);
        IItemHandler nonRebindable = new OpaqueSlotFilter(wirePair(IN_1, OUT_1, "s4"));
        IItemHandler view = QuantumWorkbenchInventory.combine(Collections.singletonList(nonRebindable));

        assertEquals(9, view.getSlots());
        assertEquals(Items.EMERALD, view.getStackInSlot(0).getItem());
        assertEquals(2, insertTransactionally(view, 1, new ItemStack(Items.DIAMOND, 2)).getCount());
        assertTrue(buffer.getStackInSlot(1).isEmpty());
    }

    @Test
    void twoHopLongDistanceChainBlocksRemoteVoidingAndHonorsIntermediateFilter() {
        BlockPos in2 = new BlockPos(33, 64, 0), out2 = new BlockPos(64, 64, 0), dst2 = new BlockPos(65, 64, 0);
        world.putTile(dst2, new CapTile<>(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, voidingHandler()), true);
        IItemHandler hop2 = wirePair(in2, out2, "s5b");
        world.putTile(DST_1, new CapTile<>(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, hop2), true);
        IItemHandler view = QuantumWorkbenchInventory.combine(Collections.singletonList(wirePair(IN_1, OUT_1, "s5a")));

        assertEquals(2, insertTransactionally(view, 0, new ItemStack(Items.DIAMOND, 2)).getCount());

        ItemStackHandler remoteChest = new ItemStackHandler(9);
        world.putTile(dst2, new CapTile<>(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, remoteChest), true);
        assertTrue(insertTransactionally(view, 0, new ItemStack(Items.COAL, 2)).isEmpty());
        assertEquals(2, remoteChest.getStackInSlot(0).getCount());

        IItemHandler filteredHop2 = ItemHandlerTestSupport.wrapWithFilterCover(
                hop2, ItemFilterMode.FILTER_INSERT, Items.DIAMOND);
        world.putTile(DST_1, new CapTile<>(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, filteredHop2), true);
        assertEquals(2, insertTransactionally(view, 1, new ItemStack(Items.COAL, 2)).getCount());
        assertTrue(insertTransactionally(view, 1, new ItemStack(Items.DIAMOND, 2)).isEmpty());
        assertEquals(2, remoteChest.getStackInSlot(1).getCount());
    }

    private IItemHandler wirePair(BlockPos posIn, BlockPos posOut, String prefix) {
        MetaTileEntityLDItemEndpoint epIn = new MetaTileEntityLDItemEndpoint(
                new ResourceLocation("gregtech", prefix + "_in"));
        MetaTileEntityLDItemEndpoint epOut = new MetaTileEntityLDItemEndpoint(
                new ResourceLocation("gregtech", prefix + "_out"));
        world.wirePair(LDItemPipeType.INSTANCE, posIn, epIn, posOut, epOut);
        return epIn.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.WEST);
    }

    private static IItemHandler voidingHandler() {
        CoverDefinition def = new CoverDefinition(
                new ResourceLocation("gregtech", "test_ld_voiding"), (d, v, s) -> null, ItemStack.EMPTY);
        CoverItemVoiding cover = new CoverItemVoiding(def, Mockito.mock(CoverableView.class), EnumFacing.NORTH);
        return cover.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, new ItemStackHandler(9));
    }

    private static ItemStack insertTransactionally(IItemHandler view, int slot, ItemStack stack) {
        TransactionalItemStorage storage = TransactionalItemStorage.of(view);
        try (Transaction tx = Transaction.openOuter()) {
            ItemStack rem = storage.insert(slot, stack, tx);
            if (rem.isEmpty()) tx.tryCommit();
            return rem;
        }
    }

    private static final class OpaqueSlotFilter extends ItemHandlerDelegate
            implements ItemHandlerDelegate.SlotPreservingFilter {
        OpaqueSlotFilter(IItemHandler delegate) { super(delegate); }
    }
}
