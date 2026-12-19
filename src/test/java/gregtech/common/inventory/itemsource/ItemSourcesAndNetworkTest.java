package gregtech.common.inventory.itemsource;

import gregtech.common.inventory.IItemInfo;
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

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemSourcesAndNetworkTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void inventoryItemSourceRecordsActualTransferredCountNotRequested() {
        ItemStackHandler inv = new ItemStackHandler(1);
        inv.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 60));
        InventoryItemSource source = new InventoryItemSource(new HeadlessServerWorld(), inv, 1);
        Object2IntMap<ItemSource> insertedMap = new Object2IntOpenHashMap<>();
        Object2IntMap<ItemSource> extractedMap = new Object2IntOpenHashMap<>();

        assertEquals(4, source.insertItem(new ItemStack(Items.IRON_INGOT), 20, false, insertedMap));
        assertEquals(4, insertedMap.getInt(source));
        assertEquals(64, source.extractItem(new ItemStack(Items.IRON_INGOT), 100, false, extractedMap));
        assertEquals(64, extractedMap.getInt(source));
        assertEquals(0, source.insertItem(new ItemStack(Items.IRON_INGOT), 0, false, insertedMap));
        assertEquals(0, source.extractItem(ItemStack.EMPTY, 5, false, extractedMap));
    }

    @Test
    void networkItemInfoKeepsDistinctEqualPrioritySourcesWithoutCollision() {
        InventoryItemSource a = new InventoryItemSource(null, 0);
        InventoryItemSource b = new InventoryItemSource(null, 0);
        NetworkItemInfo info = new NetworkItemInfo(new ItemStack(Items.GOLD_INGOT, 1));

        info.addToSource(a, 10);
        info.addToSource(b, 20);
        assertEquals(30, info.getTotalItemAmount());
        info.removeFromSource(a, 10);
        assertEquals(20, info.getTotalItemAmount());
        info.addToSource(b, Integer.MAX_VALUE);
        assertEquals(Integer.MAX_VALUE, info.getTotalItemAmount());
    }

    @Test
    void itemSourcesCopiesKeysAndRespectsPriorityAndExtraction() {
        HeadlessServerWorld world = new HeadlessServerWorld();
        ItemStackHandler invA = new ItemStackHandler(1);
        ItemStackHandler invB = new ItemStackHandler(1);
        InventoryItemSource srcA = new InventoryItemSource(world, invA, 1);
        InventoryItemSource srcB = new InventoryItemSource(world, invB, 5);
        ItemSources sources = new ItemSources(world);
        sources.addItemHandler(srcA);
        sources.addItemHandler(srcB);

        ItemStack key = new ItemStack(Items.DIAMOND, 10);
        assertEquals(10, sources.insertItem(key, 10, false, IItemList.InsertMode.HIGHEST_PRIORITY));
        key.setCount(99);
        assertEquals(10, invA.getStackInSlot(0).getCount());
        IItemInfo info = sources.getItemInfo(new ItemStack(Items.DIAMOND));
        assertNotNull(info);
        assertEquals(1, info.getItemStack().getCount());
        assertEquals(10, info.getTotalItemAmount());
        assertEquals(4, sources.extractItem(new ItemStack(Items.DIAMOND), 4, false));
        assertEquals(6, info.getTotalItemAmount());
        assertEquals(5, sources.insertItem(new ItemStack(Items.DIAMOND), 5, false,
                IItemList.InsertMode.LOWEST_PRIORITY));
        assertEquals(5, invB.getStackInSlot(0).getCount());
        assertEquals(0, sources.insertItem(key, -1, false, IItemList.InsertMode.LOWEST_PRIORITY));
        assertEquals(0, sources.extractItem(key, 0, false));
        sources.update();
        assertEquals(11, sources.getItemInfo(new ItemStack(Items.DIAMOND)).getTotalItemAmount());
    }

    @Test
    void tileItemSourceCopiesMutableBlockPosAndHandlesUnloadedChunk() {
        HeadlessServerWorld world = new HeadlessServerWorld();
        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos(1, 2, 3);
        TileItemSource src = new TileItemSource(world, mutable, EnumFacing.NORTH);
        mutable.setPos(9, 9, 9);

        assertEquals(new BlockPos(1, 2, 3), src.getBlockPos());
        assertEquals(EnumFacing.NORTH, src.getAccessSide());
        assertEquals(new BlockPos(1, 2, 2), src.getAccessedBlockPos());
        assertEquals(src, new TileItemSource(world, new BlockPos(1, 2, 3), EnumFacing.NORTH));
        assertEquals(src.hashCode(), new TileItemSource(world, new BlockPos(1, 2, 3), EnumFacing.NORTH).hashCode());
        assertNotEquals(src, new TileItemSource(world, new BlockPos(1, 2, 3), EnumFacing.SOUTH));

        src.computeItemHandler();
        assertEquals(0, src.getStoredItems().size());
        IItemHandler nullHandler = null;
        InventoryItemSource empty = new InventoryItemSource(world, nullHandler, 0);
        empty.update();
        assertTrue(empty.getStoredItems().isEmpty());
    }
}
