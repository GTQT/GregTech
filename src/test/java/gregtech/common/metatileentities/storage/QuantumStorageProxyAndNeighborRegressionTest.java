package gregtech.common.metatileentities.storage;

import gregtech.api.util.TaskScheduler;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.TestHolder;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.BlockRedstoneComparator;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.lang.ref.WeakReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumStorageProxyAndNeighborRegressionTest {

    private final QuantumTestWorld world = new QuantumTestWorld();

    @AfterEach
    void tearDown() {
        world.cleanup();
    }

    @Test
    void controllerUnloadNotifiesLoadedUnservedProxyOnNextTickWithoutCrossChunkAccess() {
        BlockPos ctrlPos = new BlockPos(15, 64, 0);
        BlockPos proxyPos = new BlockPos(16, 64, 0);
        TrackingNeighborBlock neighbor = new TrackingNeighborBlock();
        var controller = QuantumStorageTestHarness.newController();
        TestHolder ctrlHolder = world.place(ctrlPos, controller);
        world.place(ctrlPos.west(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        world.place(ctrlPos.south(), QuantumStorageTestHarness.newChest());
        world.place(proxyPos, QuantumStorageTestHarness.newProxy());
        world.setState(proxyPos.east(), neighbor.getDefaultState());
        controller.onPlacement(null);
        ctrlHolder.setTimer(0L);
        controller.update();

        neighbor.onNeighborChangeCalls = 0;
        world.getTileEntityCalls = 0;
        world.fireChunkUnload(0, 0);
        world.setChunkLoaded(0, 0, false);
        assertEquals(0, neighbor.onNeighborChangeCalls);
        assertEquals(0, world.getTileEntityCalls);

        world.failOnUnloadedAccess = true;
        TickEvent.WorldTickEvent tick = new TickEvent.WorldTickEvent(Side.SERVER, TickEvent.Phase.START, world);
        TaskScheduler.onWorldTick(tick);
        assertEquals(1, neighbor.onNeighborChangeCalls);
        TaskScheduler.onWorldTick(tick);
        assertEquals(1, neighbor.onNeighborChangeCalls);
    }

    @Test
    void controllerReloadWithUnloadedBridgeNotifiesDeferredLoadedProxy() {
        BlockPos ctrlPos = new BlockPos(15, 64, 15);
        BlockPos proxyPos = new BlockPos(16, 64, 16);
        TrackingNeighborBlock neighbor = new TrackingNeighborBlock();
        var controller = QuantumStorageTestHarness.newController();
        var proxy = QuantumStorageTestHarness.newProxy();
        TestHolder ctrlHolder = world.place(ctrlPos, controller);
        world.place(ctrlPos.west(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        world.place(new BlockPos(16, 64, 15), QuantumStorageTestHarness.newExtender());
        world.place(proxyPos, proxy);
        world.setState(proxyPos.east(), neighbor.getDefaultState());
        controller.onPlacement(null);
        ctrlHolder.setTimer(0L);
        controller.update();
        NBTTagCompound savedCtrl = controller.writeToNBT(new NBTTagCompound());
        world.fireChunkUnload(1, 0);
        world.setChunkLoaded(1, 0, false);
        world.fireChunkUnload(0, 0);
        TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
        neighbor.onNeighborChangeCalls = 0;
        var reloaded = QuantumStorageTestHarness.newController();
        reloaded.readFromNBT(savedCtrl);
        TestHolder reloadedHolder = world.place(ctrlPos, reloaded);
        reloaded.onLoad();
        world.failOnUnloadedAccess = true;
        reloadedHolder.setTimer(1L);
        reloaded.update();
        assertEquals(1, neighbor.onNeighborChangeCalls);
        assertTrue(proxy.isConnected());
    }

    @Test
    void proxyCachedHandlersDoNotStronglyPinUnloadedController() throws InterruptedException {
        ProxyGcFixture fixture = buildProxyGcFixture();
        world.fireChunkUnload(0, 0);
        world.evictChunk(0, 0);

        for (int i = 0; i < 40 && fixture.controllerRef.get() != null; i++) {
            System.gc();
            Thread.sleep(10L);
        }

        assertNull(fixture.controllerRef.get());
        assertEquals(0, fixture.proxyItems.getSlots());
        assertTrue(fixture.proxyItems.extractItem(0, 1, false).isEmpty());
        assertEquals(0, fixture.proxyFluids.getTankProperties().length);
        assertNull(fixture.proxyFluids.drain(100, true));
    }

    @Test
    void notifyCapabilityNeighborsSkipsRedstoneDiodeAcrossChunkBorder() {
        BlockPos selfPos = new BlockPos(14, 64, 8);
        BlockPos comparatorPos = new BlockPos(15, 64, 8);
        TrackingComparatorBlock trackingComparator = new TrackingComparatorBlock();
        world.setState(selfPos, Blocks.STONE.getDefaultState());
        world.setState(comparatorPos, Blocks.UNPOWERED_COMPARATOR.getDefaultState()
                .withProperty(BlockHorizontal.FACING, EnumFacing.EAST));
        world.setState(selfPos.north(), trackingComparator.getDefaultState());
        world.setChunkLoaded(1, 0, false);
        world.failOnUnloadedAccess = true;

        MetaTileEntityQuantumStorageController.notifyCapabilityNeighbors(world, selfPos);
        assertEquals(0, trackingComparator.onNeighborChangeCalls);
    }

    private ProxyGcFixture buildProxyGcFixture() {
        BlockPos ctrlPos = new BlockPos(15, 64, 0);
        var controller = QuantumStorageTestHarness.newController();
        var tank = QuantumStorageTestHarness.newTank();
        var proxy = QuantumStorageTestHarness.newProxy();
        TestHolder ctrlHolder = world.place(ctrlPos, controller);
        world.place(ctrlPos.west(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        world.place(ctrlPos.north(), QuantumStorageTestHarness.newChest());
        world.place(ctrlPos.south(), tank);
        world.place(ctrlPos.east(), proxy);
        controller.onPlacement(null);
        ctrlHolder.setTimer(0L);
        controller.update();
        tank.getTypeValue().fill(new FluidStack(RecipeUnitTestFixtures.testFluid("proxy_gc_water"), 1000), true);

        IItemHandler proxyItems = proxy.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        IFluidHandler proxyFluids = proxy.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null);
        assertNotNull(proxyItems);
        assertNotNull(proxyFluids);
        return new ProxyGcFixture(proxy, proxyItems, proxyFluids, new WeakReference<>(controller));
    }

    private static final class ProxyGcFixture {
        final MetaTileEntityQuantumProxy proxy;
        final IItemHandler proxyItems;
        final IFluidHandler proxyFluids;
        final WeakReference<MetaTileEntityQuantumStorageController> controllerRef;

        private ProxyGcFixture(MetaTileEntityQuantumProxy proxy, IItemHandler proxyItems,
                               IFluidHandler proxyFluids,
                               WeakReference<MetaTileEntityQuantumStorageController> controllerRef) {
            this.proxy = proxy;
            this.proxyItems = proxyItems;
            this.proxyFluids = proxyFluids;
            this.controllerRef = controllerRef;
        }
    }

    private static final class TrackingNeighborBlock extends Block {
        int onNeighborChangeCalls;
        private TrackingNeighborBlock() { super(Material.IRON); }
        @Override public void onNeighborChange(IBlockAccess world, BlockPos pos, BlockPos neighbor) { onNeighborChangeCalls++; }
    }

    private static final class TrackingComparatorBlock extends BlockRedstoneComparator {
        int onNeighborChangeCalls;
        private TrackingComparatorBlock() { super(false); }
        @Override public void onNeighborChange(IBlockAccess world, BlockPos pos, BlockPos neighbor) { onNeighborChangeCalls++; }
    }
}
