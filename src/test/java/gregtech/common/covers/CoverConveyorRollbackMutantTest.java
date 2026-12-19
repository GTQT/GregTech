package gregtech.common.covers;

import gregtech.api.util.GTLog;
import gregtech.common.covers.CoverConveyor.TypeItemInfo;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

@ExtendWith(HeadlessMteTestExtension.class)
class CoverConveyorRollbackMutantTest {

    @Test
    void exactAbortLogsWhenSourceRejectsReturn() {
        Logger prev = GTLog.logger;
        Logger mockLogger = mock(Logger.class);
        GTLog.logger = mockLogger;
        try {
            ItemStackHandler abortSrc = new ItemStackHandler(2) {
                @NotNull @Override public ItemStack extractItem(int slot, int amount, boolean sim) {
                    if (slot == 1 && !sim) return new ItemStack(Items.COAL, 1);
                    return super.extractItem(slot, amount, sim);
                }
                @NotNull @Override public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean sim) {
                    return stack;
                }
            };
            abortSrc.setStackInSlot(0, new ItemStack(Items.STICK, 2));
            abortSrc.setStackInSlot(1, new ItemStack(Items.STICK, 2));
            TypeItemInfo info = new TypeItemInfo(new ItemStack(Items.STICK), -1, new IntArrayList(new int[] { 0, 1 }), 4);
            assertTrue(CoverConveyor.moveInventoryItemsExactDetailed(abortSrc, new ItemStackHandler(1), info).aborted);
            verify(mockLogger).error(anyString(), any(), any());
        } finally {
            GTLog.logger = prev;
        }
    }

    @Test
    void exactPartialRemainderLogsWhenSourceRejectsReturn() {
        Logger prev = GTLog.logger;
        Logger mockLogger = mock(Logger.class);
        GTLog.logger = mockLogger;
        try {
            ItemStackHandler partialSrc = new ItemStackHandler(1) {
                @NotNull @Override public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean sim) {
                    return stack;
                }
            };
            partialSrc.setStackInSlot(0, new ItemStack(Items.STICK, 4));
            ItemStackHandler flakyDst = new ItemStackHandler(1) {
                @NotNull @Override public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean sim) {
                    return sim ? ItemStack.EMPTY : stack;
                }
            };
            TypeItemInfo info = new TypeItemInfo(new ItemStack(Items.STICK), -1, new IntArrayList(new int[] { 0 }), 4);
            assertTrue(CoverConveyor.moveInventoryItemsExactDetailed(partialSrc, flakyDst, info).aborted);
            verify(mockLogger).error(anyString(), any(), any());
        } finally {
            GTLog.logger = prev;
        }
    }

    @Test
    void exactAbortDistinctFallbackSubtractsReturnedCountAcrossSlots() {
        Logger prev = GTLog.logger;
        Logger mockLogger = mock(Logger.class);
        GTLog.logger = mockLogger;
        AtomicInteger slot0Fallback = new AtomicInteger();
        try {
            ItemStackHandler src = fallbackTrackingSource(slot0Fallback);
            src.setStackInSlot(0, new ItemStack(Items.STICK, 2));
            src.setStackInSlot(1, new ItemStack(Items.STICK, 2));
            src.setStackInSlot(2, new ItemStack(Items.STICK, 2));
            TypeItemInfo info = new TypeItemInfo(new ItemStack(Items.STICK), -1, new IntArrayList(new int[] { 0, 1, 2 }), 6);
            assertTrue(CoverConveyor.moveInventoryItemsExactDetailed(src, new ItemStackHandler(1), info).aborted);
            assertEquals(3, slot0Fallback.get());
            verify(mockLogger).error(anyString(), any(), any());
        } finally {
            GTLog.logger = prev;
        }
    }

    private static ItemStackHandler fallbackTrackingSource(AtomicInteger slot0Fallback) {
        return new ItemStackHandler(3) {
            private boolean slot1Accepted;
            @NotNull @Override public ItemStack extractItem(int slot, int amount, boolean sim) {
                if (slot == 2 && !sim) return new ItemStack(Items.COAL, 1);
                return super.extractItem(slot, amount, sim);
            }
            @NotNull @Override public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean sim) {
                if (!sim && slot == 1 && stack.getItem() == Items.STICK && stack.getCount() == 4 && !slot1Accepted) {
                    slot1Accepted = true;
                    ItemStack rem = stack.copy();
                    rem.shrink(1);
                    return rem;
                }
                if (!sim && slot == 0 && stack.getItem() == Items.STICK && stack.getCount() != 2) {
                    slot0Fallback.set(stack.getCount());
                }
                return stack;
            }
        };
    }
}
