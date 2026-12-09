package gregtech.common.metatileentities.storage;

import gregtech.api.metatileentity.multiblock.MultiblockStructureAssembler;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityEnergyHatch;
import gregtech.common.metatileentities.storage.QuantumStorageBoundaryAndOwnershipTest.TestWorld;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.withSettings;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumStorageUnloadConservationTest {

    static final BlockPos CONTROLLER = new BlockPos(15, 64, 5);
    static final BlockPos EAST = CONTROLLER.east();
    private final TestWorld world = new TestWorld();
    private final MetaTileEntityQuantumStorageController controller = controller();

    @AfterEach
    void disposeWorld() {
        world.dispose();
    }

    @Test
    void boxUnloadPreservesTenDiamondsAndRebindsTheExistingCapability() {
        withCapabilities(() -> {
            var chest = world.place(EAST, chest());
            world.place(CONTROLLER.west(), chest());
            power(CONTROLLER.up(), 2000);
            int chestSlots = chest.getTypeValue().getSlots();
            assertTrue(chest.getTypeValue().insertItem(0, new ItemStack(Items.DIAMOND, 10), false).isEmpty());
            IItemHandler cached = controller.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.WEST);
            assertNotNull(cached);
            assertEquals(2 * chestSlots, cached.getSlots());
            NBTTagCompound saved = chest.writeToNBT(new NBTTagCompound());
            world.unload(EAST);
            assertTrue(chest.isValid());
            assertFalse(chest.isQuantumOnline());
            assertEquals(chestSlots, cached.getSlots());
            assertEquals(chestSlots, controller.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null).getSlots());
            for (int slot = 0; slot < 2 * chestSlots; slot++) assertTrue(cached.extractItem(slot, 10, false).isEmpty());
            assertEquals(10, itemCount(chest.getTypeValue()));
            var reloaded = world.reload(EAST, chest(), saved);
            assertSame(reloaded, controller.getStorage(EAST));
            assertEquals(2 * chestSlots, cached.getSlots());
            assertEquals(10, itemCount(cached));
        });
    }

    @Test
    void fourTankUnloadRetiresEachEntryWithoutLosingFluidOrMixingSlots() {
        withCapabilities(() -> {
            var tank = world.place(EAST, new MetaTileEntityQuantumMultiTank(id("multi_tank"), 1, 10000));
            power(CONTROLLER.up(), 2000);
            var cached = controller.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null);
            var view = controller.getHandler().getFluidDelegate();
            assertEquals(4, view.getTanks());
            for (int slot = 0; slot < 4; slot++) {
                var tag = new NBTTagCompound();
                tag.setInteger("Slot", slot + 1);
                assertEquals(600 + slot, cached.fill(new FluidStack(FluidRegistry.WATER, 600 + slot, tag), true));
            }
            var delegate = view.getTankAt(0).getDelegate();
            var property = cached.getTankProperties()[0];
            tank.setLocked(true);
            var saved = tank.writeToNBT(new NBTTagCompound());
            var exposedTag = view.getTankAt(0).serializeNBT().getCompoundTag("Tag");
            world.unload(EAST);
            exposedTag.removeTag("Slot");
            assertEquals(1, tank.getTypeValue().getTankAt(0).getFluid().tag.getInteger("Slot"));
            assertTrue(tank.isValid());
            assertNull(cached.drain(600, true));
            assertNull(controller.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null));
            assertNull(delegate.drain(600, true));
            assertNull(property.getContents());
            world.reload(EAST, new MetaTileEntityQuantumMultiTank(id("multi_tank"), 1, 10000), saved);
            for (int slot = 0; slot < 4; slot++) assertEquals(600 + slot, view.getTankAt(slot).getFluidAmount());
            assertFalse(view.getTankAt(0).getFilter().test(new FluidStack(FluidRegistry.WATER, 1)));
        });
    }

    @Test
    void energyHatchUnloadStopsPowerAndRetainsItsEuUntilTheNewHatchLoads() {
        var hatch = power(EAST, 2000);
        assertEquals(1999, hatch.getTypeValue().getEnergyStored());
        NBTTagCompound saved = hatch.writeToNBT(new NBTTagCompound());
        var finishUnload = world.deferUnload(EAST);
        assertTrue(hatch.isQuantumOnline());
        world.tick(CONTROLLER, 20);
        assertFalse(controller.isPowered());
        assertEquals(1999, hatch.getTypeValue().getEnergyStored());
        var rebooted = world.reload(EAST, hatch(), saved);
        finishUnload.run();
        assertTrue(hatch.isValid());
        assertFalse(hatch.isQuantumOnline());
        world.tick(CONTROLLER, 10);
        assertTrue(controller.isPowered());
        assertEquals(1998, rebooted.getTypeValue().getEnergyStored());
        assertEquals(1999, hatch.getTypeValue().getEnergyStored());
    }

    @Test
    void cachedControllerViewsFollowPowerAndBecomeEmptyOnRemoval() {
        withCapabilities(() -> {
            world.place(EAST, chest());
            world.place(CONTROLLER.west(), tank());
            var hatch = power(CONTROLLER.up(), 2000);
            var handler = controller.getHandler();
            var items = handler.getItemDelegate();
            var fluids = handler.getFluidDelegate();
            assertNotSame(handler, items);
            assertNotSame(handler, fluids);
            assertNotSame(items, fluids);
            var owners = new HashMap<>();
            MultiblockStructureAssembler.registerAbilityOwner(owners, handler, controller);
            assertSame(controller, owners.get(items));
            assertSame(controller, owners.get(fluids));

            hatch.getTypeValue().removeEnergy(hatch.getTypeValue().getEnergyStored());
            world.tick(CONTROLLER, 10);
            assertOfflineViews();
            hatch.getTypeValue().insertEnergy(2000);
            world.tick(CONTROLLER, 10);
            assertTrue(items.getSlots() > 0);
            assertEquals(1, fluids.getTanks());
            controller.onRemoval();
            assertOfflineViews();
        });
    }

    private void assertOfflineViews() {
        assertEquals(0, controller.getHandler().getSlots());
        assertEquals(0, controller.getHandler().getItemDelegate().getSlots());
        assertEquals(0, controller.getHandler().getFluidDelegate().getTanks());
        assertNull(controller.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null));
        assertNull(controller.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null));
    }

    private MetaTileEntityEnergyHatch power(BlockPos pos, long energy) {
        world.place(CONTROLLER, controller);
        var hatch = world.place(pos, hatch());
        hatch.getTypeValue().insertEnergy(energy);
        controller.update();
        assertTrue(controller.isPowered());
        return hatch;
    }

    static ResourceLocation id(String path) { return new ResourceLocation("gregtech", "test_quantum_" + path); }
    static MetaTileEntityQuantumStorageController controller() { return new MetaTileEntityQuantumStorageController(id("controller")); }
    static MetaTileEntityQuantumChest chest() { return new MetaTileEntityQuantumChest(id("chest"), 1, 100000); }
    private static MetaTileEntityQuantumTank tank() { return new MetaTileEntityQuantumTank(id("tank"), 1, 10000); }
    static MetaTileEntityEnergyHatch hatch() { return new MetaTileEntityEnergyHatch(id("hatch"), 2, 2, false); }

    private static int itemCount(IItemHandler handler) {
        int count = 0;
        for (int slot = 0; slot < handler.getSlots(); slot++) count += handler.getStackInSlot(slot).getCount();
        return count;
    }

    @SuppressWarnings("unchecked")
    static void withCapabilities(Runnable test) {
        var item = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
        var fluid = CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY;
        try {
            CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = mock(Capability.class, withSettings().mockMaker("mock-maker-inline"));
            CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = mock(Capability.class, withSettings().mockMaker("mock-maker-inline"));
            test.run();
        } finally {
            CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = item;
            CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = fluid;
        }
    }
}
