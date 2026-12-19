package gregtech.common.inventory.itemsource;

import gregtech.api.util.ItemStackHashStrategy;
import gregtech.common.inventory.IItemList;
import gregtech.common.inventory.itemsource.sources.InventoryItemSource;
import gregtech.common.inventory.itemsource.sources.TileItemSource;
import gregtech.testutil.HeadlessServerWorld;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenCustomHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ItemSourcesEdgeTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void itemSourcesCoversGettersDuplicateAddAndSimulatedTransfers() {
        HeadlessServerWorld world = new HeadlessServerWorld();
        ItemStackHandler invA = new ItemStackHandler(1);
        ItemStackHandler invB = new ItemStackHandler(1);
        invA.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 60));
        invB.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 60));
        InventoryItemSource srcA = new InventoryItemSource(world, invA, 1);
        InventoryItemSource srcB = new InventoryItemSource(world, invB, 5);
        ItemSources sources = new ItemSources(world);
        sources.addItemHandler(srcB);
        sources.addItemHandler(srcA);
        sources.addItemHandler(srcA);
        sources.update();

        assertEquals(1, srcA.getPriority());
        assertEquals(5, srcB.getPriority());
        assertSame(world, sources.getWorld());
        assertEquals(1, sources.getStoredItems().size());
        assertEquals(0, sources.insertItem(ItemStack.EMPTY, 10, false, IItemList.InsertMode.HIGHEST_PRIORITY));
        assertEquals(0, sources.insertItem(new ItemStack(Items.IRON_INGOT), 0, false, IItemList.InsertMode.HIGHEST_PRIORITY));
        assertEquals(8, sources.insertItem(new ItemStack(Items.IRON_INGOT), 20, true, IItemList.InsertMode.HIGHEST_PRIORITY));
        assertEquals(8, sources.insertItem(new ItemStack(Items.IRON_INGOT), 20, true, IItemList.InsertMode.LOWEST_PRIORITY));
        assertEquals(0, sources.extractItem(ItemStack.EMPTY, 5, false));
        assertEquals(0, sources.extractItem(new ItemStack(Items.GOLD_INGOT), 5, false));
    }

    @Test
    void itemSourcesPartialInsertAndExtractUpdateExactCountsAndInfo() {
        HeadlessServerWorld world = new HeadlessServerWorld();
        ItemStackHandler invA = new ItemStackHandler(1);
        ItemStackHandler invB = new ItemStackHandler(1);
        invA.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 60));
        invB.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 60));
        ItemSources sources = new ItemSources(world);
        sources.addItemHandler(new InventoryItemSource(world, invB, 5));
        sources.addItemHandler(new InventoryItemSource(world, invA, 1));
        sources.update();

        assertEquals(4, sources.insertItem(new ItemStack(Items.IRON_INGOT), 4, false, IItemList.InsertMode.HIGHEST_PRIORITY));
        assertEquals(64, invA.getStackInSlot(0).getCount());
        assertEquals(60, invB.getStackInSlot(0).getCount());
        assertEquals(4, sources.insertItem(new ItemStack(Items.IRON_INGOT), 20, false, IItemList.InsertMode.HIGHEST_PRIORITY));
        assertEquals(64, invB.getStackInSlot(0).getCount());
        assertEquals(80, sources.extractItem(new ItemStack(Items.IRON_INGOT), 80, false));
        assertEquals(48, invB.getStackInSlot(0).getCount());
        assertEquals(48, sources.getItemInfo(new ItemStack(Items.IRON_INGOT)).getTotalItemAmount());
        assertEquals(48, sources.extractItem(new ItemStack(Items.IRON_INGOT), 200, false));
        assertEquals(0, sources.extractItem(new ItemStack(Items.IRON_INGOT), 5, false));
    }

    @Test
    void itemSourcesUpdateSkipsEmptyStacksAndZeroCounts() {
        HeadlessServerWorld world = new HeadlessServerWorld();
        ItemSource noisy = mock(ItemSource.class);
        Object2IntMap<ItemStack> contents = new Object2IntLinkedOpenCustomHashMap<>(
                ItemStackHashStrategy.comparingAllButCount());
        contents.put(ItemStack.EMPTY, 10);
        contents.put(new ItemStack(Items.COAL), 0);
        contents.put(new ItemStack(Items.DIAMOND, 9), 3);
        when(noisy.getStoredItems()).thenReturn(contents);
        when(noisy.getPriority()).thenReturn(0);

        ItemSources sources = new ItemSources(world);
        sources.addItemHandler(noisy);
        sources.update();
        verify(noisy, org.mockito.Mockito.times(2)).computeItemHandler();
        assertEquals(1, sources.getStoredItems().size());
        assertEquals(1, sources.getItemInfo(new ItemStack(Items.DIAMOND)).getItemStack().getCount());
        assertEquals(3, sources.getItemInfo(new ItemStack(Items.DIAMOND)).getTotalItemAmount());
    }

    @Test
    void networkItemInfoGuardsNonPositiveAmountsAndHandlesPartialAndUnknownRemovals() {
        InventoryItemSource a = new InventoryItemSource(null, 0);
        InventoryItemSource unknown = new InventoryItemSource(null, 1);
        NetworkItemInfo info = new NetworkItemInfo(new ItemStack(Items.EMERALD));

        info.addToSource(a, 0);
        assertEquals(0, info.getTotalItemAmount());
        info.addToSource(a, 10);
        info.removeFromSource(a, 0);
        assertEquals(10, info.getTotalItemAmount());
        info.removeFromSource(a, 4);
        assertEquals(6, info.getTotalItemAmount());
        info.removeFromSource(unknown, 2);
        assertEquals(4, info.getTotalItemAmount());
        info.removeFromSource(a, 6);
        assertEquals(0, info.getTotalItemAmount());
        info.addToSource(a, 5);
        info.removeFromSource(a, 5);
        assertEquals(0, info.getTotalItemAmount());
    }

    @Test
    void inventoryItemSourceHandlesNullHandlerSimulateAndMismatch() {
        Object2IntMap<ItemSource> inserted = new Object2IntOpenHashMap<>();
        Object2IntMap<ItemSource> extracted = new Object2IntOpenHashMap<>();
        InventoryItemSource nullSrc = new InventoryItemSource(null, null, 0);
        assertEquals(0, nullSrc.insertItem(new ItemStack(Items.STICK), 5, false, inserted));
        assertEquals(0, nullSrc.extractItem(new ItemStack(Items.STICK), 5, false, extracted));

        ItemStackHandler inv = new ItemStackHandler(3);
        inv.setStackInSlot(1, new ItemStack(Items.STICK, 1));
        inv.setStackInSlot(2, new ItemStack(Items.COAL, 10));
        InventoryItemSource src = new InventoryItemSource(null, inv, 0);
        src.update();
        assertEquals(0, src.extractItem(new ItemStack(Items.COAL), 0, false, extracted));
        assertEquals(2, src.extractItem(new ItemStack(Items.COAL), 2, true, extracted));
        assertEquals(2, src.extractItem(new ItemStack(Items.COAL), 2, false, extracted));
        assertEquals(1, src.extractItem(new ItemStack(Items.COAL), 1, false, extracted));
        assertEquals(3, extracted.getInt(src));
        assertEquals(0, src.insertItem(ItemStack.EMPTY, 5, false, inserted));
        assertEquals(2, src.insertItem(new ItemStack(Items.COAL), 2, true, inserted));
        assertEquals(2, src.insertItem(new ItemStack(Items.COAL), 2, false, inserted));
        assertEquals(1, src.insertItem(new ItemStack(Items.COAL), 1, false, inserted));
        assertEquals(3, inserted.getInt(src));
    }

    @Test
    void inventoryItemSourceSaturatesCountsAndSkipsEmptyExtraction() {
        IItemHandler huge = mock(IItemHandler.class);
        when(huge.getSlots()).thenReturn(2);
        when(huge.getStackInSlot(0)).thenReturn(new ItemStack(Items.COAL, 1));
        when(huge.getStackInSlot(1)).thenReturn(new ItemStack(Items.COAL, 1));
        when(huge.extractItem(0, 5, false)).thenReturn(ItemStack.EMPTY);
        when(huge.extractItem(1, 5, false)).thenReturn(ItemStack.EMPTY);
        when(huge.extractItem(0, Integer.MAX_VALUE, true)).thenReturn(new ItemStack(Items.COAL, Integer.MAX_VALUE));
        when(huge.extractItem(1, Integer.MAX_VALUE, true)).thenReturn(new ItemStack(Items.COAL, 100));

        InventoryItemSource hugeSrc = new InventoryItemSource(null, huge, 0);
        hugeSrc.update();
        assertEquals(0, hugeSrc.extractItem(new ItemStack(Items.COAL), 5, false, new Object2IntOpenHashMap<>()));
        ItemStack key = hugeSrc.getStoredItems().keySet().iterator().next();
        assertEquals(1, key.getCount());
        assertEquals(Integer.MAX_VALUE, hugeSrc.getStoredItems().getInt(key));
        assertTrue(hugeSrc.getStoredItems().size() == 1);
    }

    @Test
    void tileItemSourceEqualsCoversSelfTypePositionAndSideBranches() {
        HeadlessServerWorld world = new HeadlessServerWorld();
        TileItemSource base = new TileItemSource(world, new BlockPos(1, 2, 3), EnumFacing.NORTH);

        assertEquals(base, base);
        assertEquals(base, new TileItemSource(world, new BlockPos(1, 2, 3), EnumFacing.NORTH));
        assertNotEquals(base, new TileItemSource(world, new BlockPos(4, 2, 3), EnumFacing.NORTH));
        assertNotEquals(base, new TileItemSource(world, new BlockPos(1, 2, 3), EnumFacing.SOUTH));
        assertNotEquals(base, "not a source");
        assertNotEquals(base, null);
    }
}
