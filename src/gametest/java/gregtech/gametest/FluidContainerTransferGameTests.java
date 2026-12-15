package gregtech.gametest;

import gregtech.api.items.toolitem.ToolHelper;
import gregtech.api.unification.material.Materials;
import gregtech.common.items.ToolItems;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.electric.MetaTileEntityPump;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityReservoirHatch;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumMultiTank;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumTank;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;

public final class FluidContainerTransferGameTests {

    private FluidContainerTransferGameTests() {}

    @GTGameTest(batch = "world.fluid_container_transfer", timeoutTicks = 60)
    public static void pumpPlungerConsumesSingleDurabilityAndEmptiesTank(GTGameTestHelper test) {
        test.world().resetUpdateEntityTick();
        MetaTileEntityPump pump = test.placeMTE(new BlockPos(4, 1, 4), MetaTileEntities.PUMP[0], EnumFacing.NORTH);
        boolean[] done = new boolean[1];

        test.runAtTick(2, () -> {
            test.assertEquals(1000, pump.getExportFluids().fill(new FluidStack(FluidRegistry.WATER, 1000), true),
                    "Pump tank must accept 1000 mB water");
            ItemStack plunger = ToolItems.PLUNGER.get(Materials.Rubber);
            test.assertEquals(0, plunger.getItemDamage(), "Fresh plunger should start undamaged");
            pump.getImportItems().setStackInSlot(0, plunger);
        });
        test.runAtTick(6, () -> {
            test.assertEquals(0, pump.getExportFluids().getTankAt(0).getFluidAmount(),
                    "Pump tank should be emptied by plunger");
            test.assertTrue(pump.getImportItems().getStackInSlot(0).isEmpty(),
                    "Pump input slot should be empty after plunger use");
            ItemStack out = pump.getExportItems().getStackInSlot(0);
            test.assertEquals(1, out.getCount(), "Plunger should move to pump export slot");
            test.assertEquals(1, out.getItemDamage(), "Plunger must lose exactly 1 durability, not 2+");
            done[0] = true;
        });
        test.succeedWhen(() -> done[0]);
    }

    @GTGameTest(batch = "world.fluid_container_transfer", timeoutTicks = 60)
    public static void pumpUnbreakableAndFinalBreakPlungerControls(GTGameTestHelper test) {
        test.world().resetUpdateEntityTick();
        MetaTileEntityPump unbreakablePump = test.placeMTE(new BlockPos(4, 1, 4), MetaTileEntities.PUMP[0],
                EnumFacing.NORTH);
        MetaTileEntityPump finalUsePump = test.placeMTE(new BlockPos(8, 1, 4), MetaTileEntities.PUMP[0],
                EnumFacing.NORTH);
        boolean[] done = new boolean[1];

        test.runAtTick(2, () -> {
            unbreakablePump.getExportFluids().fill(new FluidStack(FluidRegistry.WATER, 1000), true);
            ItemStack unbreakable = ToolItems.PLUNGER.get(Materials.Rubber);
            unbreakable.getOrCreateSubCompound("gt_test");
            unbreakable.getTagCompound().setBoolean(ToolHelper.UNBREAKABLE_KEY, true);
            unbreakablePump.getImportItems().setStackInSlot(0, unbreakable);

            finalUsePump.getExportFluids().fill(new FluidStack(FluidRegistry.WATER, 1000), true);
            finalUsePump.getExportItems().setStackInSlot(0, new ItemStack(Blocks.COBBLESTONE, 64));
            ItemStack finalPlunger = ToolItems.PLUNGER.get(Materials.Rubber);
            finalPlunger.setItemDamage(finalPlunger.getMaxDamage());
            finalUsePump.getImportItems().setStackInSlot(0, finalPlunger);
        });
        test.runAtTick(6, () -> {
            test.assertEquals(0, unbreakablePump.getExportFluids().getTankAt(0).getFluidAmount(),
                    "Unbreakable plunger should empty pump tank");
            test.assertTrue(unbreakablePump.getImportItems().getStackInSlot(0).isEmpty(),
                    "Unbreakable plunger should leave import slot");
            ItemStack unbreakableOut = unbreakablePump.getExportItems().getStackInSlot(0);
            test.assertEquals(1, unbreakableOut.getCount(), "Unbreakable plunger should move to export");
            test.assertEquals(0, unbreakableOut.getItemDamage(), "Unbreakable plunger must stay undamaged");

            test.assertEquals(0, finalUsePump.getExportFluids().getTankAt(0).getFluidAmount(),
                    "Final-use plunger should empty pump tank");
            test.assertTrue(finalUsePump.getImportItems().getStackInSlot(0).isEmpty(),
                    "Final-use plunger should break cleanly");
            test.assertEquals(64, finalUsePump.getExportItems().getStackInSlot(0).getCount(),
                    "Occupied export slot should stay untouched when final-use plunger breaks");
            done[0] = true;
        });
        test.succeedWhen(() -> done[0]);
    }

