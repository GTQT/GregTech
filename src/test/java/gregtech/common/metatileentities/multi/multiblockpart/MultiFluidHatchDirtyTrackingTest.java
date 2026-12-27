package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.api.capability.IMultipleTankHandler.ITankEntry;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.common.metatileentities.steam.multiblockpart.MetaTileEntityHugeSteamFluidHatch;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeadlessServerWorld;

import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Isolated
@ExtendWith(HeadlessMteTestExtension.class)
class MultiFluidHatchDirtyTrackingTest {

    private static final class CountingHolder extends MetaTileEntityHolder {

        private int dirtyCount;

        CountingHolder(World world, MetaTileEntityMultiFluidHatch hatch) {
            setWorld(world);
            setRawMetaTileEntity(hatch);
        }

        @Override
        public void markAsDirty() {
            dirtyCount++;
        }
    }

    private static Stream<Arguments> variants() {
        return Stream.of(false, true).flatMap(export -> Stream.of(
                Arguments.of(4, false, export), Arguments.of(9, false, export),
                Arguments.of(16, false, export), Arguments.of(4, true, export)));
    }

    private static MetaTileEntityMultiFluidHatch hatch(int slots, boolean steam, boolean export) {
        ResourceLocation id = new ResourceLocation("gregtech", "test_multi_fluid_hatch");
        return steam ? new MetaTileEntityHugeSteamFluidHatch(id, export) :
                new MetaTileEntityMultiFluidHatch(id, 1, slots, export);
    }

    @ParameterizedTest
    @MethodSource("variants")
    void everySlotMarksOncePerTransferAndNotifiesTheCorrectSide(int slots, boolean steam, boolean export) {
        MetaTileEntityMultiFluidHatch hatch = hatch(slots, steam, export);
        CountingHolder holder = new CountingHolder(new HeadlessServerWorld(), hatch);
        FluidTankList tanks = export ? hatch.getExportFluids() : hatch.getImportFluids();
        assertEquals(slots, tanks.getTanks());
        for (int i = 0; i < slots; i++) {
            ITankEntry tank = tanks.getTankAt(i);
            assertEquals(500, tank.fill(new FluidStack(FluidRegistry.WATER, 500), true));
            assertEquals(2 * i + 1, holder.dirtyCount);
            assertSame(tank.getDelegate(),
                    (export ? hatch.getNotifiedFluidOutputList() : hatch.getNotifiedFluidInputList()).get(i));
            FluidStack drained = tank.drain(new FluidStack(FluidRegistry.WATER, 500), true);
            assertNotNull(drained);
            assertEquals(500, drained.amount);
            assertEquals(2 * i + 2, holder.dirtyCount);
        }
        assertTrue((export ? hatch.getNotifiedFluidInputList() : hatch.getNotifiedFluidOutputList()).isEmpty());
    }

    @ParameterizedTest
    @MethodSource("variants")
    void simulatedAndRejectedTransfersLeaveTheHatchClean(int slots, boolean steam, boolean export) {
        MetaTileEntityMultiFluidHatch hatch = hatch(slots, steam, export);
        CountingHolder holder = new CountingHolder(new HeadlessServerWorld(), hatch);
        ITankEntry tank = (export ? hatch.getExportFluids() : hatch.getImportFluids()).getTankAt(slots - 1);
        assertNull(tank.drain(1, true));
        assertEquals(0, tank.fill(null, true));
        assertEquals(0, tank.fill(new FluidStack(FluidRegistry.WATER, 0), true));
        int capacity = tank.getCapacity();
        FluidStack water = new FluidStack(FluidRegistry.WATER, capacity);
        assertEquals(capacity, tank.fill(water, false));
        assertNull(tank.getFluid());
        assertEquals(0, holder.dirtyCount);
        assertEquals(capacity, tank.fill(water, true));
        assertEquals(1, holder.dirtyCount);
        assertEquals(0, tank.fill(new FluidStack(FluidRegistry.WATER, 1), true));
        assertEquals(0, tank.fill(new FluidStack(FluidRegistry.LAVA, 1), true));
        assertNotNull(tank.drain(1, false));
        assertNotNull(tank.drain(water, false));
        assertNull(tank.drain(0, true));
        assertEquals(capacity, tank.getFluidAmount());
        assertEquals(1, holder.dirtyCount);
    }

    @ParameterizedTest
    @MethodSource("gregtech.common.metatileentities.multi.multiblockpart.FluidHatchDirtyTrackingTest#worlds")
    void handlerTransfersOnlyMarkLogicalServerHatches(World world, int perTransfer) {
        for (boolean steam : new boolean[] { false, true }) {
            MetaTileEntityMultiFluidHatch hatch = hatch(4, steam, false);
            CountingHolder holder = new CountingHolder(world, hatch);
            assertSame(world, hatch.getWorld());
            FluidTankList tanks = hatch.getImportFluids();
            assertEquals(1000, tanks.fill(new FluidStack(FluidRegistry.WATER, 1000), true));
            assertEquals(perTransfer, holder.dirtyCount);
            FluidStack drained = tanks.drain(1000, true);
            assertNotNull(drained);
            assertEquals(1000, drained.amount);
            assertEquals(2 * perTransfer, holder.dirtyCount);
        }
    }
}
