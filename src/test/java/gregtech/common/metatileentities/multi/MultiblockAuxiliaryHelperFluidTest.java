package gregtech.common.metatileentities.multi;

import gregtech.api.capability.IMultipleTankHandler;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.IFluidTank;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;

@ExtendWith(HeadlessMteTestExtension.class)
class MultiblockAuxiliaryHelperFluidTest {

    private static IMultipleTankHandler wrapTanks(IMultipleTankHandler.ITankEntry... entries) {
        IMultipleTankHandler handler = Mockito.mock(IMultipleTankHandler.class);
        Mockito.when(handler.getTanks()).thenReturn(entries.length);
        for (int i = 0; i < entries.length; i++) {
            Mockito.when(handler.getTankAt(i)).thenReturn(entries[i]);
        }
        return handler;
    }

    private static IMultipleTankHandler.ITankEntry mockEntry(FluidStack fluid) {
        IMultipleTankHandler.ITankEntry entry = Mockito.mock(IMultipleTankHandler.ITankEntry.class);
        Mockito.when(entry.getFluid()).thenReturn(fluid);
        return entry;
    }

    @Test
    void distributeFluidsHandlesNullEmptyAndIndexMapping() {
        IMultipleTankHandler.ITankEntry src0 = mockEntry(new FluidStack(FluidRegistry.WATER, 300));
        Mockito.when(src0.drain(300, false)).thenReturn(new FluidStack(FluidRegistry.WATER, 300));
        Mockito.when(src0.drain(300, true)).thenReturn(new FluidStack(FluidRegistry.WATER, 300));
        IMultipleTankHandler.ITankEntry src1 = mockEntry(new FluidStack(FluidRegistry.LAVA, 200));
        IMultipleTankHandler input = wrapTanks(src0, src1);
        FluidTank out0 = new FluidTank(1000);
        MultiblockAuxiliaryHelper.distributeFluids(null, Collections.singletonList(out0));
        MultiblockAuxiliaryHelper.distributeFluids(input, null);
        MultiblockAuxiliaryHelper.distributeFluids(input, Collections.emptyList());
        MultiblockAuxiliaryHelper.distributeFluids(input, Collections.singletonList(out0));
        assertEquals(300, out0.getFluidAmount());
    }

