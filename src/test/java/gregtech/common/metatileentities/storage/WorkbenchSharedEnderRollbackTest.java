package gregtech.common.metatileentities.storage;

import gregtech.api.transfer.item.TransactionalItemStorage;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.api.util.ItemContainerSwitchShim;
import gregtech.api.util.virtualregistry.VirtualContainerRegistry;
import gregtech.common.covers.ItemFilterMode;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.INBTSerializable;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static gregtech.testutil.ItemHandlerTestSupport.wrapWithFilterCover;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchSharedEnderRollbackTest {

    private static final String CH_A = "EILink#64A80001";
    private static final String CH_B = "EILink#64A80002";
    private static Capability<IItemHandler> prevCap;

    @BeforeAll static void init() { prevCap = ItemHandlerTestSupport.initItemHandlerCapability(); }
    @AfterAll static void restore() { ItemHandlerTestSupport.restoreItemHandlerCapability(prevCap); }
    @AfterEach void cleanupChannels() { del(CH_A); del(CH_B); }

    @Test
    void channelSwitchDuringRealCommitRollsBackOriginalChannelWithoutDuplication() {
        var chA = open(CH_A);
        var chB = open(CH_B);
        var source = new ItemStackHandler(1);
        source.setStackInSlot(0, new ItemStack(Items.COAL, 1));
        var shim = new ItemContainerSwitchShim(chA);
        var filtered = wrapWithFilterCover(shim, ItemFilterMode.FILTER_INSERT, Items.COAL);
        var failing = new ItemStackHandler(1) {
            @Override
            public @NotNull ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) {
                if (sim) return ItemStack.EMPTY;
                shim.changeInventory(chB);
                return st;
            }
        };
        var sSource = TransactionalItemStorage.of(source);
        var sView = TransactionalItemStorage.of(QuantumWorkbenchInventory.combine(Collections.singletonList(filtered)));
        var sFail = TransactionalItemStorage.of(failing);

        try (var tx = Transaction.openOuter()) {
            assertTrue(sView.insert(0, sSource.extract(0, 1, tx), tx).isEmpty());
            assertTrue(sFail.insert(0, new ItemStack(Items.APPLE, 1), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertTrue(sView.drainRollbackOverflow().isEmpty());
        assertEquals(1, source.getStackInSlot(0).getCount());
        assertEquals(0, chA.getStackInSlot(0).getCount());
        assertEquals(0, chB.getStackInSlot(0).getCount());
    }

    @Test
    @SuppressWarnings("unchecked")
    void channelShrinkKeepingSlotZeroDuringRealCommitRollsBackWithoutDuplication() {
        var chA = open(CH_A);
        var source = new ItemStackHandler(1);
        source.setStackInSlot(0, new ItemStack(Items.COAL, 1));
        var shim = new ItemContainerSwitchShim(chA);
        var filtered = wrapWithFilterCover(shim, ItemFilterMode.FILTER_INSERT, Items.COAL);
        var failing = new ItemStackHandler(1) {
            @Override
            public @NotNull ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) {
                if (sim) return ItemStack.EMPTY;
                INBTSerializable<NBTTagCompound> nbtCap = (INBTSerializable<NBTTagCompound>) chA;
                NBTTagCompound tag = nbtCap.serializeNBT();
                tag.setInteger("Size", 8);
                nbtCap.deserializeNBT(tag);
                return st;
            }
        };
        var sSource = TransactionalItemStorage.of(source);
        var sView = TransactionalItemStorage.of(QuantumWorkbenchInventory.combine(Collections.singletonList(filtered)));
        var sFail = TransactionalItemStorage.of(failing);

        try (var tx = Transaction.openOuter()) {
            assertTrue(sView.insert(0, sSource.extract(0, 1, tx), tx).isEmpty());
            assertTrue(sFail.insert(0, new ItemStack(Items.APPLE, 1), tx).isEmpty());
            assertFalse(tx.tryCommit());
        }
        assertTrue(sView.drainRollbackOverflow().isEmpty());
        assertEquals(8, chA.getSlots());
        assertEquals(1, source.getStackInSlot(0).getCount());
        assertEquals(0, chA.getStackInSlot(0).getCount());
    }

    private static IItemHandlerModifiable open(String key) {
        return VirtualContainerRegistry.getContainerCreate(key, null);
    }

    private static void del(String key) {
        var map = VirtualContainerRegistry.getContainerMap().get(null);
        if (map != null && map.containsKey(key)) VirtualContainerRegistry.delContainer(key, null, true);
    }
}
