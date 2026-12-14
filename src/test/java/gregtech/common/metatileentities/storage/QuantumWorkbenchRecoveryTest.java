package gregtech.common.metatileentities.storage;

import gregtech.api.capability.impl.ItemHandlerDelegate;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.common.covers.CoverItemVoiding;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.common.metatileentities.workbench.CraftingRecipeLogic;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.Arrays;

import static gregtech.common.metatileentities.storage.QuantumWorkbenchTestSupport.recipe;
import static gregtech.testutil.ItemHandlerTestSupport.wrapWithFilterCover;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumWorkbenchRecoveryTest {

    private static final BlockPos POS = new BlockPos(8, 64, 8);
    private final QuantumTestWorld world = new QuantumTestWorld();
    private final MetaTileEntityQuantumChest chest = QuantumStorageTestHarness.newChest();

    @BeforeEach
    void setUp() {
        world.place(POS, chest);
    }

    @AfterEach
    void tearDown() {
        world.close();
    }

    @ParameterizedTest
    @CsvSource({ "0,true", "1,true", "2,true", "0,false", "1,false", "2,false" })
    void recoveryFromAnExternalOneWayInventoryCannotVoidItems(int room, boolean internalFirst) {
        var source = new ItemStackHandler(1);
        source.setStackInSlot(0, new ItemStack(Items.COAL, 2));
        var shared = new ItemStackHandler(1);
        shared.setStackInSlot(0, new ItemStack(Items.COAL));
        chest.setVoiding(true);
        var box = chest.getCombinedInventory();
        int initial = box.getSlotLimit(1) - room;
        assertTrue(box.insertItem(0, new ItemStack(Items.COAL, 64), false).isEmpty());
        assertTrue(box.insertItem(1, new ItemStack(Items.COAL, initial), false).isEmpty());
        var path = QuantumWorkbenchInventory.combine(Arrays.asList(
                wrapWithFilterCover(source, ItemFilterMode.FILTER_EXTRACT, Items.COAL),
                wrapWithFilterCover(box, ItemFilterMode.FILTER_INSERT, Items.COAL),
                new ItemHandlerDelegate(shared), new ItemHandlerDelegate(shared)));
        var internal = new ItemStackHandler(1);
        var logic = recipe(internalFirst ? new ItemHandlerList(internal, path) :
                new ItemHandlerList(path, internal),
                Items.COAL, Items.COAL, Items.COAL, Items.COAL);

        assertTrue(logic.performRecipeWithResult(null, null).isEmpty());
        assertEquals(64, box.getStackInSlot(0).getCount());
        int stored = box.getStackInSlot(1).getCount() - initial;
        assertEquals(0, stored);
        assertEquals(2, internal.getStackInSlot(0).getCount());
        assertEquals(3, stored + shared.getStackInSlot(0).getCount() + internal.getStackInSlot(0).getCount() +
                source.getStackInSlot(0).getCount());
    }

    @Test
    void emptyVoidingCoverCannotSwallowRollbackBeforeStorage() {
        var source = new ItemStackHandler(1);
        source.setStackInSlot(0, new ItemStack(Items.COAL, 2));
        var shared = new ItemStackHandler(1);
        shared.setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        var sink = voidingCover();
        var storage = new ItemStackHandler(1);
        storage.setStackInSlot(0, new ItemStack(Items.COAL));
        var handlers = new ItemHandlerList(sink, wrapWithFilterCover(source, ItemFilterMode.FILTER_EXTRACT, Items.COAL),
                new ItemHandlerDelegate(shared), new ItemHandlerDelegate(shared), storage);
        var logic = recipe(handlers, Items.COAL, Items.COAL, Items.IRON_INGOT, Items.IRON_INGOT);
        assertTrue(logic.performRecipeWithResult(null, null).isEmpty());
        assertEquals(1, shared.getStackInSlot(0).getCount());
        assertEquals(3, source.getStackInSlot(0).getCount() + storage.getStackInSlot(0).getCount());
    }

    @ParameterizedTest
    @CsvSource({ "0,true", "1,true", "0,false", "1,false" })
    void filteredChestCanRecoverOverflowOnlyThroughItsInsertCover(int slot, boolean accepts) {
        var source = new ItemStackHandler(1);
        source.setStackInSlot(0, new ItemStack(Items.COAL, 2));
        var shared = new ItemStackHandler(1);
        shared.setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        var box = chest.getCombinedInventory();
        if (slot == 1) assertTrue(box.insertItem(0, new ItemStack(Items.COAL, 64), false).isEmpty());
        var path = QuantumWorkbenchInventory.combine(Arrays.asList(
                wrapWithFilterCover(source, ItemFilterMode.FILTER_EXTRACT, Items.COAL),
                new ItemHandlerDelegate(shared), new ItemHandlerDelegate(shared),
                wrapWithFilterCover(box, ItemFilterMode.FILTER_INSERT, accepts ? Items.COAL : Items.STICK)));
        var overflow = new ItemStackHandler(1);
        var logic = recipe(new ItemHandlerList(path), Items.COAL, Items.COAL, Items.IRON_INGOT, Items.IRON_INGOT);
        world.resetDirtyCounts();
        assertTrue(logic.performRecipeWithResult(null, overflow).isEmpty());
        assertTrue(source.getStackInSlot(0).isEmpty());
        assertEquals(1, shared.getStackInSlot(0).getCount());
        assertEquals(accepts ? 2 : 0, box.getStackInSlot(slot).getCount());
        assertEquals(slot == 1 ? 64 : 0, box.getStackInSlot(1 - slot).getCount());
        assertEquals(accepts ? 0 : 2, overflow.getStackInSlot(0).getCount());
        assertEquals(accepts ? 1 : 0, world.dirtyCount(POS));
    }

    @Test
    void lockedChestReturnsBucketPastVoidingCover() {
        var source = chest.getCombinedInventory();
        assertTrue(source.insertItem(0, new ItemStack(Items.MILK_BUCKET), false).isEmpty());
        chest.setLocked(true);
        var sink = voidingCover();
        assertTrue(sink.insertItem(0, new ItemStack(Items.BUCKET), true).isEmpty());
        var handlers = QuantumWorkbenchInventory.combine(Arrays.asList(source, sink));
        var overflow = new ItemStackHandler(1);
        var logic = recipe(handlers, Items.MILK_BUCKET);
        assertEquals(Items.GOLD_INGOT, logic.performRecipeWithResult(null, overflow).getItem());
        assertTrue(source.getStackInSlot(0).isEmpty());
        assertTrue(source.getStackInSlot(1).isEmpty());
        assertEquals(Items.BUCKET, overflow.getStackInSlot(0).getItem());
    }

    @ParameterizedTest
    @CsvSource({ "true,true", "true,false", "false,true", "false,false" })
    void fullBackpackRetainsUnreturnableStock(boolean creative, boolean canStore) {
        var drops = new ArrayList<ItemStack>();
        var player = ItemHandlerTestSupport.createMinimalPlayer(drops);
        player.capabilities.isCreativeMode = creative;
        var bag = new PlayerMainInvWrapper(player.inventory);
        for (int i = 0; i < bag.getSlots(); i++) bag.setStackInSlot(i, new ItemStack(Items.REDSTONE, 64));
        var source = new ItemStackHandler(1);
        source.setStackInSlot(0, new ItemStack(Items.COAL, 2));
        var shared = new ItemStackHandler(1);
        shared.setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        var target = new ItemStackHandler(1);
        var path = QuantumWorkbenchInventory.combine(Arrays.asList(
                wrapWithFilterCover(source, ItemFilterMode.FILTER_EXTRACT, Items.COAL),
                new ItemHandlerDelegate(shared), new ItemHandlerDelegate(shared),
                wrapWithFilterCover(target, ItemFilterMode.FILTER_INSERT, canStore ? Items.COAL : Items.STICK)));
        var logic = recipe(new ItemHandlerList(path), Items.COAL, Items.COAL, Items.IRON_INGOT, Items.IRON_INGOT);
        var previous = ForgeHooks.getCraftingPlayer();
        ForgeHooks.setCraftingPlayer(player);
        try {
            assertTrue(logic.performRecipeWithResult(null, bag).isEmpty());
        } finally {
            ForgeHooks.setCraftingPlayer(previous);
        }
        assertEquals(1, shared.getStackInSlot(0).getCount());
        assertTrue(source.getStackInSlot(0).isEmpty());
        assertEquals(canStore ? 2 : 0, target.getStackInSlot(0).getCount());
        assertEquals(canStore ? 0 : 1, drops.size());
        var returned = canStore ? target.getStackInSlot(0) : drops.get(0);
        assertTrue(ItemStack.areItemStacksEqual(new ItemStack(Items.COAL, 2), returned));
    }

    @Test
    void creativePartialDeliveryDropsOnlyTheRemainder() {
        var drops = new ArrayList<ItemStack>();
        var player = ItemHandlerTestSupport.createMinimalPlayer(drops);
        player.capabilities.isCreativeMode = true;
        var bag = new PlayerMainInvWrapper(player.inventory);
        for (int i = 0; i < bag.getSlots(); i++) bag.setStackInSlot(i, new ItemStack(Items.REDSTONE, 64));
        bag.setStackInSlot(0, new ItemStack(Items.COAL, 63));
        CraftingRecipeLogic.giveOrDropToPlayer(player, new ItemStack(Items.COAL, 2));
        assertEquals(64, bag.getStackInSlot(0).getCount());
        assertEquals(1, drops.size());
        assertTrue(ItemStack.areItemStacksEqual(new ItemStack(Items.COAL), drops.get(0)));
    }

    private static IItemHandler voidingCover() {
        var def = new CoverDefinition(new ResourceLocation("gregtech", "test_void"),
                (d, v, s) -> null, ItemStack.EMPTY);
        return new CoverItemVoiding(def, mock(CoverableView.class), EnumFacing.NORTH)
                .getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
    }
}
