package gregtech.common.metatileentities.storage;

import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumStorageDirtyPersistenceTest {

    private static final ResourceLocation TEST_ID = new ResourceLocation("gregtech", "test_dirty_storage");
    private static final BlockPos POS = new BlockPos(4, 64, 4);
    private QuantumTestWorld world;
    private Fluid water;
    private Fluid lava;

    @BeforeEach void setUp() {
        world = new QuantumTestWorld();
        water = RecipeUnitTestFixtures.testFluid("dirty_persistence_water");
        lava = RecipeUnitTestFixtures.testFluid("dirty_persistence_lava");
    }

    @AfterEach void tearDown() { if (world != null) world.cleanup(); }

    @Test
    void quantumChestVirtualInsertAndExtractMarkDirty() {
        var chest = new MetaTileEntityQuantumChest(TEST_ID, 1, 128L);
        IItemHandler inv = placeCap(chest, POS, CapabilityItemHandler.ITEM_HANDLER_CAPABILITY);
        chest.getExportItems().setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        world.resetDirtyCounts();

        assertTrue(inv.insertItem(1, new ItemStack(Items.IRON_INGOT, 32), false).isEmpty());
        assertEquals(1, world.dirtyCount(POS));
        assertTrue(chest.getImportItems().insertItem(0, new ItemStack(Items.IRON_INGOT, 16), false).isEmpty());
        assertEquals(2, world.dirtyCount(POS));
        assertEquals(16, inv.extractItem(1, 16, false).getCount());
        assertEquals(3, world.dirtyCount(POS));
        assertTrue(inv.extractItem(1, -4, false).isEmpty());
        assertEquals(3, world.dirtyCount(POS));

        var reloaded = new MetaTileEntityQuantumChest(TEST_ID, 1, 128L);
        reloaded.readFromNBT(chest.writeToNBT(new NBTTagCompound()));
        assertEquals(32, reloaded.getCombinedInventory().getStackInSlot(1).getCount());
    }

    @Test
    void quantumChestSimulateAndPureVoidDoNotMarkDirty() {
        var chest = new MetaTileEntityQuantumChest(TEST_ID, 1, 64L);
        IItemHandler inv = placeCap(chest, POS, CapabilityItemHandler.ITEM_HANDLER_CAPABILITY);
        chest.getExportItems().setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        assertTrue(inv.insertItem(1, new ItemStack(Items.IRON_INGOT, 64), false).isEmpty());
        world.resetDirtyCounts();
        assertEquals(16, inv.insertItem(1, new ItemStack(Items.IRON_INGOT, 16), true).getCount());
        assertEquals(16, inv.extractItem(1, 16, true).getCount());
        assertEquals(0, world.dirtyCount(POS));

        chest.setVoiding(true);
        world.resetDirtyCounts();
        assertTrue(inv.insertItem(1, new ItemStack(Items.IRON_INGOT, 16), true).isEmpty());
        assertTrue(inv.insertItem(1, new ItemStack(Items.IRON_INGOT, 16), false).isEmpty());
        assertTrue(chest.getImportItems().insertItem(0, new ItemStack(Items.IRON_INGOT, 16), false).isEmpty());
        assertEquals(0, world.dirtyCount(POS));
        assertEquals(64, inv.getStackInSlot(1).getCount());
    }

    @Test
    void quantumTankFillDrainAndAutoLockMarkDirty() {
        var tank = new MetaTileEntityQuantumTank(TEST_ID, 1, 4000);
        IFluidHandler handler = placeCap(tank, POS, CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY);
        tank.setLocked(true);
        world.resetDirtyCounts();

        assertEquals(2000, handler.fill(new FluidStack(water, 2000), true));
        assertEquals(1, world.dirtyCount(POS));
        assertDrained(handler.drain(500, true), 500);
        assertEquals(2, world.dirtyCount(POS));
        assertDrained(handler.drain(new FluidStack(water, 500), true), 500);
        assertEquals(3, world.dirtyCount(POS));

        var reloaded = new MetaTileEntityQuantumTank(TEST_ID, 1, 4000);
        reloaded.readFromNBT(tank.writeToNBT(new NBTTagCompound()));
        assertEquals(1000, reloaded.getTypeValue().getFluidAmount());
    }

    @Test
    void quantumTankSimulateRejectAndPureVoidDoNotMarkDirty() {
        var tank = new MetaTileEntityQuantumTank(TEST_ID, 1, 1000);
        IFluidHandler handler = placeCap(tank, POS, CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY);
        assertEquals(1000, handler.fill(new FluidStack(water, 1000), true));
        tank.setVoiding(true);
        world.resetDirtyCounts();

        assertEquals(500, handler.fill(new FluidStack(water, 500), false));
        assertDrained(handler.drain(500, false), 500);
        assertDrained(handler.drain(new FluidStack(water, 500), false), 500);
        assertEquals(0, handler.fill(new FluidStack(lava, 500), true));
        assertEquals(500, handler.fill(new FluidStack(water, 500), true));
        assertEquals(0, world.dirtyCount(POS));
        assertEquals(1000, tank.getTypeValue().getFluidAmount());
    }

    @Test
    void quantumMultiTankFillAndDrainMarkDirty() {
        var multi = new MetaTileEntityQuantumMultiTank(TEST_ID, 1, 4000);
        IFluidHandler handler = placeCap(multi, POS, CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY);
        world.resetDirtyCounts();

        assertEquals(2000, handler.fill(new FluidStack(water, 2000), true));
        assertEquals(1, world.dirtyCount(POS));
        assertDrained(handler.drain(500, true), 500);
        assertEquals(2, world.dirtyCount(POS));
        assertDrained(handler.drain(new FluidStack(water, 500), true), 500);
        assertEquals(3, world.dirtyCount(POS));

        var reloaded = new MetaTileEntityQuantumMultiTank(TEST_ID, 1, 4000);
        reloaded.readFromNBT(multi.writeToNBT(new NBTTagCompound()));
        assertEquals(1000, reloaded.getTypeValue().getTankAt(0).getFluidAmount());
    }

    @Test
    void quantumMultiTankSimulateRejectAndPureVoidDoNotMarkDirty() {
        var multi = new MetaTileEntityQuantumMultiTank(TEST_ID, 1, 1000);
        var handler = (IMultipleTankHandler) placeCap(multi, POS, CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY);
        assertEquals(1000, handler.getTankAt(0).fill(new FluidStack(water, 1000), true));
        multi.setVoiding(true);
        world.resetDirtyCounts();

        assertEquals(500, handler.getTankAt(0).fill(new FluidStack(water, 500), false));
        assertDrained(handler.drain(500, false), 500);
        assertDrained(handler.drain(new FluidStack(water, 500), false), 500);
        assertNull(handler.drain(new FluidStack(lava, 500), true));
        assertEquals(0, handler.getTankAt(0).fill(new FluidStack(lava, 500), true));
        assertEquals(500, handler.fill(new FluidStack(water, 500), true));
        assertEquals(0, world.dirtyCount(POS));
        assertEquals(1000, handler.getTankAt(0).getFluidAmount());
    }

    @Test
    void creativeChestAndCreativeTankDoNotMarkDirtyOnExtractionOrDrain() {
        var chest = new MetaTileEntityCreativeChest(TEST_ID);
        var tank = new MetaTileEntityCreativeTank(TEST_ID);
        BlockPos tankPos = POS.east();
        IItemHandler chestHandler = placeCap(chest, POS, CapabilityItemHandler.ITEM_HANDLER_CAPABILITY);
        IFluidHandler tankHandler = placeCap(tank, tankPos, CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY);
        chest.readFromNBT(creativeConfig("ItemsPerCycle", 64));
        ((IItemHandlerModifiable) chest.getTypeValue()).setStackInSlot(0, new ItemStack(Items.DIAMOND));
        tank.readFromNBT(creativeConfig("mBPerCycle", 1000));
        ((FluidTank) tank.getTypeValue()).setFluid(new FluidStack(water, 1));
        world.resetDirtyCounts();

        assertEquals(64, chestHandler.extractItem(0, 64, false).getCount());
        assertDrained(tankHandler.drain(1000, true), 1000);
        assertDrained(tankHandler.drain(new FluidStack(water, 1000), true), 1000);
        assertEquals(0, world.dirtyCount(POS));
        assertEquals(0, world.dirtyCount(tankPos));
    }

    private <T> T placeCap(MetaTileEntity mte, BlockPos pos, Capability<T> cap) {
        world.place(pos, mte);
        T handler = mte.getCapability(cap, null);
        assertNotNull(handler);
        return handler;
    }

    private static void assertDrained(FluidStack drained, int expected) {
        assertNotNull(drained); assertEquals(expected, drained.amount);
    }

    private static NBTTagCompound creativeConfig(String amountKey, int amount) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger(amountKey, amount); tag.setInteger("TicksPerCycle", 1); tag.setBoolean("Active", true);
        return tag;
    }
}
