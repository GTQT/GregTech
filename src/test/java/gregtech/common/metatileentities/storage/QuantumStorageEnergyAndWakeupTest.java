package gregtech.common.metatileentities.storage;

import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.IQuantumController;
import gregtech.api.capability.IQuantumStorage;
import gregtech.api.capability.impl.EnergyContainerHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.TestHolder;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumStorageEnergyAndWakeupTest {

    private static final BlockPos CTRL_POS = new BlockPos(15, 64, 0);
    private final QuantumTestWorld world = new QuantumTestWorld();

    @AfterEach
    void tearDown() {
        world.cleanup();
    }

    @Test
    void energyHatchUnloadCutsEuImmediatelyAndDropsPowerOffModTenTick() {
        var controller = QuantumStorageTestHarness.newController();
        var hatch = QuantumStorageTestHarness.newEnergyHatch(10_000L);
        TestHolder ctrlHolder = world.place(CTRL_POS, controller);
        world.place(CTRL_POS.west(), QuantumStorageTestHarness.newChest());
        world.place(CTRL_POS.east(), hatch);
        controller.onPlacement(null);
        ctrlHolder.setTimer(0L);
        controller.update();
        assertTrue(controller.isPowered());
        long euAfterPower = hatch.getEnergyContainer().getEnergyStored();

        world.fireChunkUnload(1, 0);
        world.setChunkLoaded(1, 0, false);
        world.failOnUnloadedAccess = true;
        ctrlHolder.setTimer(3L);
        controller.update();

        assertFalse(controller.isPowered());
        assertNull(controller.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null));
        assertEquals(euAfterPower, hatch.getEnergyContainer().getEnergyStored());
    }

    @Test
    void unloadingOneOfTwoEnergyHatchesDrainsOnlyOnlineHatchAndKeepsPower() {
        var controller = QuantumStorageTestHarness.newController();
        var hatchLocal = QuantumStorageTestHarness.newEnergyHatch(10_000L);
        var hatchRemote = QuantumStorageTestHarness.newEnergyHatch(10_000L);
        TestHolder ctrlHolder = world.place(CTRL_POS, controller);
        world.place(CTRL_POS.west(), hatchLocal);
        world.place(CTRL_POS.east(), hatchRemote);
        controller.onPlacement(null);
        ctrlHolder.setTimer(0L);
        controller.update();
        long localBefore = hatchLocal.getEnergyContainer().getEnergyStored();
        long remoteBefore = hatchRemote.getEnergyContainer().getEnergyStored();

        world.fireChunkUnload(1, 0);
        world.setChunkLoaded(1, 0, false);
        world.failOnUnloadedAccess = true;
        ctrlHolder.setTimer(10L);
        controller.update();

        assertTrue(controller.isPowered());
        assertEquals(remoteBefore, hatchRemote.getEnergyContainer().getEnergyStored());
        assertTrue(hatchLocal.getEnergyContainer().getEnergyStored() < localBefore);
    }

    @Test
    void addonEnergyStorageWithoutOnChunkUnloadingOverrideIsStillCutOffByRegistry() {
        var controller = QuantumStorageTestHarness.newController();
        var addonEnergy = new PassiveAddonEnergyStorage(10_000L);
        TestHolder ctrlHolder = world.place(CTRL_POS, controller);
        world.place(CTRL_POS.east(), addonEnergy);
        controller.onPlacement(null);
        ctrlHolder.setTimer(0L);
        controller.update();
        assertTrue(controller.isPowered());
        long euBeforeUnload = addonEnergy.energy.getEnergyStored();

        world.fireChunkUnload(1, 0);
        world.setChunkLoaded(1, 0, false);
        ctrlHolder.setTimer(1L);
        controller.update();

        assertFalse(controller.isPowered());
        assertEquals(euBeforeUnload, addonEnergy.energy.getEnergyStored());
    }

    @Test
    void memberOnLoadWakesControllerPurelyInMemoryWithoutGetTileEntityCalls() {
        var controller = QuantumStorageTestHarness.newController();
        TestHolder ctrlHolder = world.place(CTRL_POS, controller);
        controller.onLoad();
        ctrlHolder.setTimer(1L);
        controller.update();

        var freshChest = QuantumStorageTestHarness.newChest();
        var boundChest = QuantumStorageTestHarness.newChest();
        world.place(CTRL_POS.west(), freshChest);
        world.place(CTRL_POS.north(), boundChest);
        boundChest.setConnected(controller);
        world.getTileEntityCalls = 0;

        freshChest.onLoad();
        boundChest.onLoad();
        controller.onLoad();
        assertEquals(0, world.getTileEntityCalls);

        ctrlHolder.setTimer(2L);
        controller.update();
        assertTrue(controller.isActiveMember(CTRL_POS.west()));
        assertTrue(controller.isActiveMember(CTRL_POS.north()));
    }

    @Test
    void unrelatedThreeByThreeChunkLoadOrUnloadCausesZeroBlackout() {
        Fluid steam = RecipeUnitTestFixtures.testFluid("quantum_zero_blackout_steam");
        var controller = QuantumStorageTestHarness.newController();
        var chest = QuantumStorageTestHarness.newChest();
        var tank = QuantumStorageTestHarness.newTank();
        TestHolder ctrlHolder = world.place(CTRL_POS, controller);
        world.place(CTRL_POS.west(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        world.place(CTRL_POS.north(), chest);
        world.place(CTRL_POS.south(), tank);
        controller.onPlacement(null);
        ctrlHolder.setTimer(0L);
        controller.update();
        assertTrue(chest.getCombinedInventory().insertItem(1, new ItemStack(Items.IRON_INGOT, 8), false).isEmpty());
        assertEquals(2000, tank.getTypeValue().fill(new FluidStack(steam, 2000), true));

        IItemHandler items = controller.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        var fluids = (IMultipleTankHandler) controller.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null);
        assertNotNull(items);
        assertNotNull(fluids);
        IMultipleTankHandler.ITankEntry entry = fluids.getTankAt(0);
        IFluidTankProperties prop = fluids.getTankProperties()[0];

        world.fireChunkLoad(1, 1);
        assertEquals(2, items.getSlots());
        assertEquals(8, items.getStackInSlot(1).getCount());
        assertEquals(2000, entry.getFluidAmount());
        assertNotNull(prop.getContents());

        ctrlHolder.setTimer(1L);
        controller.update();
        assertEquals(2000, entry.getFluidAmount());
        world.fireChunkUnload(1, 1);
        world.setChunkLoaded(1, 1, false);
        assertEquals(2, items.getSlots());
        assertEquals(2000, entry.getFluidAmount());
        assertNotNull(prop.getContents());
    }

    private static final class PassiveAddonEnergyStorage extends MetaTileEntity
            implements IQuantumStorage<IEnergyContainer> {
        private final EnergyContainerHandler energy;
        private BlockPos controllerPos;
        private PassiveAddonEnergyStorage(long initialEu) {
            super(new ResourceLocation("gregtech", "test_addon_quantum_energy"));
            this.energy = new EnergyContainerHandler(this, 100_000L, 32L, 2L, 0L, 0L);
            this.energy.setEnergyStored(initialEu);
        }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) { return new PassiveAddonEnergyStorage(0L); }
        @Override public Type getType() { return Type.ENERGY; }
        @Override public void setConnected(IQuantumController controller) { this.controllerPos = controller.getPos(); }
        @Override public void setDisconnected() { this.controllerPos = null; }
        @Override public BlockPos getControllerPos() { return controllerPos; }
        @Override public @Nullable IQuantumController getQuantumController() { return null; }
        @Override public IEnergyContainer getTypeValue() { return energy; }
    }
}
