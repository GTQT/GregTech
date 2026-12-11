package gregtech.common.pipelike.fluidpipe.tile;

import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.IFluidHandler;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FluidPipeTransferTest {

    @Test
    void keepsSingleMillibucketBudgetEvenWhenEveryDestinationRoundsDown() {
        int remaining = 1;
        for (int face = 0; face < 6; face++) {
            int transferred = FluidPipeTransfer.share(1, 6, 1, remaining);
            assertEquals(face == 0 ? 1 : 0, transferred);
            remaining -= transferred;
        }

        assertEquals(0, remaining);
    }

    @Test
    void computesWeightedShareWithCapacityBeyondIntLimit() {
        int capacity = Integer.MAX_VALUE;
        long totalCapacity = (long) capacity * 6;
        int budget = Integer.MAX_VALUE;

        assertEquals(budget / 6, FluidPipeTransfer.share(capacity, totalCapacity, budget, budget));
        assertEquals(11, FluidPipeTransfer.share(capacity, totalCapacity, budget, 11));
        assertEquals(17, FluidPipeTransfer.share(17, 100, 200, 30));
        assertEquals(10, FluidPipeTransfer.share(17, 100, 200, 10));
        assertEquals(0, FluidPipeTransfer.share(0, 0, 0, 0));
    }

    @Test
    void partiallyAcceptedTransferLeavesRejectedFluidInThePipe() {
        FluidTank source = new FluidTank(500);
        source.fill(new FluidStack(FluidRegistry.WATER, 300), true);
        FluidStack borrowedContents = source.getFluid();
        IFluidHandler target = mock(IFluidHandler.class);
        when(target.fill(any(FluidStack.class), eq(true))).thenAnswer(invocation -> {
            FluidStack offered = invocation.getArgument(0, FluidStack.class);
            offered.amount = 1;
            return 75;
        });

        int accepted = FluidPipeTransfer.move(source, target, source, borrowedContents, 100, BlockPos.ORIGIN);

        assertEquals(75, accepted);
        assertEquals(225, source.getFluidAmount());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void emptySourceLeavesTheDestinationUntouched(boolean explicitEmpty) {
        FluidTank source = new FluidTank(500);
        FluidTank destination = new FluidTank(500);
        FluidStack water = new FluidStack(FluidRegistry.WATER, 100);
        IFluidHandler cover = mock(IFluidHandler.class);
        when(cover.drain(any(FluidStack.class), eq(true)))
                .thenReturn(explicitEmpty ? new FluidStack(FluidRegistry.WATER, 0) : null);

        int moved = FluidPipeTransfer.move(cover, destination, source, water, 100, BlockPos.ORIGIN);

        assertEquals(0, moved);
        assertEquals(0, source.getFluidAmount());
        assertEquals(0, destination.getFluidAmount());
    }

    @ParameterizedTest
    @CsvSource({ "0, 0", "-40, 0", "120, 100" })
    void destinationReportsAreBoundedByTheAmountDrained(int reported, int accepted) {
        FluidTank source = new FluidTank(500);
        FluidStack water = new FluidStack(FluidRegistry.WATER, 300);
        source.fill(water, true);
        IFluidHandler destination = mock(IFluidHandler.class);
        when(destination.fill(any(FluidStack.class), eq(true))).thenReturn(reported);

        int moved = FluidPipeTransfer.move(source, destination, source, water, 100, BlockPos.ORIGIN);

        assertEquals(accepted, moved);
        assertEquals(300 - accepted, source.getFluidAmount());
    }

    @ParameterizedTest
    @CsvSource({ "70, 100", "120, 120", "60, -1" })
    void invalidDrainReturnsTheWaterActuallyRemovedToItsSource(int amountRemoved, int reported) {
        FluidTank source = new FluidTank(500);
        FluidTank destination = new FluidTank(500);
        FluidStack water = new FluidStack(FluidRegistry.WATER, 300);
        source.fill(water, true);
        IFluidHandler sourceCover = mock(IFluidHandler.class);
        when(sourceCover.drain(any(FluidStack.class), eq(true))).thenAnswer(call -> {
            source.drain(amountRemoved, true);
            return reported < 0 ? null : new FluidStack(FluidRegistry.WATER, reported);
        });

        int moved = FluidPipeTransfer.move(sourceCover, destination, source, water, 100, BlockPos.ORIGIN);

        assertEquals(0, moved);
        assertEquals(300, source.getFluidAmount());
        assertEquals(0, destination.getFluidAmount());
    }

    @Test
    void phantomDrainCannotCreateFluidInThePipeOrDestination() {
        FluidTank source = new FluidTank(500);
        FluidTank destination = new FluidTank(500);
        FluidStack water = new FluidStack(FluidRegistry.WATER, 300);
        source.fill(water, true);
        IFluidHandler sourceCover = mock(IFluidHandler.class);
        when(sourceCover.drain(any(FluidStack.class), eq(true))).thenReturn(new FluidStack(FluidRegistry.WATER, 100));

        int moved = FluidPipeTransfer.move(sourceCover, destination, source, water, 100, BlockPos.ORIGIN);

        assertEquals(0, moved);
        assertEquals(300, source.getFluidAmount());
        assertEquals(0, destination.getFluidAmount());
    }

    @Test
    void drainReportingADifferentFluidRestoresTheOriginalFluid() {
        FluidTank source = new FluidTank(500);
        FluidTank destination = new FluidTank(500);
        FluidStack water = new FluidStack(FluidRegistry.WATER, 300);
        source.fill(water, true);
        IFluidHandler sourceCover = mock(IFluidHandler.class);
        when(sourceCover.drain(any(FluidStack.class), eq(true))).thenAnswer(call -> {
            source.drain(100, true);
            return new FluidStack(FluidRegistry.LAVA, 100);
        });

        int moved = FluidPipeTransfer.move(sourceCover, destination, source, water, 100, BlockPos.ORIGIN);

        assertEquals(0, moved);
        assertEquals(300, source.getFluidAmount());
        assertEquals(FluidRegistry.WATER, source.getFluid().getFluid());
        assertEquals(0, destination.getFluidAmount());
    }

    @Test
    void destinationThatChangesTheSourceBeforeRejectingFailsRestoration() {
        FluidTank source = new FluidTank(300);
        FluidStack water = new FluidStack(FluidRegistry.WATER, 300);
        source.fill(water, true);
        IFluidHandler destination = mock(IFluidHandler.class);
        when(destination.fill(any(FluidStack.class), eq(true))).thenAnswer(call -> {
            source.fill(new FluidStack(FluidRegistry.WATER, 40), true);
            return 0;
        });

        assertThrows(IllegalStateException.class,
                () -> FluidPipeTransfer.move(source, destination, source, water, 100, BlockPos.ORIGIN));
        assertEquals(300, source.getFluidAmount());
    }

    @Property
    void distributionNeverExceedsAvailableFluid(
            @ForAll @IntRange(min = 1) int first,
            @ForAll @IntRange(min = 1) int second,
            @ForAll @IntRange(min = 1) int budget) {
        long totalCapacity = (long) first + second;
        int firstShare = FluidPipeTransfer.share(first, totalCapacity, budget, budget);
        int secondShare = FluidPipeTransfer.share(second, totalCapacity, budget, budget - firstShare);

        assertTrue(firstShare > 0 && firstShare <= first);
        assertTrue(secondShare >= 0 && secondShare <= second);
        assertTrue(firstShare + secondShare <= budget);
    }
}
