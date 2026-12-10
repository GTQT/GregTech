package gregtech.common.metatileentities.storage;

import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumMultiTankItemAndLockTest {

    private static Fluid water, lava, oil, gas, acid;

    @BeforeAll
    static void initFluids() {
        water = RecipeUnitTestFixtures.testFluid("qmt_item_water");
        lava = RecipeUnitTestFixtures.testFluid("qmt_item_lava");
        oil = RecipeUnitTestFixtures.testFluid("qmt_item_oil");
        gas = RecipeUnitTestFixtures.testFluid("qmt_item_gas");
        acid = RecipeUnitTestFixtures.testFluid("qmt_item_acid");
    }

    private static IFluidHandlerItem itemCap(MetaTileEntityQuantumMultiTank mte, ItemStack stack) {
        IFluidHandlerItem handler = mte.initItemStackCapabilities(stack)
                .getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
        assertNotNull(handler);
        return handler;
    }

    @Test
    void uvAndUhvItemCapabilitiesExposePerSlotCapacityWithoutIntOverflow() {
        var uv = new MetaTileEntityQuantumMultiTank(new ResourceLocation("gregtech", "uv_qmt"), 8, 1_024_000_000);
        var uhv = new MetaTileEntityQuantumMultiTank(new ResourceLocation("gregtech", "uhv_qmt"), 9, Integer.MAX_VALUE);
        IFluidTankProperties[] uvProps = itemCap(uv, new ItemStack(Items.BUCKET)).getTankProperties();
        assertEquals(4, uvProps.length);
        for (IFluidTankProperties prop : uvProps) assertEquals(1_024_000_000, prop.getCapacity());

        IFluidHandlerItem uhvCap = itemCap(uhv, new ItemStack(Items.BUCKET));
        assertEquals(Integer.MAX_VALUE, uhvCap.getTankProperties()[0].getCapacity());
        assertEquals(1_000_000_000, uhvCap.fill(new FluidStack(water, 1_000_000_000), true));
        assertEquals(Integer.MAX_VALUE - 1_000_000_000, uhvCap.fill(new FluidStack(water, Integer.MAX_VALUE), false));
        assertEquals(Integer.MAX_VALUE - 1_000_000_000, uhvCap.fill(new FluidStack(water, Integer.MAX_VALUE), true));
        assertEquals(Integer.MAX_VALUE, uhvCap.getTankProperties()[0].getContents().amount);
        assertEquals(1_000_000_000, uhvCap.drain(1_000_000_000, true).amount);
        assertEquals(Integer.MAX_VALUE - 1_000_000_000, uhvCap.getTankProperties()[0].getContents().amount);
    }

    @Test
    void itemHandlerStoresFourDistinctFluidsRejectsStackedAndPrunesEmptyTags() {
        ItemStack stack = new ItemStack(Items.BUCKET);
        IFluidHandlerItem cap = itemCap(QuantumStorageTestHarness.newMultiTank(), stack);
        assertEquals(100_000, cap.fill(new FluidStack(water, 120_000), true));
        assertEquals(0, cap.fill(new FluidStack(water, 1_000), true));
        assertEquals(5_000, cap.fill(new FluidStack(lava, 5_000), true));
        assertEquals(3_000, cap.fill(new FluidStack(oil, 3_000), true));
        assertEquals(2_000, cap.fill(new FluidStack(gas, 2_000), true));
        assertEquals(0, cap.fill(new FluidStack(acid, 1_000), true));

        stack.setCount(2);
        assertEquals(0, cap.fill(new FluidStack(acid, 1_000), true));
        assertNull(cap.drain(1_000, true));
        stack.setCount(1);

        assertEquals(3_000, cap.drain(new FluidStack(oil, 4_000), true).amount);
        assertFalse(stack.getTagCompound().hasKey("Fluid_2"));
        assertEquals(100_000, cap.drain(Integer.MAX_VALUE, true).amount);
        assertEquals(5_000, cap.drain(Integer.MAX_VALUE, true).amount);
        assertEquals(2_000, cap.drain(Integer.MAX_VALUE, true).amount);
        assertNull(stack.getTagCompound());
        assertTrue(ItemStack.areItemStackTagsEqual(stack, new ItemStack(Items.BUCKET)));
    }

    @Test
    void itemHandlerRespectsLockedFluidPriorityAndFiltering() {
        ItemStack stack = new ItemStack(Items.BUCKET);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("LockedFluid_1", new FluidStack(water, 1).writeToNBT(new NBTTagCompound()));
        stack.setTagCompound(tag);
        IFluidHandlerItem cap = itemCap(QuantumStorageTestHarness.newMultiTank(), stack);
        assertFalse(cap.getTankProperties()[1].canFillFluidType(new FluidStack(lava, 1)));
        assertTrue(cap.getTankProperties()[1].canFillFluidType(new FluidStack(water, 1)));

        assertEquals(4_000, cap.fill(new FluidStack(water, 4_000), true));
        assertEquals(water, cap.getTankProperties()[1].getContents().getFluid());
        assertNull(cap.getTankProperties()[0].getContents());
        assertEquals(2_000, cap.fill(new FluidStack(lava, 2_000), true));
        assertEquals(lava, cap.getTankProperties()[0].getContents().getFluid());
        assertEquals(2_000, cap.drain(Integer.MAX_VALUE, true).amount);
        assertEquals(4_000, cap.drain(Integer.MAX_VALUE, true).amount);
        assertNotNull(stack.getTagCompound());
        assertTrue(stack.getTagCompound().hasKey("LockedFluid_1"));
    }

    @Test
    void unlockedTankAllowsSwapAndUnlockedVoidingNeverVoidsMismatchedFluid() {
        var tank = QuantumStorageTestHarness.newMultiTank();
        assertEquals(1_000, tank.getTypeValue().fill(new FluidStack(water, 1_000), true));
        assertFalse(tank.isSlotLocked(0));
        assertEquals(1_000, tank.getTypeValue().drain(1_000, true).amount);
        assertEquals(2_000, tank.getTypeValue().fill(new FluidStack(lava, 2_000), true));

        NBTTagCompound voidTag = new NBTTagCompound();
        voidTag.setBoolean("IsVoiding", true);
        var voidingTank = QuantumStorageTestHarness.newMultiTank();
        voidingTank.initFromItemStackData(voidTag);
        assertEquals(100_000, voidingTank.getTypeValue().fill(new FluidStack(water, 100_000), true));
        assertEquals(500, voidingTank.getTypeValue().getTankAt(0).fill(new FluidStack(water, 500), true));
        assertEquals(0, voidingTank.getTypeValue().getTankAt(0).fill(new FluidStack(lava, 500), true));
        assertEquals(100_000, voidingTank.getTypeValue().getTankAt(0).getFluidAmount());
    }

    @Test
    void fullLockedTankWithoutSlotLockSkipsSideEffectsUnlessVoiding() {
        QuantumTestWorld world = new QuantumTestWorld();
        try {
            BlockPos pos = new BlockPos(2, 64, 2);
            var tank = QuantumStorageTestHarness.newMultiTank();
            world.place(pos, tank);
            var slot0 = tank.getTypeValue().getTankAt(0);
            assertEquals(100_000, slot0.fill(new FluidStack(water, 100_000), true));
            tank.setLocked(true);
            tank.setSlotLocked(0, false);
            world.resetDirtyCounts();
            assertEquals(0, slot0.fill(new FluidStack(water, 1_000), true));
            assertFalse(tank.isSlotLocked(0));
            assertEquals(0, world.dirtyCount(pos));

            tank.setVoiding(true);
            world.resetDirtyCounts();
            assertEquals(0, slot0.fill(new FluidStack(lava, 1_000), true));
            assertEquals(1_000, slot0.fill(new FluidStack(water, 1_000), false));
            assertFalse(tank.isSlotLocked(0));
            assertEquals(0, world.dirtyCount(pos));
            assertEquals(1_000, slot0.fill(new FluidStack(water, 1_000), true));
            assertTrue(tank.isSlotLocked(0));
            assertEquals(1, world.dirtyCount(pos));
            assertEquals(100_000, slot0.getFluidAmount());
        } finally {
            world.cleanup();
        }
    }
}
