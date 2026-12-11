package gregtech.common.metatileentities.storage;

import gregtech.api.capability.IMultipleTankHandler;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.TestHolder;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumStorageUnloadConservationTest {

    private static final BlockPos CTRL_POS = new BlockPos(15, 64, 0);
    private QuantumTestWorld world;

    @BeforeEach void setUp() { world = new QuantumTestWorld(); }
    @AfterEach void tearDown() { if (world != null) world.cleanup(); }

    @Test
    void chestUnloadBlocksCachedControllerProxyAndDirectHandlesBeforeSave() {
        var controller = QuantumStorageTestHarness.newController();
        var chest = QuantumStorageTestHarness.newChest();
        var proxy = QuantumStorageTestHarness.newProxy();
        TestHolder ctrlHolder = world.place(CTRL_POS, controller);
        world.place(CTRL_POS.west(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        world.place(CTRL_POS.south(), proxy);
        world.place(CTRL_POS.east(), chest);
        controller.onPlacement(null);
        ctrlHolder.setTimer(0L);
        controller.update();

        IItemHandler ctrlItems = controller.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        IItemHandler proxyItems = proxy.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        IItemHandlerModifiable directExport = chest.getExportItems();
        IItemHandlerModifiable directImport = chest.getImportItems();
        IItemHandler directCombined = chest.getCombinedInventory();
        assertNotNull(ctrlItems);
        assertNotNull(proxyItems);
        assertTrue(directCombined.insertItem(1, new ItemStack(Items.IRON_INGOT, 32), false).isEmpty());
        directExport.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 4));
        directImport.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 2));

        world.fireChunkUnload(1, 0);
        assertEquals(0, ctrlItems.getSlots());
        assertEquals(0, proxyItems.getSlots());
        assertTrue(ctrlItems.extractItem(0, 64, false).isEmpty());
        assertTrue(proxyItems.extractItem(0, 64, false).isEmpty());
        assertTrue(directCombined.getStackInSlot(1).isEmpty());
        assertTrue(directCombined.extractItem(1, 64, false).isEmpty());
        assertEquals(8, directCombined.insertItem(1, new ItemStack(Items.IRON_INGOT, 8), false).getCount());
        assertTrue(directExport.getStackInSlot(0).isEmpty() && directExport.extractItem(0, 64, false).isEmpty());
        directExport.setStackInSlot(0, ItemStack.EMPTY);
        assertTrue(directImport.getStackInSlot(0).isEmpty() && directImport.extractItem(0, 64, false).isEmpty());
        directImport.setStackInSlot(0, ItemStack.EMPTY);

        NBTTagCompound saved = chest.writeToNBT(new NBTTagCompound());
        var reloaded = QuantumStorageTestHarness.newChest();
        reloaded.readFromNBT(saved);
        assertEquals(32, reloaded.getCombinedInventory().getStackInSlot(1).getCount());
        assertEquals(4, reloaded.getExportItems().getStackInSlot(0).getCount());
        assertEquals(2, reloaded.getImportItems().getStackInSlot(0).getCount());
    }

    @Test
    void tankUnloadBlocksCachedFluidHandlesEntriesPropertiesAndPreservesNbt() {
        Fluid water = RecipeUnitTestFixtures.testFluid("quantum_unload_water");
        var controller = QuantumStorageTestHarness.newController();
        var tank = QuantumStorageTestHarness.newTank();
        var proxy = QuantumStorageTestHarness.newProxy();
        TestHolder ctrlHolder = world.place(CTRL_POS, controller);
        world.place(CTRL_POS.west(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        world.place(CTRL_POS.south(), proxy);
        world.place(CTRL_POS.east(), tank);
        controller.onPlacement(null);
        ctrlHolder.setTimer(0L);
        controller.update();

        var ctrlFluid = (IMultipleTankHandler) controller.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null);
        var proxyFluid = (IMultipleTankHandler) proxy.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null);
        IFluidHandler directFluid = tank.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null);
        assertNotNull(ctrlFluid);
        assertNotNull(proxyFluid);
        assertNotNull(directFluid);
        assertEquals(4000, ctrlFluid.fill(new FluidStack(water, 4000), true));
        IMultipleTankHandler.ITankEntry ctrlEntry = ctrlFluid.getTankAt(0);
        IFluidTankProperties ctrlProp = ctrlFluid.getTankProperties()[0];
        IMultipleTankHandler.ITankEntry proxyEntry = proxyFluid.getTankAt(0);
        IFluidTankProperties proxyProp = proxyFluid.getTankProperties()[0];
        IFluidTankProperties directProp = directFluid.getTankProperties()[0];

        world.fireChunkUnload(1, 0);
        assertEquals(0, ctrlFluid.getTanks());
        assertEquals(0, proxyFluid.getTanks());
        assertNull(ctrlFluid.drain(1000, true));
        assertNull(proxyFluid.drain(1000, true));
        assertNull(ctrlEntry.getFluid());
        assertNull(ctrlEntry.drain(1000, true));
        assertEquals(0, ctrlEntry.fill(new FluidStack(water, 500), true));
        assertNull(ctrlProp.getContents());
        assertFalse(ctrlProp.canDrain());
        assertNull(proxyEntry.drain(1000, true));
        assertNull(proxyProp.getContents());
        assertNull(tank.getTypeValue().getFluid());
        assertEquals(0, tank.getTypeValue().getFluidAmount());
        assertEquals(0, directFluid.getTankProperties().length);
        assertNull(directFluid.drain(1000, true));
        assertEquals(0, directFluid.fill(new FluidStack(water, 500), true));
        assertNull(directProp.getContents());
        assertFalse(directProp.canFill() || directProp.canDrain());

        NBTTagCompound saved = tank.writeToNBT(new NBTTagCompound());
        FluidStack persisted = FluidStack.loadFluidStackFromNBT(saved.getCompoundTag("FluidInventory"));
        assertNotNull(persisted);
        assertEquals(4000, persisted.amount);
    }

    @Test
    void staleTankEntryAndPropertyRemainRevokedAfterControllerRebuildsWithoutUnloadedTank() {
        Fluid oil = RecipeUnitTestFixtures.testFluid("quantum_unload_oil");
        Fluid gas = RecipeUnitTestFixtures.testFluid("quantum_unload_gas");
        var controller = QuantumStorageTestHarness.newController();
        var tankLocal = QuantumStorageTestHarness.newTank();
        var tankRemote = QuantumStorageTestHarness.newTank();
        TestHolder ctrlHolder = world.place(CTRL_POS, controller);
        world.place(CTRL_POS.west(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        world.place(CTRL_POS.south(), tankLocal);
        world.place(CTRL_POS.east(), tankRemote);
        controller.onPlacement(null);
        ctrlHolder.setTimer(0L);
        controller.update();
        tankLocal.getTypeValue().fill(new FluidStack(oil, 1000), true);
        tankRemote.getTypeValue().fill(new FluidStack(gas, 2000), true);

        var ctrlFluid = (IMultipleTankHandler) controller.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null);
        assertNotNull(ctrlFluid);
        IMultipleTankHandler.ITankEntry cachedEntry = ctrlFluid.getTankAt(0);
        IFluidTankProperties cachedProp = ctrlFluid.getTankProperties()[0];

        world.fireChunkUnload(1, 0);
        world.setChunkLoaded(1, 0, false);
        ctrlHolder.setTimer(1L);
        controller.update();
        assertEquals(1, ctrlFluid.getTanks());
        assertNull(cachedEntry.getFluid());
        assertNull(cachedEntry.drain(500, true));
        assertEquals(0, cachedEntry.fill(new FluidStack(gas, 500), true));
        assertNull(cachedProp.getContents());
        assertFalse(cachedProp.canDrain());
    }

    @Test
    void controllerUnloadBlocksCachedProxyHandlesAndPreservesControllerNbt() {
        var controller = QuantumStorageTestHarness.newController();
        var chest = QuantumStorageTestHarness.newChest();
        var proxy = QuantumStorageTestHarness.newProxy();
        TestHolder ctrlHolder = world.place(CTRL_POS, controller);
        world.place(CTRL_POS.west(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        world.place(CTRL_POS.east(), proxy);
        world.place(CTRL_POS.east(2), chest);
        controller.onPlacement(null);
        ctrlHolder.setTimer(0L);
        controller.update();

        IItemHandler proxyItems = proxy.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        assertNotNull(proxyItems);
        assertTrue(chest.getCombinedInventory().insertItem(1, new ItemStack(Items.DIAMOND, 16), false).isEmpty());
        world.fireChunkUnload(0, 0);
        assertEquals(0, proxyItems.getSlots());
        assertTrue(proxyItems.extractItem(0, 16, false).isEmpty());
        assertEquals(4, proxyItems.insertItem(0, new ItemStack(Items.DIAMOND, 4), false).getCount());
        NBTTagCompound saved = controller.writeToNBT(new NBTTagCompound());
        assertTrue(saved.getBoolean("isPowered"));
        assertEquals(3, saved.getTagList("StorageInstances", 4).tagCount());
    }
}
