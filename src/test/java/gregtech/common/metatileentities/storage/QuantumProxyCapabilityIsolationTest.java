package gregtech.common.metatileentities.storage;

import gregtech.api.capability.DualHandler;
import gregtech.api.capability.IFilter;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.IMultipleTankHandler.ITankEntry;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityEnergyHatch;
import gregtech.testutil.HeadlessMteTestExtension;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.chest;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.controller;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.hatch;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.id;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.withCapabilities;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumProxyCapabilityIsolationTest {

    private static final BlockPos OWNER = new BlockPos(14, 64, 20);
    private static final BlockPos PROXY = OWNER.east(2);
    private static final BlockPos BRIDGE = OWNER.east();
    private static final BlockPos CHEST = OWNER.west();
    private static final BlockPos TANK = OWNER.north();

    private final QuantumStorageBoundaryAndOwnershipTest.TestWorld world =
            new QuantumStorageBoundaryAndOwnershipTest.TestWorld();
    @AfterEach
    void disposeWorld() {
        world.dispose();
    }

    @Test
    void cachedViewsCannotReachReplacementStorageAfterTheBridgeIsRemoved() {
        withCapabilities(() -> {
            var network = new Network();
            var cached = new CachedViews(network.proxy);
            var saved = cached.entry.serializeNBT();
            world.remove(BRIDGE);
            world.remove(CHEST);
            world.remove(TANK);
            var chest = world.place(CHEST, chest());
            var tank = world.place(TANK, tank());
            network.owner.rebuildNetwork();
            assertTrue(network.owner.isPowered());
            assertTrue(chest.getTypeValue().insertItem(0, diamonds(), false).isEmpty());
            assertEquals(600, tank.getTypeValue().fill(water(), true));
            cached.assertOffline();
            cached.entry.deserializeNBT(saved);
            assertEquals(3, chest.getTypeValue().getStackInSlot(0).getCount());
            assertEquals(600, tank.getTypeValue().getFluidAmount());
        });
    }

    @Test
    void cachedViewsRetireWhenTheProxyChunkUnloads() {
        withCapabilities(() -> {
            var network = new Network();
            var cached = new CachedViews(network.proxy);
            var finishUnload = world.deferUnload(PROXY);
            assertTrue(network.proxy.isQuantumOnline());
            cached.assertOffline();
            finishUnload.run();
            assertTrue(network.proxy.isValid());
            assertFalse(network.proxy.isQuantumOnline());
            cached.assertOffline();
            assertTrue(network.owner.isPowered());
        });
    }

    @Test
    void cachedViewsRetireWhenTheProxyIsReplacedAtTheSamePosition() {
        withCapabilities(() -> {
            var network = new Network();
            var cached = new CachedViews(network.proxy);
            var replacement = world.place(PROXY, new MetaTileEntityQuantumProxy(id("replacement_proxy")));
            assertTrue(network.proxy.isQuantumOnline());
            cached.assertOffline();
            network.owner.rebuildNetwork();
            assertSame(network.owner, replacement.getQuantumController());
            assertTrue(new CachedViews(replacement).items.getSlots() > 0);
            cached.assertOffline();
        });
    }

    @Test
    void reconnectingTheSameProxyToAnotherControllerDoesNotReviveOldViews() {
        withCapabilities(() -> {
            var network = new Network();
            var cached = new CachedViews(network.proxy);
            world.remove(BRIDGE);
            var nextPos = PROXY.east();
            var next = world.place(nextPos, controller());
            world.place(nextPos.up(), hatch()).getTypeValue().insertEnergy(2000);
            world.place(nextPos.east(), chest());
            world.place(nextPos.north(), tank());
            next.update();
            assertSame(next, network.proxy.getQuantumController());
            assertTrue(new CachedViews(network.proxy).items.getSlots() > 0);
            cached.assertOffline();
            assertEquals(0, next.getHandler().getStackInSlot(0).getCount());
            assertEquals(0, next.getHandler().getTankAt(0).getFluidAmount());
        });
    }

    @Test
    void viewsTransferItemAndFluidWhenPoweredAndBecomeEmptyWhenPowerStops() {
        withCapabilities(() -> {
            var network = new Network();
            var cached = new CachedViews(network.proxy);
            var sameProxy = new CachedViews(network.proxy);
            assertSame(cached.items, sameProxy.items);
            assertSame(cached.fluids, sameProxy.fluids);
            assertSame(cached.dual, sameProxy.dual);
            assertNotSame(network.owner.getHandler(), cached.dual);
            assertTrue(cached.items.insertItem(0, diamonds(), false).isEmpty());
            assertEquals(3, cached.dual.getItemDelegate().extractItem(0, 3, false).getCount());
            assertEquals(600, cached.fluids.fill(water(), true));
            assertEquals(600, cached.property.getContents().amount);
            assertEquals(600, cached.entry.getDelegate().drain(600, true).amount);
            network.energy.getTypeValue().removeEnergy(network.energy.getTypeValue().getEnergyStored());
            world.tick(OWNER, 10);
            assertFalse(network.owner.isPowered());
            cached.assertOffline();
        });
    }
    private final class Network {
        final MetaTileEntityQuantumStorageController owner = world.place(OWNER, controller());
        final MetaTileEntityQuantumProxy proxy = world.place(PROXY, new MetaTileEntityQuantumProxy(id("proxy")));
        final MetaTileEntityEnergyHatch energy = world.place(OWNER.up(), hatch());

        private Network() {
            world.place(BRIDGE, new MetaTileEntityQuantumExtender(id("bridge")));
            world.place(CHEST, chest());
            world.place(TANK, tank());
            energy.getTypeValue().insertEnergy(2000);
            owner.update();
            assertTrue(owner.isPowered());
            assertSame(owner, proxy.getQuantumController());
        }
    }
    private static final class CachedViews {
        final IItemHandlerModifiable items;
        final IMultipleTankHandler fluids;
        final DualHandler dual;
        final IFluidTankProperties property;
        final ITankEntry entry;
        final IFilter<FluidStack> filter;

        private CachedViews(MetaTileEntityQuantumProxy proxy) {
            items = (IItemHandlerModifiable) proxy.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
            fluids = (IMultipleTankHandler) proxy.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null);
            dual = proxy.getTypeValue();
            entry = dual.getFluidDelegate().getTankAt(0);
            filter = entry.getFilter();
            property = fluids.getTankProperties()[0];
        }

        void assertOffline() {
            assertEquals(0, items.getSlots());
            assertTrue(items.extractItem(0, 3, false).isEmpty());
            ItemStack stack = diamonds();
            assertSame(stack, items.insertItem(0, stack, false));
            dual.getItemDelegate().setStackInSlot(0, stack);
            assertTrue(dual.getStackInSlot(0).isEmpty());
            assertEquals(0, fluids.getTanks());
            assertEquals(0, fluids.getTankProperties().length);
            assertEquals(0, fluids.fill(water(), true));
            assertNull(fluids.drain(water(), true));
            assertEquals(0, entry.getParent().getTanks());
            assertEquals(0, entry.getDelegate().fill(water(), true));
            assertNull(entry.drain(600, true));
            assertTrue(entry.serializeNBT().isEmpty());
            assertFalse(filter.test(water()));
            assertNull(property.getContents());
            assertFalse(property.canFill());
        }
    }

    private static MetaTileEntityQuantumTank tank() { return new MetaTileEntityQuantumTank(id("tank"), 1, 10000); }
    private static ItemStack diamonds() { return new ItemStack(Items.DIAMOND, 3); }
    private static FluidStack water() { return new FluidStack(FluidRegistry.WATER, 600); }
}
