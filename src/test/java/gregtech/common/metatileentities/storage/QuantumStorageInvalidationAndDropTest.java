package gregtech.common.metatileentities.storage;

import gregtech.api.capability.IQuantumStorage;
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
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumStorageInvalidationAndDropTest {

    private static final BlockPos CTRL_POS = new BlockPos(15, 64, 0);
    private QuantumTestWorld world;

    @BeforeEach
    void setUp() {
        world = new QuantumTestWorld();
    }

    @AfterEach
    void tearDown() {
        if (world != null) world.cleanup();
    }

    @Test
    void directTileEntityInvalidateOnEnergyHatchCutsGhostEuImmediately() {
        var controller = QuantumStorageTestHarness.newController();
        var hatch = QuantumStorageTestHarness.newEnergyHatch(10_000L);
        TestHolder ctrlHolder = world.place(CTRL_POS, controller);
        world.place(CTRL_POS.west(), QuantumStorageTestHarness.newChest());
        TestHolder hatchHolder = world.place(CTRL_POS.east(), hatch);
        controller.onPlacement(null);
        ctrlHolder.setTimer(0L);
        controller.update();
        assertTrue(controller.isPowered());
        IItemHandler ctrlItems = controller.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        assertNotNull(ctrlItems);
        long euAfterPower = hatch.getEnergyContainer().getEnergyStored();

        hatchHolder.invalidate();
        assertEquals(0, ctrlItems.getSlots());

        ctrlHolder.setTimer(1L);
        controller.update();
        assertFalse(controller.isPowered());
        assertFalse(controller.isActiveMember(CTRL_POS.east()));
        ctrlHolder.setTimer(10L);
        controller.update();
        assertEquals(0L, hatch.getEnergyContainer().getEnergyStored());
        assertEquals(euAfterPower,
                hatch.writeToNBT(new NBTTagCompound()).getCompoundTag("EnergyContainer").getLong("EnergyStored"));
    }

    @Test
    void directTileEntityInvalidateOnChestDetachesWithoutAffectingChunkUnloadPersistence() {
        var controller = QuantumStorageTestHarness.newController();
        var chestLocal = QuantumStorageTestHarness.newChest();
        var chestRemote = QuantumStorageTestHarness.newChest();
        TestHolder ctrlHolder = world.place(CTRL_POS, controller);
        world.place(CTRL_POS.south(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        TestHolder localHolder = world.place(CTRL_POS.west(), chestLocal);
        TestHolder remoteHolder = world.place(CTRL_POS.east(), chestRemote);
        controller.onPlacement(null);
        ctrlHolder.setTimer(0L);
        controller.update();
        IItemHandler ctrlItems = controller.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        assertNotNull(ctrlItems);

        localHolder.invalidate();
        assertEquals(0, ctrlItems.getSlots());
        ctrlHolder.setTimer(1L);
        controller.update();
        assertFalse(controller.isActiveMember(CTRL_POS.west()));
        assertEquals(1, controller.getCount(IQuantumStorage.Type.ITEM));

        world.fireChunkUnload(1, 0);
        remoteHolder.invalidate();
        NBTTagCompound saved = controller.writeToNBT(new NBTTagCompound());
        assertEquals(2, saved.getTagList("StorageInstances", 4).tagCount());
    }

    @Test
    void postRemovalWriteItemStackDataPreservesChestPartialStackAndTankFluid() {
        Fluid oil = RecipeUnitTestFixtures.testFluid("quantum_drop_oil");
        var chest = QuantumStorageTestHarness.newChest();
        var tank = QuantumStorageTestHarness.newTank();
        TestHolder chestHolder = world.place(CTRL_POS.west(), chest);
        TestHolder tankHolder = world.place(CTRL_POS.east(), tank);
        assertTrue(chest.getCombinedInventory().insertItem(1, new ItemStack(Items.IRON_INGOT, 32), false).isEmpty());
        chest.getExportItems().setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 12));
        assertEquals(5000, tank.getTypeValue().fill(new FluidStack(oil, 5000), true));

        chest.onRemoval();
        chestHolder.invalidate();
        tank.onRemoval();
        tankHolder.invalidate();

        NBTTagCompound chestDrop = new NBTTagCompound();
        NBTTagCompound tankDrop = new NBTTagCompound();
        chest.writeItemStackData(chestDrop);
        tank.writeItemStackData(tankDrop);

        var restoredChest = QuantumStorageTestHarness.newChest();
        restoredChest.initFromItemStackData(chestDrop);
        assertEquals(32, restoredChest.getCombinedInventory().getStackInSlot(1).getCount());
        assertEquals(12, restoredChest.getExportItems().getStackInSlot(0).getCount());
        assertEquals(0, chest.writeToNBT(new NBTTagCompound()).getTagList("ExportInventory", 10).tagCount());

        var restoredTank = QuantumStorageTestHarness.newTank();
        restoredTank.initFromItemStackData(tankDrop);
        assertEquals(5000, restoredTank.getTypeValue().getFluidAmount());
    }
}
