package gregtech.gametest;

import gregtech.api.unification.material.Materials;
import gregtech.common.items.ToolItems;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityReservoirHatch;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;

public final class ReservoirHatchIsolationGameTests {

    private static final int FULL_WATER = 2_000_000_000;

    private ReservoirHatchIsolationGameTests() {}

    @GTGameTest(batch = "world.reservoir_hatch_isolation", timeoutTicks = 80)
    public static void plungerDrainIsolatesExistingAndNewHatchesThenRefillsAndFillsBucket(GTGameTestHelper test) {
        test.world().resetUpdateEntityTick();
        MetaTileEntityReservoirHatch hatchA = test.placeMTE(
                new BlockPos(4, 1, 4), MetaTileEntities.RESERVOIR_HATCH, EnumFacing.NORTH);
        MetaTileEntityReservoirHatch hatchB = test.placeMTE(
                new BlockPos(8, 1, 4), MetaTileEntities.RESERVOIR_HATCH, EnumFacing.NORTH);
        MetaTileEntityReservoirHatch[] hatchCRef = new MetaTileEntityReservoirHatch[1];
        boolean[] done = new boolean[1];

        test.runAtTick(1, () -> {
            assertFullWater(test, hatchA, "hatchA initial");
            assertFullWater(test, hatchB, "hatchB initial");
            int insertTick = nextNonRefillInsertTick(hatchA, 1);

            test.runAtTick(insertTick, () -> {
                ItemStack plunger = ToolItems.PLUNGER.get(Materials.Rubber);
                test.assertEquals(0, plunger.getItemDamage(), "Fresh plunger should start undamaged");
                hatchA.getImportItems().setStackInSlot(0, plunger);
            });
            test.runAtTick(insertTick + 1, () -> {
                test.assertTrue(hatchA.getImportItems().getStackInSlot(0).isEmpty(),
                        "Plunger must leave hatchA import slot");
                ItemStack usedPlunger = hatchA.getExportItems().getStackInSlot(0);
                test.assertEquals(1, usedPlunger.getCount(), "Plunger must move to hatchA export slot");
                test.assertEquals(1, usedPlunger.getItemDamage(), "Plunger must lose 1 durability");
                test.assertEquals(0, hatchA.getImportFluids().getTankAt(0).getFluidAmount(),
                        "hatchA must drain to 0 mB");

                assertFullWater(test, hatchB, "hatchB immediately after hatchA plunger drain");

                MetaTileEntityReservoirHatch hatchC = test.placeMTE(
                        new BlockPos(12, 1, 4), MetaTileEntities.RESERVOIR_HATCH, EnumFacing.NORTH);
                hatchCRef[0] = hatchC;
                assertFullWater(test, hatchC, "Newly placed hatchC after hatchA plunger drain");
            });
            test.runAtTick(insertTick + 21, () -> {
                assertFullWater(test, hatchA, "hatchA after 20-tick refill cycle");
                assertFullWater(test, hatchB, "hatchB after refill cycle");
                assertFullWater(test, hatchCRef[0], "hatchC after refill cycle");

                hatchA.getExportItems().setStackInSlot(0, ItemStack.EMPTY);
                hatchA.getImportItems().setStackInSlot(0, new ItemStack(Items.BUCKET));
            });
            test.runAtTick(insertTick + 24, () -> {
                test.assertTrue(hatchA.getImportItems().getStackInSlot(0).isEmpty(),
                        "Empty bucket must be consumed by hatchA");
                FluidStack bucketFluid = FluidUtil.getFluidContained(hatchA.getExportItems().getStackInSlot(0));
                test.assertTrue(bucketFluid != null && bucketFluid.getFluid() == FluidRegistry.WATER &&
                        bucketFluid.amount == 1_000, "hatchA must output a full water bucket");
                assertFullWater(test, hatchB, "hatchB after bucket fill");
                assertFullWater(test, hatchCRef[0], "hatchC after bucket fill");
                done[0] = true;
            });
        });
        test.succeedWhen(() -> done[0]);
    }

    @GTGameTest(batch = "world.reservoir_hatch_isolation", timeoutTicks = 80)
    public static void reservoirBucketDrainAndExternalFillRejectIsolatePeerHatch(GTGameTestHelper test) {
        test.world().resetUpdateEntityTick();
        MetaTileEntityReservoirHatch hatchA = test.placeMTE(
                new BlockPos(4, 1, 4), MetaTileEntities.RESERVOIR_HATCH, EnumFacing.NORTH);
        MetaTileEntityReservoirHatch hatchB = test.placeMTE(
                new BlockPos(8, 1, 4), MetaTileEntities.RESERVOIR_HATCH, EnumFacing.NORTH);
        boolean[] done = new boolean[1];

        test.runAtTick(1, () -> {
            IFluidHandler handlerA = hatchA.getCapability(
                    CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, EnumFacing.NORTH);
            test.assertTrue(handlerA != null, "hatchA must expose fluid capability");
            test.assertEquals(0, handlerA.fill(new FluidStack(FluidRegistry.WATER, 1_000), true),
                    "External water fill must return 0");
            test.assertEquals(0, handlerA.fill(new FluidStack(FluidRegistry.LAVA, 1_000), true),
                    "External lava fill must return 0");

            int insertTick = nextNonRefillInsertTick(hatchA, 1);
            test.runAtTick(insertTick, () -> hatchA.getImportItems().setStackInSlot(0, new ItemStack(Items.BUCKET)));
            test.runAtTick(insertTick + 1, () -> {
                test.assertTrue(hatchA.getImportItems().getStackInSlot(0).isEmpty(), "Bucket consumed");
                FluidStack bucketFluid = FluidUtil.getFluidContained(hatchA.getExportItems().getStackInSlot(0));
                test.assertTrue(bucketFluid != null && bucketFluid.getFluid() == FluidRegistry.WATER,
                        "Water bucket produced");
                test.assertEquals(FULL_WATER - 1_000, hatchA.getImportFluids().getTankAt(0).getFluidAmount(),
                        "hatchA partially drained by 1000 mB");
                assertFullWater(test, hatchB, "hatchB unaffected by hatchA partial drain");
            });
            test.runAtTick(insertTick + 21, () -> {
                assertFullWater(test, hatchA, "hatchA refilled after partial drain");
                assertFullWater(test, hatchB, "hatchB remains full");
                done[0] = true;
            });
        });
        test.succeedWhen(() -> done[0]);
    }

    private static int nextNonRefillInsertTick(MetaTileEntityReservoirHatch hatch, int currentTick) {
        int delay = (int) ((21L - (hatch.getOffsetTimer() % 20L)) % 20L);
        return currentTick + delay;
    }

    private static void assertFullWater(GTGameTestHelper test, MetaTileEntityReservoirHatch hatch, String label) {
        FluidStack fluid = hatch.getImportFluids().getTankAt(0).getFluid();
        test.assertTrue(fluid != null, label + ": fluid must not be null");
        test.assertEquals(FluidRegistry.WATER, fluid.getFluid(), label + ": fluid must be water");
        test.assertEquals(FULL_WATER, fluid.amount, label + ": fluid amount must be 2,000,000,000 mB");
    }
}
