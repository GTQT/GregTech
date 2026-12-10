package gregtech.common.metatileentities.storage;

import gregtech.common.ConfigHolder;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.TestHolder;
import gregtech.common.pipelike.laser.BlockLaserPipe;
import gregtech.common.pipelike.laser.LaserPipeType;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumStorageLifecycleAndNeighborTest {

    private static final BlockPos CTRL_POS = new BlockPos(15, 64, 0);
    private QuantumTestWorld world;

    @BeforeEach
    void setUp() { world = new QuantumTestWorld(); }

    @AfterEach
    void tearDown() { if (world != null) world.cleanup(); }

    @Test
    void registryUnregistersCleanlyOnChunkUnloadRemovalReplacementAndWorldUnload() {
        var controller1 = QuantumStorageTestHarness.newController();
        TestHolder holder = world.place(CTRL_POS, controller1);
        controller1.onLoad();
        assertTrue(QuantumControllerRegistry.isRegistered(world, controller1));
        world.fireChunkUnload(0, 0);
        assertFalse(QuantumControllerRegistry.isRegistered(world, controller1));
        assertFalse(QuantumControllerRegistry.hasWorld(world));

        var controller2 = QuantumStorageTestHarness.newController();
        holder.replace(controller2);
        controller2.onLoad();
        controller2.onRemoval();
        assertFalse(QuantumControllerRegistry.isRegistered(world, controller2));

        var controller3 = QuantumStorageTestHarness.newController();
        holder.replace(controller3);
        controller3.onLoad();
        holder.replace(QuantumStorageTestHarness.newChest());
        assertFalse(QuantumControllerRegistry.isRegistered(world, controller3));

        var controller4 = QuantumStorageTestHarness.newController();
        holder.replace(controller4);
        controller4.onLoad();
        world.cleanup();
        assertFalse(QuantumControllerRegistry.hasWorld(world));
    }

    @Test
    void notifyCapabilityNeighborsSkipsUnloadedChunksAndRestrictsRedstoneToPipes() {
        TrackingBlock nonPipe = new TrackingBlock();
        TrackingPipeBlock pipe = new TrackingPipeBlock();
        world.setState(CTRL_POS, nonPipe.getDefaultState());
        world.setState(CTRL_POS.west(), nonPipe.getDefaultState());
        world.setState(CTRL_POS.south(), pipe.getDefaultState());
        world.setState(CTRL_POS.east(), nonPipe.getDefaultState());
        world.setChunkLoaded(1, 0, false);
        world.failOnUnloadedAccess = true;

        boolean prevGt6 = ConfigHolder.machines.gt6StylePipesCables;
        try {
            ConfigHolder.machines.gt6StylePipesCables = false;
            MetaTileEntityQuantumStorageController.notifyCapabilityNeighbors(world, CTRL_POS);
            assertEquals(1, nonPipe.onNeighborChangeCalls);
            assertEquals(0, nonPipe.observedCalls);
            assertEquals(0, nonPipe.neighborChangedCalls);
            assertEquals(1, pipe.onNeighborChangeCalls);
            assertEquals(1, pipe.observedCalls);
            assertEquals(1, pipe.neighborChangedCalls);

            ConfigHolder.machines.gt6StylePipesCables = true;
            MetaTileEntityQuantumStorageController.notifyCapabilityNeighbors(world, CTRL_POS);
            assertEquals(2, pipe.onNeighborChangeCalls);
            assertEquals(2, pipe.observedCalls);
            assertEquals(1, pipe.neighborChangedCalls);
        } finally {
            ConfigHolder.machines.gt6StylePipesCables = prevGt6;
        }
    }

    @Test
    void onReplacedDisconnectsLoadedMembersWithoutLoadingUnloadedChunks() {
        var controller = QuantumStorageTestHarness.newController();
        var chestLocal = QuantumStorageTestHarness.newChest();
        var chestRemote = QuantumStorageTestHarness.newChest();
        TestHolder ctrlHolder = world.place(CTRL_POS, controller);
        TestHolder localHolder = world.place(CTRL_POS.west(), chestLocal);
        world.place(CTRL_POS.east(), chestRemote);
        world.place(CTRL_POS.south(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        controller.onPlacement(null);
        ctrlHolder.setTimer(0L);
        controller.update();

        IItemHandler ctrlItems = controller.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        assertNotNull(ctrlItems);
        var replacementChest = QuantumStorageTestHarness.newChest();
        localHolder.replace(replacementChest);
        assertEquals(0, ctrlItems.getSlots());
        replacementChest.onLoad();
        ctrlHolder.setTimer(1L);
        controller.update();
        assertTrue(controller.isActiveMember(CTRL_POS.west()));

        world.fireChunkUnload(1, 0);
        world.setChunkLoaded(1, 0, false);
        world.failOnUnloadedAccess = true;
        ctrlHolder.replace(QuantumStorageTestHarness.newController());

        assertFalse(replacementChest.isConnected());
        assertFalse(controller.isQuantumOnline());
        assertFalse(QuantumControllerRegistry.isRegistered(world, controller));
    }

    @Test
    void bridgeUnloadRetainsPersistedMemberWhileMarkingItInactiveUntilBridgeReloads() {
        BlockPos ctrlPos = new BlockPos(15, 64, 15);
        BlockPos bridgePos = new BlockPos(16, 64, 15);
        BlockPos farChestPos = new BlockPos(16, 64, 16);
        var controller = QuantumStorageTestHarness.newController();
        var bridge = QuantumStorageTestHarness.newExtender();
        var farChest = QuantumStorageTestHarness.newChest();
        TestHolder ctrlHolder = world.place(ctrlPos, controller);
        world.place(ctrlPos.west(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        world.place(bridgePos, bridge);
        world.place(farChestPos, farChest);
        controller.onPlacement(null);
        ctrlHolder.setTimer(0L);
        controller.update();
        assertTrue(controller.isActiveMember(farChestPos));

        world.fireChunkUnload(1, 0);
        world.setChunkLoaded(1, 0, false);
        ctrlHolder.setTimer(1L);
        controller.update();

        assertFalse(controller.isActiveMember(farChestPos));
        assertTrue(farChest.isConnected());

        world.fireChunkLoad(1, 0);
        bridge.onLoad();
        ctrlHolder.setTimer(2L);
        controller.update();
        assertTrue(controller.isActiveMember(farChestPos));
    }

    private static final class TrackingBlock extends Block {
        int onNeighborChangeCalls, observedCalls, neighborChangedCalls;
        private TrackingBlock() { super(Material.IRON); }
        @Override public void onNeighborChange(IBlockAccess world, BlockPos pos, BlockPos neighbor) { onNeighborChangeCalls++; }
        @Override public void observedNeighborChange(IBlockState state, World world, BlockPos pos, Block changed, BlockPos changedPos) { observedCalls++; }
        @Override public void neighborChanged(IBlockState state, World world, BlockPos pos, Block blockIn, BlockPos fromPos) { neighborChangedCalls++; }
    }

    private static final class TrackingPipeBlock extends BlockLaserPipe {
        int onNeighborChangeCalls, observedCalls, neighborChangedCalls;
        private TrackingPipeBlock() { super(LaserPipeType.NORMAL); }
        @Override public void onNeighborChange(@NotNull IBlockAccess world, @NotNull BlockPos pos, @NotNull BlockPos neighbor) { onNeighborChangeCalls++; }
        @Override public void observedNeighborChange(@NotNull IBlockState state, @NotNull World world, @NotNull BlockPos pos, @NotNull Block changed, @NotNull BlockPos changedPos) { observedCalls++; }
        @Override public void neighborChanged(@NotNull IBlockState state, @NotNull World world, @NotNull BlockPos pos, @NotNull Block blockIn, @NotNull BlockPos fromPos) { neighborChangedCalls++; }
    }
}