    @Test
    void distributeFluidsSkipsEmptySourceFullTargetAndFluidMismatch() {
        IMultipleTankHandler.ITankEntry empty = mockEntry(null);
        IMultipleTankHandler.ITankEntry zero = mockEntry(new FluidStack(FluidRegistry.WATER, 0));
        IMultipleTankHandler.ITankEntry water = mockEntry(new FluidStack(FluidRegistry.WATER, 500));
        IMultipleTankHandler.ITankEntry tagged = mockEntry(taggedWater(500, "a"));
        AtomicInteger realDrains = new AtomicInteger();
        Mockito.when(water.drain(Mockito.anyInt(), Mockito.eq(true))).thenAnswer(i -> { realDrains.incrementAndGet(); return null; });
        Mockito.when(tagged.drain(Mockito.anyInt(), Mockito.eq(true))).thenAnswer(i -> { realDrains.incrementAndGet(); return null; });
        IMultipleTankHandler input = wrapTanks(empty, zero, water, water, tagged);
        IFluidTank full = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 1000);
        IFluidTank lava = new FluidTank(new FluidStack(FluidRegistry.LAVA, 100), 1000);
        IFluidTank otherTag = new FluidTank(taggedWater(100, "b"), 1000);
        MultiblockAuxiliaryHelper.distributeFluids(input,
                Arrays.asList(new FluidTank(1000), full, full, lava, otherTag));
        assertEquals(0, realDrains.get());
    }

    @Test
    void distributeFluidsDoesNotDrainWhenTargetSimulatedFillIsZero() {
        IMultipleTankHandler.ITankEntry source = mockEntry(new FluidStack(FluidRegistry.WATER, 400));
        Mockito.when(source.drain(400, false)).thenReturn(new FluidStack(FluidRegistry.WATER, 400));
        AtomicInteger realDrains = new AtomicInteger();
        Mockito.when(source.drain(Mockito.anyInt(), Mockito.eq(true))).thenAnswer(i -> {
            realDrains.incrementAndGet();
            return new FluidStack(FluidRegistry.WATER, i.getArgument(0));
        });
        IFluidTank rejectingTarget = Mockito.mock(IFluidTank.class);
        Mockito.when(rejectingTarget.getCapacity()).thenReturn(1000);
        Mockito.when(rejectingTarget.getFluidAmount()).thenReturn(0);
        Mockito.when(rejectingTarget.fill(Mockito.any(), Mockito.eq(false))).thenReturn(0);
        MultiblockAuxiliaryHelper.distributeFluids(wrapTanks(source), Collections.singletonList(rejectingTarget));
        assertEquals(0, realDrains.get());
    }

    @Test
    void distributeFluidsSkipsWhenSimulatedOrRealDrainIsEmptyOrNull() {
        IMultipleTankHandler.ITankEntry simNull = mockEntry(new FluidStack(FluidRegistry.WATER, 200));
        IMultipleTankHandler.ITankEntry simZero = mockEntry(new FluidStack(FluidRegistry.WATER, 200));
        Mockito.when(simZero.drain(200, false)).thenReturn(new FluidStack(FluidRegistry.WATER, 0));
        IMultipleTankHandler.ITankEntry realNull = mockEntry(new FluidStack(FluidRegistry.WATER, 200));
        Mockito.when(realNull.drain(200, false)).thenReturn(new FluidStack(FluidRegistry.WATER, 200));
        IMultipleTankHandler.ITankEntry realZero = mockEntry(new FluidStack(FluidRegistry.WATER, 200));
        Mockito.when(realZero.drain(200, false)).thenReturn(new FluidStack(FluidRegistry.WATER, 200));
        Mockito.when(realZero.drain(200, true)).thenReturn(new FluidStack(FluidRegistry.WATER, 0));
        FluidTank t0 = new FluidTank(1000), t1 = new FluidTank(1000), t2 = new FluidTank(1000), t3 = new FluidTank(1000);
        MultiblockAuxiliaryHelper.distributeFluids(wrapTanks(simNull, simZero, realNull, realZero),
                Arrays.asList(t0, t1, t2, t3));
        assertEquals(0, t0.getFluidAmount() + t1.getFluidAmount() + t2.getFluidAmount() + t3.getFluidAmount());
    }

    @Test
    void distributeFluidsCapsRealDrainToSimulatedFillAndSkipsRefundOnExactFill() {
        IMultipleTankHandler.ITankEntry source = mockEntry(new FluidStack(FluidRegistry.WATER, 500));
        Mockito.when(source.drain(500, false)).thenReturn(new FluidStack(FluidRegistry.WATER, 500));
        AtomicInteger drainedAmount = new AtomicInteger();
        Mockito.when(source.drain(Mockito.anyInt(), Mockito.eq(true))).thenAnswer(i -> {
            int req = i.getArgument(0);
            drainedAmount.set(req);
            return new FluidStack(FluidRegistry.WATER, req);
        });
        AtomicInteger refundCalls = new AtomicInteger();
        Mockito.when(source.fill(Mockito.any(), Mockito.eq(true))).thenAnswer(i -> {
            refundCalls.incrementAndGet();
            return 0;
        });
        IFluidTank target = Mockito.mock(IFluidTank.class);
        Mockito.when(target.getCapacity()).thenReturn(1000);
        Mockito.when(target.fill(Mockito.any(), Mockito.eq(false))).thenReturn(180);
        Mockito.when(target.fill(Mockito.any(), Mockito.eq(true))).thenReturn(180);
        MultiblockAuxiliaryHelper.distributeFluids(wrapTanks(source), Collections.singletonList(target));
        assertEquals(180, drainedAmount.get());
        assertEquals(0, refundCalls.get());
    }

    @Test
    void distributeFluidsPreservesNbtTagCopyWhenRefundingPartialFill() {
        FluidStack tagged = taggedWater(500, "origin");
        IMultipleTankHandler.ITankEntry source = mockEntry(tagged);
        Mockito.when(source.drain(500, false)).thenReturn(tagged.copy());
        Mockito.when(source.drain(500, true)).thenReturn(tagged.copy());
        AtomicReference<FluidStack> refunded = new AtomicReference<>();
        Mockito.when(source.fill(Mockito.any(), Mockito.eq(true))).thenAnswer(i -> {
            refunded.set(i.getArgument(0));
            return refunded.get().amount;
        });
        IFluidTank partialTarget = Mockito.mock(IFluidTank.class);
        Mockito.when(partialTarget.getCapacity()).thenReturn(1000);
        Mockito.when(partialTarget.fill(Mockito.any(), Mockito.eq(false))).thenReturn(500);
        AtomicReference<NBTTagCompound> passedTag = new AtomicReference<>();
        Mockito.when(partialTarget.fill(Mockito.any(), Mockito.eq(true))).thenAnswer(i -> {
            FluidStack received = i.getArgument(0);
            passedTag.set(received.tag);
            received.tag.setString("k", "mutated");
            return 120;
        });
        MultiblockAuxiliaryHelper.distributeFluids(wrapTanks(source), Collections.singletonList(partialTarget));
        assertNotNull(refunded.get());
        assertEquals(380, refunded.get().amount);
        assertNotSame(passedTag.get(), refunded.get().tag);
        assertEquals("origin", refunded.get().tag.getString("k"));
    }

    @Test
    void distributeFluidsUsesLongCapacityDifferenceWithoutOverflow() {
        FluidStack water = new FluidStack(FluidRegistry.WATER, 200);
        IMultipleTankHandler.ITankEntry source = mockEntry(water);
        Mockito.when(source.drain(200, false)).thenReturn(water.copy());
        Mockito.when(source.drain(200, true)).thenReturn(water.copy());
        IFluidTank largeTarget = Mockito.mock(IFluidTank.class);
        Mockito.when(largeTarget.getCapacity()).thenReturn(Integer.MAX_VALUE);
        Mockito.when(largeTarget.getFluidAmount()).thenReturn(-10);
        Mockito.when(largeTarget.getFluid()).thenReturn(new FluidStack(FluidRegistry.WATER, 100));
        AtomicInteger filled = new AtomicInteger();
        Mockito.when(largeTarget.fill(Mockito.any(), Mockito.eq(false))).thenReturn(200);
        Mockito.when(largeTarget.fill(Mockito.any(), Mockito.eq(true))).thenAnswer(i -> {
            FluidStack stack = i.getArgument(0);
            filled.set(stack.amount);
            return stack.amount;
        });
        MultiblockAuxiliaryHelper.distributeFluids(wrapTanks(source), Collections.singletonList(largeTarget));
        assertEquals(200, filled.get());
    }

    private static FluidStack taggedWater(int amount, String value) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("k", value);
        return new FluidStack(FluidRegistry.WATER, amount, tag);
    }
}
