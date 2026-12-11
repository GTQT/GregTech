package gregtech.common.metatileentities.storage;

import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumMultiTankResidualPersistenceTest {

    private static Capability<IFluidHandlerItem> previousItemFluidCap;
    private static Fluid water;
    private static Fluid lava;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void setUpClass() {
        previousItemFluidCap = CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
        if (CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY == null) {
            CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY =
                    Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        }
        water = RecipeUnitTestFixtures.testFluid("qmt_res_water");
        lava = RecipeUnitTestFixtures.testFluid("qmt_res_lava");
    }

    @AfterAll
    static void tearDownClass() {
        CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY = previousItemFluidCap;
    }

    private static NBTTagCompound buildFiveFluidItemTag(Fluid slotFluid, Fluid residualFluid, boolean locked) {
        NBTTagCompound tag = new NBTTagCompound();
        for (int i = 0; i < 4; i++) {
            tag.setTag("Fluid_" + i, new FluidStack(slotFluid, 100_000).writeToNBT(new NBTTagCompound()));
        }
        tag.setTag("Fluid", new FluidStack(residualFluid, 25_000).writeToNBT(new NBTTagCompound()));
        if (locked) {
            tag.setBoolean("IsLocked", true);
        }
        return tag;
    }

    @Test
    void unabsorbableLegacyResidualPersistsAcrossWorldNbtReloadAndDrop() {
        try (QuantumTestWorld world = new QuantumTestWorld()) {
            BlockPos pos = new BlockPos(0, 64, 0);
            MetaTileEntityQuantumMultiTank placed = QuantumStorageTestHarness.newMultiTank();
            world.place(pos, placed);
            world.resetDirtyCounts();
            placed.initFromItemStackData(buildFiveFluidItemTag(water, lava, false));
            assertTrue(world.dirtyCount(pos) > 0);

            NBTTagCompound worldTag = placed.writeToNBT(new NBTTagCompound());
            assertTrue(worldTag.hasKey("LegacyResidualFluid"));
            MetaTileEntityQuantumMultiTank reloaded = QuantumStorageTestHarness.newMultiTank();
            reloaded.readFromNBT(worldTag);
            NBTTagCompound dropped = new NBTTagCompound();
            reloaded.writeItemStackData(dropped);
            assertTrue(dropped.hasKey("Fluid"));
            ItemStack dropStack = new ItemStack(Items.BUCKET);
            dropStack.setTagCompound(dropped);
            IFluidHandlerItem cap = reloaded.initItemStackCapabilities(dropStack)
                    .getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
            assertNotNull(cap);
            IFluidTankProperties[] props = cap.getTankProperties();
            assertEquals(5, props.length);
            assertEquals(25_000, props[4].getContents().amount);
        }
    }

    @Test
    void lockedFifthFluidResidualAbsorbsIntoSlotOnceDrainedAndUnlocked() {
        try (QuantumTestWorld world = new QuantumTestWorld()) {
            MetaTileEntityQuantumMultiTank tank = QuantumStorageTestHarness.newMultiTank();
            world.place(new BlockPos(1, 64, 0), tank);
            NBTTagCompound tag = buildFiveFluidItemTag(water, lava, true);
            tag.setTag("LockedFluid_0", new FluidStack(water, 1).writeToNBT(new NBTTagCompound()));
            tank.initFromItemStackData(tag);

            assertEquals(100_000, tank.getTypeValue().getTankAt(0).drain(100_000, true).amount);
            assertEquals(0, tank.getTypeValue().getTankAt(0).getFluidAmount());
            assertTrue(tank.writeToNBT(new NBTTagCompound()).hasKey("LegacyResidualFluid"));

            tank.setSlotLocked(0, false);
            assertEquals(25_000, tank.getTypeValue().getTankAt(0).getFluidAmount());
            assertEquals(lava, tank.getTypeValue().getTankAt(0).getFluid().getFluid());
            assertFalse(tank.writeToNBT(new NBTTagCompound()).hasKey("LegacyResidualFluid"));
            NBTTagCompound dropped = new NBTTagCompound();
            tank.writeItemStackData(dropped);
            assertFalse(dropped.hasKey("Fluid"));
        }
    }

    @Test
    void matchingLegacyResidualAbsorbsImmediatelyUponPartialDrain() {
        try (QuantumTestWorld world = new QuantumTestWorld()) {
            MetaTileEntityQuantumMultiTank tank = QuantumStorageTestHarness.newMultiTank();
            world.place(new BlockPos(2, 64, 0), tank);
            tank.initFromItemStackData(buildFiveFluidItemTag(water, water, true));

            assertEquals(40_000, tank.getTypeValue().getTankAt(0).drain(40_000, true).amount);
            assertEquals(85_000, tank.getTypeValue().getTankAt(0).getFluidAmount());
            assertFalse(tank.writeToNBT(new NBTTagCompound()).hasKey("LegacyResidualFluid"));
            NBTTagCompound dropped = new NBTTagCompound();
            tank.writeItemStackData(dropped);
            assertFalse(dropped.hasKey("Fluid"));
        }
    }

    @Test
    void lockedMultiSlotItemWithoutPerSlotLocksAllowsDrainedSlotToAbsorbFifthFluid() {
        try (QuantumTestWorld world = new QuantumTestWorld()) {
            MetaTileEntityQuantumMultiTank tank = QuantumStorageTestHarness.newMultiTank();
            world.place(new BlockPos(3, 64, 0), tank);
            tank.initFromItemStackData(buildFiveFluidItemTag(water, lava, true));

            assertFalse(tank.isSlotLocked(0));
            assertEquals(100_000, tank.getTypeValue().getTankAt(0).drain(100_000, true).amount);
            assertEquals(25_000, tank.getTypeValue().getTankAt(0).getFluidAmount());
            assertEquals(lava, tank.getTypeValue().getTankAt(0).getFluid().getFluid());
            assertTrue(tank.isSlotLocked(0));
        }
    }

    @Test
    void itemCapabilityMaterializationDoesNotAutoLockPreExistingMultiSlotFluid() {
        ItemStack stack = new ItemStack(Items.BUCKET);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean("IsLocked", true);
        tag.setTag("Fluid_0", new FluidStack(water, 50_000).writeToNBT(new NBTTagCompound()));
        tag.setTag("Fluid", new FluidStack(lava, 25_000).writeToNBT(new NBTTagCompound()));
        stack.setTagCompound(tag);

        IFluidHandlerItem cap = QuantumStorageTestHarness.newMultiTank().initItemStackCapabilities(stack)
                .getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
        assertNotNull(cap);
        assertNotNull(cap.drain(new FluidStack(water, 50_000), true));
        assertFalse(stack.getTagCompound().hasKey("LockedFluid_0"));
        assertTrue(stack.getTagCompound().hasKey("LockedFluid_1"));
    }
}
