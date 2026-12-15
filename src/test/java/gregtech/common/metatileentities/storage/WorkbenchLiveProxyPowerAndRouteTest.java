package gregtech.common.metatileentities.storage;

import gregtech.common.covers.ItemFilterMode;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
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
import static gregtech.common.metatileentities.storage.WorkbenchLiveClickTestSupport.setGrid;
import static gregtech.common.metatileentities.storage.WorkbenchLiveClickTestSupport.setStickGrid;
import static gregtech.testutil.ItemHandlerTestSupport.filterCover;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class WorkbenchLiveProxyPowerAndRouteTest {

    private static final BlockPos ORIGIN = new BlockPos(8, 64, 8);
    private QuantumTestWorld world;

    @BeforeAll static void initCaps() { WorkbenchLiveClickTestSupport.initCoverCap(); }
    @AfterAll static void restoreCaps() { WorkbenchLiveClickTestSupport.restoreCoverCap(); }
    @BeforeEach void setUp() { world = new QuantumTestWorld(); }
    @AfterEach void tearDown() { world.close(); }

    @ParameterizedTest
    @CsvSource({ "false,false", "true,false", "false,true", "true,true" })
    void proxyRetargetBetweenOnlineSameSlotControllersUsesOnlyNewNetwork(boolean useCover, boolean shift) {
        BlockPos proxyPos = ORIGIN.north();
        BlockPos extA = proxyPos.west();
        BlockPos ctrlAPos = extA.west();
        BlockPos extB = proxyPos.east();
        BlockPos ctrlBPos = extB.east();

        var proxy = QuantumStorageTestHarness.newProxy();
        var ctrlA = QuantumStorageTestHarness.newController();
        var ctrlB = QuantumStorageTestHarness.newController();
        var chestA = QuantumStorageTestHarness.newChest();
        var sinkA = QuantumStorageTestHarness.newChest();
        var chestB = QuantumStorageTestHarness.newChest();
        var sinkB = QuantumStorageTestHarness.newChest();

        world.place(proxyPos, proxy);
        world.place(extA, QuantumStorageTestHarness.newExtender());
        world.place(ctrlAPos, ctrlA);
        world.place(ctrlAPos.north(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        world.place(ctrlAPos.up(), chestA);
        world.place(ctrlAPos.up(2), sinkA);

        world.place(ctrlBPos, ctrlB);
        world.place(ctrlBPos.north(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        world.place(ctrlBPos.up(), chestB);
        world.place(ctrlBPos.up(2), sinkB);

        ctrlA.onPlacement(null);
        ctrlA.update();
        ctrlB.onPlacement(null);
        ctrlB.update();
        assertTrue(ctrlA.isPowered() && ctrlB.isPowered());
        chestA.getCombinedInventory().insertItem(1, new ItemStack(Blocks.PLANKS, 4), false);
        chestB.getCombinedInventory().insertItem(1, new ItemStack(Blocks.PLANKS, 4), false);

        var holder = createHolder(world, ORIGIN, useCover);
        setStickGrid(holder);
        var session = openSession(holder, shift);
        if (shift) {
            fillInventory(holder.getInternalInventory(), 0, new ItemStack(Blocks.STONE, 64));
            fillPlayerInventory(session.player, -1);
        }
        assertEquals(4, holder.getConnectedInventory().getSlots());

        world.removeTile(extA);
        ctrlA.rebuildNetwork();
        world.place(extB, QuantumStorageTestHarness.newExtender());
        ctrlB.rebuildNetwork();
        assertTrue(ctrlA.isPowered() && ctrlB.isPowered());

        session.click(shift);
        Item planks = Item.getItemFromBlock(Blocks.PLANKS);
        assertEquals(4, countItem(chestA.getCombinedInventory(), planks));
        assertEquals(0, countItem(sinkA.getCombinedInventory(), Items.STICK));
        if (shift) {
            assertEquals(0, countItem(chestB.getCombinedInventory(), planks));
            assertEquals(8, countItem(chestB.getCombinedInventory(), Items.STICK) +
                    countItem(sinkB.getCombinedInventory(), Items.STICK));
        } else {
            assertEquals(Items.STICK, session.player.inventory.getItemStack().getItem());
            assertEquals(2, countItem(chestB.getCombinedInventory(), planks));
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void powerLossBlocksAndPowerRecoveryRestoresImmediateCraft(boolean useCover) {
        BlockPos ctrlPos = ORIGIN.north();
        var controller = QuantumStorageTestHarness.newController();
        var power = QuantumStorageTestHarness.newEnergyHatch(0L);
        var chest = QuantumStorageTestHarness.newChest();
        world.place(ctrlPos, controller);
        world.place(ctrlPos.west(), power);
        world.place(ctrlPos.up(), chest);
        controller.onPlacement(null);
        controller.update();
        assertFalse(controller.isPowered());
        chest.getCombinedInventory().insertItem(1, new ItemStack(Items.IRON_INGOT, 2), false);

        var holder = createHolder(world, ORIGIN, useCover);
        setGrid(holder, Items.IRON_INGOT);
        var session = openSession(holder, false);

        session.click(false);
        assertTrue(session.player.inventory.getItemStack().isEmpty());

        power.getEnergyContainer().setEnergyStored(10_000L);
        controller.update();
        assertTrue(controller.isPowered());
        session.click(false);
        assertEquals(Items.IRON_NUGGET, session.player.inventory.getItemStack().getItem());
        assertEquals(1, countItem(chest.getCombinedInventory(), Items.IRON_INGOT));

        power.getEnergyContainer().setEnergyStored(0L);
        controller.update();
        assertFalse(controller.isPowered());
        session.player.inventory.setItemStack(ItemStack.EMPTY);
        session.click(false);
        assertTrue(session.player.inventory.getItemStack().isEmpty());
        assertEquals(1, countItem(chest.getCombinedInventory(), Items.IRON_INGOT));

        power.getEnergyContainer().setEnergyStored(10_000L);
        controller.update();
        assertTrue(controller.isPowered());
        session.click(false);
        assertEquals(Items.IRON_NUGGET, session.player.inventory.getItemStack().getItem());
        assertEquals(0, countItem(chest.getCombinedInventory(), Items.IRON_INGOT));
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void multiRouteDeduplicationAndSoleRouteRevocationHoldImmediately(boolean useCover) {
        BlockPos ctrlPos = ORIGIN.north();
        var controller = QuantumStorageTestHarness.newController();
        var power = QuantumStorageTestHarness.newEnergyHatch(0L);
        var chest = QuantumStorageTestHarness.newChest();
        world.place(ctrlPos, controller);
        world.place(ctrlPos.west(), power);
        world.place(ORIGIN.east(), chest);
        world.place(ctrlPos.east(), QuantumStorageTestHarness.newExtender());
        controller.onPlacement(null);
        controller.update();
        chest.addCover(EnumFacing.WEST, filterCover(ItemFilterMode.FILTER_EXTRACT, Items.DIAMOND));
        chest.getCombinedInventory().insertItem(1, new ItemStack(Blocks.PLANKS, 1), false);

        var holder = createHolder(world, ORIGIN, useCover);
        setStickGrid(holder);
        var session = openSession(holder, false);

        power.getEnergyContainer().setEnergyStored(10_000L);
        controller.update();
        assertTrue(controller.isPowered());
        session.click(false);
        assertTrue(session.player.inventory.getItemStack().isEmpty());
        assertEquals(2, holder.getConnectedInventory().getSlots());

        Item planks = Item.getItemFromBlock(Blocks.PLANKS);
        chest.getCombinedInventory().insertItem(1, new ItemStack(Blocks.PLANKS, 1), false);
        session.click(false);
        assertEquals(Items.STICK, session.player.inventory.getItemStack().getItem());
        assertEquals(0, countItem(chest.getCombinedInventory(), planks));

        chest.getCombinedInventory().insertItem(1, new ItemStack(Blocks.PLANKS, 2), false);
        controller.addCover(EnumFacing.SOUTH, filterCover(ItemFilterMode.FILTER_EXTRACT, Items.DIAMOND));
        session.player.inventory.setItemStack(ItemStack.EMPTY);
        session.click(false);
        assertTrue(session.player.inventory.getItemStack().isEmpty());
        assertEquals(2, countItem(chest.getCombinedInventory(), planks));
    }
}
