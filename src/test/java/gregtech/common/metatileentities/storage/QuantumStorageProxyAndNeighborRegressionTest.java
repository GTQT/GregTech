package gregtech.common.metatileentities.storage;

import gregtech.api.capability.IMultipleTankHandler;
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
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumStorageProxyAndNeighborRegressionTest {

    private QuantumTestWorld world;

    @BeforeEach void setUp() { world = new QuantumTestWorld(); }
    @AfterEach void tearDown() { if (world != null) world.cleanup(); }

    @Test
    void controllerUnloadNotifiesLoadedUnservedProxyOnNextTickWithoutCrossChunkAccess() {
        BlockPos ctrlPos = new BlockPos(15, 64, 0), proxyPos = new BlockPos(16, 64, 0);
        TrackingNeighborBlock neighbor = new TrackingNeighborBlock();
        var controller = QuantumStorageTestHarness.newController();
        TestHolder ctrlHolder = world.place(ctrlPos, controller);
        world.place(ctrlPos.west(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        world.place(ctrlPos.south(), QuantumStorageTestHarness.newChest());
        world.place(proxyPos, QuantumStorageTestHarness.newProxy());
        world.setState(proxyPos.east(), neighbor.getDefaultState());
        power(controller, ctrlHolder);
        neighbor.onNeighborChangeCalls = 0; world.getTileEntityCalls = 0;
        world.fireChunkUnload(0, 0); world.setChunkLoaded(0, 0, false);
        assertEquals(0, neighbor.onNeighborChangeCalls + world.getTileEntityCalls);
        world.failOnUnloadedAccess = true;
        TickEvent.WorldTickEvent tick = new TickEvent.WorldTickEvent(Side.SERVER, TickEvent.Phase.START, world);
        TaskScheduler.onWorldTick(tick); assertEquals(1, neighbor.onNeighborChangeCalls);
        TaskScheduler.onWorldTick(tick); assertEquals(1, neighbor.onNeighborChangeCalls);
    }

    @Test
    void controllerReloadWithUnloadedBridgeNotifiesDeferredLoadedProxy() {
        BlockPos ctrlPos = new BlockPos(15, 64, 15), proxyPos = new BlockPos(16, 64, 16);
        TrackingNeighborBlock neighbor = new TrackingNeighborBlock();
        var controller = QuantumStorageTestHarness.newController();
        var proxy = QuantumStorageTestHarness.newProxy();
        TestHolder ctrlHolder = world.place(ctrlPos, controller);
        world.place(ctrlPos.west(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        world.place(new BlockPos(16, 64, 15), QuantumStorageTestHarness.newExtender());
        world.place(proxyPos, proxy);
        world.setState(proxyPos.east(), neighbor.getDefaultState());
        power(controller, ctrlHolder);
        NBTTagCompound savedCtrl = controller.writeToNBT(new NBTTagCompound());
        world.fireChunkUnload(1, 0); world.setChunkLoaded(1, 0, false);
        world.fireChunkUnload(0, 0); TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
        neighbor.onNeighborChangeCalls = 0;
        var reloaded = QuantumStorageTestHarness.newController();
        reloaded.readFromNBT(savedCtrl);
        TestHolder reloadedHolder = world.place(ctrlPos, reloaded);
        reloaded.onLoad(); world.failOnUnloadedAccess = true;
        reloadedHolder.setTimer(1L); reloaded.update();
        assertEquals(1, neighbor.onNeighborChangeCalls);
        assertTrue(proxy.isConnected());
    }

    @Test
    void proxyCachedHandlersRevokeOnControllerUnloadWithoutInvokingControllerDelegates() {
        TrackingController controller = new TrackingController();
        MetaTileEntityQuantumProxy proxy = setupPoweredProxy(controller, new BlockPos(15, 64, 0), "proxy_unload_water");
        IItemHandler items = proxy.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        var fluids = (IMultipleTankHandler) proxy.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null);
        assertNotNull(items); assertNotNull(fluids);
        IMultipleTankHandler.ITankEntry entry = fluids.getTankAt(0);
        IFluidTankProperties prop = fluids.getTankProperties()[0];
        world.fireChunkUnload(0, 0); world.evictChunk(0, 0); world.failOnUnloadedAccess = true;
        controller.resetCounts();
        assertNull(proxy.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null));
        assertNull(proxy.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null));
        assertNull(proxy.getCachedController());
        assertProxyHandlesRevoked(items, fluids, entry, prop);
        assertEquals(0, controller.backingCalls + controller.queryCalls + controller.generationCalls);
        assertSame(MetaTileEntityQuantumStorageController.EMPTY_ITEM, controller.getBackingItemHandler());
        assertSame(MetaTileEntityQuantumStorageController.EMPTY_TANK, controller.getBackingFluidHandler());
    }

    @Test
    void proxyDisconnectClearsLambdaControllerReferenceAcrossReconnect() {
        TrackingController controller = new TrackingController();
        MetaTileEntityQuantumProxy proxy = setupPoweredProxy(controller, new BlockPos(4, 64, 4), "proxy_disc_water");
        IItemHandler oldItems = proxy.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        var oldFluids = (IMultipleTankHandler) proxy.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null);
        assertNotNull(oldItems); assertNotNull(oldFluids);
        IMultipleTankHandler.ITankEntry oldEntry = oldFluids.getTankAt(0);
        IFluidTankProperties oldProp = oldFluids.getTankProperties()[0];
        proxy.setDisconnected(); assertFalse(proxy.isConnected()); controller.rebuildNetwork();
        assertTrue(proxy.isConnected() && controller.isActiveMember(proxy.getPos()) && controller.isPowered());
        controller.resetCounts();
        assertProxyHandlesRevoked(oldItems, oldFluids, oldEntry, oldProp);
        assertEquals(0, controller.onlineCalls + controller.backingCalls + controller.queryCalls + controller.generationCalls);
        IItemHandler freshItems = proxy.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        assertNotNull(freshItems); assertEquals(2, freshItems.getSlots());
    }

    @Test
    void notifyCapabilityNeighborsSkipsRedstoneDiodeAcrossChunkBorder() {
        BlockPos selfPos = new BlockPos(14, 64, 8), comparatorPos = new BlockPos(15, 64, 8);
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

    private void power(MetaTileEntityQuantumStorageController controller, TestHolder holder) {
        controller.onPlacement(null); holder.setTimer(0L); controller.update();
    }

    private MetaTileEntityQuantumProxy setupPoweredProxy(TrackingController controller, BlockPos ctrlPos, String fluidName) {
        var tank = QuantumStorageTestHarness.newTank();
        var proxy = QuantumStorageTestHarness.newProxy();
        TestHolder ctrlHolder = world.place(ctrlPos, controller);
        world.place(ctrlPos.west(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        world.place(ctrlPos.north(), QuantumStorageTestHarness.newChest());
        world.place(ctrlPos.south(), tank);
        world.place(ctrlPos.east(), proxy);
        power(controller, ctrlHolder);
        tank.getTypeValue().fill(new FluidStack(RecipeUnitTestFixtures.testFluid(fluidName), 1000), true);
        return proxy;
    }

    private static void assertProxyHandlesRevoked(IItemHandler items, IMultipleTankHandler fluids,
                                                  IMultipleTankHandler.ITankEntry entry, IFluidTankProperties prop) {
        assertEquals(0, items.getSlots());
        assertTrue(items.extractItem(0, 1, false).isEmpty());
        assertEquals(1, items.insertItem(0, new ItemStack(Items.IRON_INGOT, 1), false).getCount());
        assertEquals(0, fluids.getTanks() + fluids.getTankProperties().length);
        assertNull(fluids.drain(100, true));
        assertNull(entry.getFluid());
        assertNull(prop.getContents());
        assertFalse(prop.canFill() || prop.canDrain());
    }

    private static final class TrackingController extends MetaTileEntityQuantumStorageController {
        int onlineCalls, backingCalls, queryCalls, generationCalls;
        private TrackingController() { super(new ResourceLocation("gregtech", "test_tracking_quantum_controller")); }
        void resetCounts() { onlineCalls = backingCalls = queryCalls = generationCalls = 0; }
        @Override public boolean isQuantumOnline() { onlineCalls++; return super.isQuantumOnline(); }
        @Override public boolean isPowered() { queryCalls++; return super.isPowered(); }
        @Override public boolean isActiveMember(@NotNull BlockPos pos) { queryCalls++; return super.isActiveMember(pos); }
        @Override IItemHandlerModifiable getBackingItemHandler() { backingCalls++; return super.getBackingItemHandler(); }
        @Override IMultipleTankHandler getBackingFluidHandler() { backingCalls++; return super.getBackingFluidHandler(); }
        @Override int getHandlerGeneration() { generationCalls++; return super.getHandlerGeneration(); }
    }
    private static final class TrackingNeighborBlock extends Block {
        int onNeighborChangeCalls;
        private TrackingNeighborBlock() { super(Material.IRON); }
        @Override public void onNeighborChange(IBlockAccess w, BlockPos p, BlockPos n) { onNeighborChangeCalls++; }
    }
    private static final class TrackingComparatorBlock extends BlockRedstoneComparator {
        int onNeighborChangeCalls;
        private TrackingComparatorBlock() { super(false); }
        @Override public void onNeighborChange(IBlockAccess w, BlockPos p, BlockPos n) { onNeighborChangeCalls++; }
    }
}