    @GTGameTest(batch = "world.fluid_container_transfer", timeoutTicks = 60)
    public static void quantumTankActiveVoidingAndLockControls(GTGameTestHelper test) {
        test.world().resetUpdateEntityTick();
        MetaTileEntityQuantumTank fullVoid = test.placeMTE(new BlockPos(4, 1, 4), MetaTileEntities.QUANTUM_TANK[0],
                EnumFacing.NORTH);
        MetaTileEntityQuantumTank oneMbFreeVoid = test.placeMTE(new BlockPos(8, 1, 4), MetaTileEntities.QUANTUM_TANK[0],
                EnumFacing.NORTH);
        MetaTileEntityQuantumTank lockedVoid = test.placeMTE(new BlockPos(12, 1, 4), MetaTileEntities.QUANTUM_TANK[0],
                EnumFacing.NORTH);
        boolean[] done = new boolean[1];

        test.runAtTick(2, () -> {
            int cap = fullVoid.getTankSize();
            configureQuantumTank(fullVoid, new FluidStack(FluidRegistry.WATER, cap), true, false);
            fullVoid.getImportItems().setStackInSlot(0, new ItemStack(Items.WATER_BUCKET));

            configureQuantumTank(oneMbFreeVoid, new FluidStack(FluidRegistry.WATER, cap - 1), true, false);
            oneMbFreeVoid.getImportItems().setStackInSlot(0, new ItemStack(Items.WATER_BUCKET));

            configureQuantumTank(lockedVoid, new FluidStack(FluidRegistry.WATER, 1000), true, true);
            lockedVoid.getImportItems().setStackInSlot(0, new ItemStack(Items.LAVA_BUCKET));
        });
        test.runAtTick(6, () -> {
            int cap = fullVoid.getTankSize();
            test.assertEquals(cap, fullVoid.getTypeValue().getFluidAmount(),
                    "Full voiding tank stored amount should stay at capacity");
            test.assertTrue(fullVoid.getImportItems().getStackInSlot(0).isEmpty(),
                    "Full voiding tank should consume water bucket");
            test.assertEquals(Items.BUCKET, fullVoid.getExportItems().getStackInSlot(0).getItem(),
                    "Full voiding tank should output empty bucket");

            test.assertEquals(cap, oneMbFreeVoid.getTypeValue().getFluidAmount(),
                    "1 mB free voiding tank should fill to capacity (+1 mB)");
            test.assertTrue(oneMbFreeVoid.getImportItems().getStackInSlot(0).isEmpty(),
                    "1 mB free voiding tank should consume water bucket");
            test.assertEquals(Items.BUCKET, oneMbFreeVoid.getExportItems().getStackInSlot(0).getItem(),
                    "1 mB free voiding tank should output empty bucket");

            test.assertEquals(1000, lockedVoid.getTypeValue().getFluidAmount(),
                    "Locked voiding tank must keep stored water");
            test.assertEquals(FluidRegistry.WATER, lockedVoid.getTypeValue().getFluid().getFluid(),
                    "Locked voiding tank must preserve water fluid");
            test.assertEquals(Items.LAVA_BUCKET, lockedVoid.getImportItems().getStackInSlot(0).getItem(),
                    "Locked voiding tank must reject lava bucket");
            test.assertTrue(lockedVoid.getExportItems().getStackInSlot(0).isEmpty(),
                    "Locked voiding tank must not emit export bucket on rejection");
            done[0] = true;
        });
        test.succeedWhen(() -> done[0]);
    }

