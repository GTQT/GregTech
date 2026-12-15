package gregtech.common.metatileentities.storage;

import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static gregtech.common.metatileentities.storage.WorkbenchLiveClickTestSupport.countItem;
import static gregtech.common.metatileentities.storage.WorkbenchLiveClickTestSupport.createHolder;
import static gregtech.common.metatileentities.storage.WorkbenchLiveClickTestSupport.fillInventory;
import static gregtech.common.metatileentities.storage.WorkbenchLiveClickTestSupport.fillPlayerInventory;
import static gregtech.common.metatileentities.storage.WorkbenchLiveClickTestSupport.openSession;
import static gregtech.common.metatileentities.storage.WorkbenchLiveClickTestSupport.setStickGrid;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class WorkbenchLiveShiftAndDeadHolderTest {

    private static final BlockPos ORIGIN = new BlockPos(8, 64, 8);
    private QuantumTestWorld world;

    @BeforeAll static void initCaps() { WorkbenchLiveClickTestSupport.initCoverCap(); }
    @AfterAll static void restoreCaps() { WorkbenchLiveClickTestSupport.restoreCoverCap(); }
    @BeforeEach void setUp() { world = new QuantumTestWorld(); }
    @AfterEach void tearDown() { world.close(); }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void emptyControllerGrowingToFourSlotsShiftCraftsImmediately(boolean useCover) {
        BlockPos ctrlPos = ORIGIN.north();
        var controller = QuantumStorageTestHarness.newController();
        world.place(ctrlPos, controller);
        world.place(ctrlPos.west(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        controller.onPlacement(null);
        controller.update();
        assertTrue(controller.isPowered());

        var holder = createHolder(world, ORIGIN, useCover);
        setStickGrid(holder);
        var session = openSession(holder, true);
        fillInventory(holder.getInternalInventory(), 0, new ItemStack(Blocks.STONE, 64));
        fillPlayerInventory(session.player, -1);
        assertEquals(0, holder.getConnectedInventory().getSlots());

        var chest = QuantumStorageTestHarness.newChest();
        var sink = QuantumStorageTestHarness.newChest();
        world.place(ctrlPos.up(), chest);
        world.place(ctrlPos.up(2), sink);
        chest.getCombinedInventory().insertItem(1, new ItemStack(Blocks.PLANKS, 4), false);
        controller.rebuildNetwork();

        session.click(true);
        Item planks = Item.getItemFromBlock(Blocks.PLANKS);
        assertEquals(0, countItem(chest.getCombinedInventory(), planks));
        int sticks = countItem(chest.getCombinedInventory(), Items.STICK) +
                countItem(sink.getCombinedInventory(), Items.STICK);
        assertEquals(8, sticks);
        assertTrue(session.player.inventory.getItemStack().isEmpty());
        assertEquals(8, holder.getItemsCrafted());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void preExistingFourSlotControllerShiftCraftsImmediately(boolean useCover) {
        BlockPos ctrlPos = ORIGIN.north();
        var controller = QuantumStorageTestHarness.newController();
        var chest = QuantumStorageTestHarness.newChest();
        var sink = QuantumStorageTestHarness.newChest();
        world.place(ctrlPos, controller);
        world.place(ctrlPos.west(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        world.place(ctrlPos.up(), chest);
        world.place(ctrlPos.up(2), sink);
        controller.onPlacement(null);
        controller.update();
        assertTrue(controller.isPowered());
        chest.getCombinedInventory().insertItem(1, new ItemStack(Blocks.PLANKS, 4), false);

        var holder = createHolder(world, ORIGIN, useCover);
        setStickGrid(holder);
        var session = openSession(holder, true);
        fillInventory(holder.getInternalInventory(), 0, new ItemStack(Blocks.STONE, 64));
        fillPlayerInventory(session.player, -1);
        assertEquals(4, holder.getConnectedInventory().getSlots());

        session.click(true);
        Item planks = Item.getItemFromBlock(Blocks.PLANKS);
        assertEquals(0, countItem(chest.getCombinedInventory(), planks));
        int sticks = countItem(chest.getCombinedInventory(), Items.STICK) +
                countItem(sink.getCombinedInventory(), Items.STICK);
        assertEquals(8, sticks);
        assertTrue(session.player.inventory.getItemStack().isEmpty());
        assertEquals(8, holder.getItemsCrafted());
    }

    @ParameterizedTest
    @CsvSource({ "false,false", "false,true", "true,false", "true,true" })
    void brokenWorkbenchOrRemovedCoverRejectsLastClickWithoutTouchingNewChest(boolean useCover, boolean shift) {
        BlockPos chestPos = ORIGIN.east();
        var initial = new MetaTileEntityBuffer(new ResourceLocation("gregtech", "test63_buf_a"), 1);
        world.place(chestPos, initial);

        var holder = createHolder(world, ORIGIN, useCover);
        holder.getInternalInventory().setStackInSlot(0, new ItemStack(Items.COAL, 3));
        setStickGrid(holder);
        var session = openSession(holder, true);
        assertEquals(initial.getExportItems().getSlots(), holder.getConnectedInventory().getSlots());

        if (!useCover) {
            var bench = (MetaTileEntityWorkbench) holder;
            ((TileEntity) bench.getHolder()).invalidate();
            world.removeTile(ORIGIN);
        } else {
            WorkbenchLiveClickTestSupport.detachCover(holder);
        }

        var replacement = new MetaTileEntityBuffer(new ResourceLocation("gregtech", "test63_buf_b"), 1);
        replacement.getExportItems().setStackInSlot(0, new ItemStack(Blocks.PLANKS, 2));
        world.place(chestPos, replacement);

        session.click(shift);
        assertEquals(2, countItem(replacement.getExportItems(), Item.getItemFromBlock(Blocks.PLANKS)));
        assertTrue(session.player.inventory.getItemStack().isEmpty());
        assertEquals(3, holder.getInternalInventory().getStackInSlot(0).getCount());
        assertEquals(0, holder.getItemsCrafted());
    }
}