    @GTGameTest(batch = "world.fluid_container_transfer", timeoutTicks = 60)
    public static void quantumMultiTankFourByFourMergeFirstAndFillControls(GTGameTestHelper test) {
        test.world().resetUpdateEntityTick();
        MetaTileEntityQuantumMultiTank mergeTank = test.placeMTE(new BlockPos(4, 1, 4),
                MetaTileEntities.MULTI_QUANTUM_TANK[0], EnumFacing.NORTH);
        MetaTileEntityQuantumMultiTank overflowTank = test.placeMTE(new BlockPos(8, 1, 4),
                MetaTileEntities.MULTI_QUANTUM_TANK[0], EnumFacing.NORTH);
        MetaTileEntityQuantumMultiTank fillTank = test.placeMTE(new BlockPos(12, 1, 4),
                MetaTileEntities.MULTI_QUANTUM_TANK[0], EnumFacing.NORTH);
        boolean[] done = new boolean[1];

        test.runAtTick(2, () -> {
            mergeTank.getExportItems().setStackInSlot(3, new ItemStack(Items.BUCKET, 15));
            mergeTank.getImportItems().setStackInSlot(0, new ItemStack(Items.WATER_BUCKET));

            overflowTank.getExportItems().setStackInSlot(0, new ItemStack(Items.BUCKET, 16));
            overflowTank.getImportItems().setStackInSlot(0, new ItemStack(Items.WATER_BUCKET));

            fillTank.getTypeValue().fill(new FluidStack(FluidRegistry.WATER, 2000), true);
            fillTank.getImportItems().setStackInSlot(0, new ItemStack(Items.BUCKET, 2));
        });
        test.runAtTick(6, () -> {
            test.assertEquals(1000, mergeTank.getTypeValue().getTankAt(0).getFluidAmount(),
                    "Merge-first multi-tank should accept 1000 mB water");
            test.assertTrue(mergeTank.getExportItems().getStackInSlot(0).isEmpty(),
                    "Slot 0 should remain empty when slot 3 can merge empty buckets");
            test.assertEquals(16, mergeTank.getExportItems().getStackInSlot(3).getCount(),
                    "Empty bucket should merge into slot 3 to 16");

            test.assertEquals(1000, overflowTank.getTypeValue().getTankAt(0).getFluidAmount(),
                    "Overflow multi-tank should accept 1000 mB water");
            test.assertEquals(16, overflowTank.getExportItems().getStackInSlot(0).getCount(),
                    "Full slot 0 should remain 16");
            test.assertEquals(1, overflowTank.getExportItems().getStackInSlot(1).getCount(),
                    "Overflow empty bucket should route to next empty slot 1");

            test.assertEquals(0, fillTank.getTypeValue().getTankAt(0).getFluidAmount(),
                    "Fill multi-tank should drain 2000 mB across 2 buckets");
            test.assertTrue(fillTank.getImportItems().getStackInSlot(0).isEmpty(),
                    "Both input empty buckets should be consumed");
            test.assertEquals(FluidRegistry.WATER,
                    FluidUtil.getFluidContained(fillTank.getExportItems().getStackInSlot(0)).getFluid(),
                    "Slot 0 should hold first filled water bucket");
            test.assertEquals(FluidRegistry.WATER,
                    FluidUtil.getFluidContained(fillTank.getExportItems().getStackInSlot(1)).getFluid(),
                    "Slot 1 should hold second filled water bucket");
            done[0] = true;
        });
        test.succeedWhen(() -> done[0]);
    }

    @GTGameTest(batch = "world.fluid_container_transfer", timeoutTicks = 60)
    public static void reservoirHatchFillsBucketControl(GTGameTestHelper test) {
        test.world().resetUpdateEntityTick();
        MetaTileEntityReservoirHatch hatch = test.placeMTE(new BlockPos(4, 1, 4), MetaTileEntities.RESERVOIR_HATCH,
                EnumFacing.NORTH);
        boolean[] done = new boolean[1];

        test.runAtTick(2, () -> hatch.getImportItems().setStackInSlot(0, new ItemStack(Items.BUCKET)));
        test.runAtTick(6, () -> {
            test.assertTrue(hatch.getImportItems().getStackInSlot(0).isEmpty(),
                    "Reservoir hatch should consume empty bucket");
            test.assertEquals(FluidRegistry.WATER,
                    FluidUtil.getFluidContained(hatch.getExportItems().getStackInSlot(0)).getFluid(),
                    "Reservoir hatch should output water bucket");
            done[0] = true;
        });
        test.succeedWhen(() -> done[0]);
    }

    private static void configureQuantumTank(MetaTileEntityQuantumTank tank, FluidStack fluid,
                                             boolean voiding, boolean locked) {
        tank.getTypeValue().fill(fluid, true);
        NBTTagCompound tag = tank.writeToNBT(new NBTTagCompound());
        tag.setBoolean("IsVoiding", voiding);
        tag.setBoolean("IsLocked", locked);
        if (locked) {
            FluidStack lockFluid = fluid.copy();
            lockFluid.amount = 1;
            tag.setTag("LockedFluid", lockFluid.writeToNBT(new NBTTagCompound()));
        }
        tank.readFromNBT(tag);
    }
}
