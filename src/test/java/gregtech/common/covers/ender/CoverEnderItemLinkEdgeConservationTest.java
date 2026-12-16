package gregtech.common.covers.ender;

import gregtech.api.capability.impl.ItemHandlerDelegate;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.capability.impl.ItemHandlerProxy;
import gregtech.api.util.virtualregistry.VirtualChest;
import gregtech.common.covers.CoverConveyor;
import gregtech.common.covers.filter.SimpleItemFilter;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.INBTSerializable;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static gregtech.common.covers.ender.CoverEnderItemLinkConservationTest.DEFAULT_KEY;
import static gregtech.common.covers.ender.CoverEnderItemLinkConservationTest.clearChannels;
import static gregtech.common.covers.ender.CoverEnderItemLinkConservationTest.countItem;
import static gregtech.common.covers.ender.CoverEnderItemLinkConservationTest.createLink;
import static gregtech.common.covers.ender.CoverEnderItemLinkConservationTest.hasChannel;
import static gregtech.common.covers.ender.CoverEnderItemLinkConservationTest.restoreDefaultAndCap;
import static gregtech.common.covers.ender.CoverEnderItemLinkConservationTest.tickRange;
import static gregtech.common.covers.ender.CoverEnderItemLinkConservationTest.trackChannel;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoverEnderItemLinkEdgeConservationTest {

    private static Capability<IItemHandler> prevCap;
    private static boolean hadDefault;
    private final List<String> created = new ArrayList<>();

    @BeforeAll
    static void setUpStatic() {
        prevCap = ItemHandlerTestSupport.initItemHandlerCapability();
        hadDefault = hasChannel(DEFAULT_KEY);
    }

    @AfterEach
    void tearDownChannels() {
        clearChannels(created);
    }

    @AfterAll
    static void tearDownStatic() {
        restoreDefaultAndCap(hadDefault, prevCap);
    }

    @Test
    void exportAbortsSafelyOnContractViolatingTargetWithoutDupe() {
        ItemStackHandler buggy = new ItemStackHandler(2) {
            @NotNull @Override public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean sim) {
                if (sim) return ItemStack.EMPTY;
                if (slot == 0) {
                    ItemStack part = ItemHandlerHelper.copyStackWithSize(stack, Math.min(2, stack.getCount()));
                    super.insertItem(0, part, false);
                    return ItemHandlerHelper.copyStackWithSize(stack, stack.getCount() - part.getCount());
                }
                return new ItemStack(Items.STICK, 20);
            }
        };
        AtomicLong timer = new AtomicLong(0L);
        IItemHandler channel = trackChannel(created, 0x9B100005);
        CoverEnderItemLink cover = createLink(created, timer, buggy, CoverConveyor.ConveyorMode.EXPORT, 0x9B100005);
        channel.insertItem(0, new ItemStack(Items.STICK, 8), false);
        channel.insertItem(1, new ItemStack(Items.IRON_INGOT, 4), false);

        tickRange(timer, cover, 20L, 25L);
        assertEquals(2, buggy.getStackInSlot(0).getCount());
        assertEquals(6, countItem(channel, Items.STICK));
        assertEquals(4, countItem(channel, Items.IRON_INGOT));
        assertEquals(CoverEnderItemLink.TRANSFER_RATE - 2, cover.itemsLeftToTransferLastSecond);
    }

    @Test
    void exportContinuesToLaterSlotAfterCleanZeroDeliveryRollback() {
        ItemStackHandler selective = new ItemStackHandler(2) {
            @NotNull @Override public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean sim) {
                if (!sim && stack.getItem() == Items.STICK) return stack;
                return super.insertItem(slot, stack, sim);
            }
        };
        AtomicLong timer = new AtomicLong(0L);
        IItemHandler channel = trackChannel(created, 0x9B100006);
        CoverEnderItemLink cover = createLink(created, timer, selective, CoverConveyor.ConveyorMode.EXPORT, 0x9B100006);
        channel.insertItem(0, new ItemStack(Items.STICK, 8), false);
        channel.insertItem(1, new ItemStack(Items.IRON_INGOT, 4), false);

        tickRange(timer, cover, 20L, 25L);
        assertEquals(8, countItem(channel, Items.STICK));
        assertEquals(0, countItem(channel, Items.IRON_INGOT));
        assertEquals(0, countItem(selective, Items.STICK));
        assertEquals(4, countItem(selective, Items.IRON_INGOT));
        assertEquals(CoverEnderItemLink.TRANSFER_RATE - 4, cover.itemsLeftToTransferLastSecond);
    }

    @Test
    void importUpdateHonorsFilterAndAccountsConfirmedQuotaOnLinkedChannel() {
        ItemStackHandler hostInv = new ItemStackHandler(2);
        hostInv.setStackInSlot(0, new ItemStack(Items.STICK, 8));
        hostInv.setStackInSlot(1, new ItemStack(Items.COAL, 5));
        AtomicLong timer = new AtomicLong(0L);
        IItemHandler channel = trackChannel(created, 0x9B100007);
        CoverEnderItemLink cover = createLink(created, timer, hostInv, CoverConveyor.ConveyorMode.IMPORT, 0x9B100007);
        SimpleItemFilter filter = new SimpleItemFilter(new ItemStack(Items.PAPER));
        filter.getFilterReader().setStackInSlot(0, new ItemStack(Items.STICK));
        cover.getItemFilterContainer().setFilter(filter);

        tickRange(timer, cover, 20L, 25L);
        assertEquals(8, countItem(channel, Items.STICK));
        assertEquals(0, countItem(channel, Items.COAL));
        assertTrue(hostInv.getStackInSlot(0).isEmpty());
        assertEquals(5, hostInv.getStackInSlot(1).getCount());
        assertEquals(CoverEnderItemLink.TRANSFER_RATE - 8, cover.itemsLeftToTransferLastSecond);
    }

    @Test
    void importConservesRemainderToProxyOutputAndHandlesNullHost() {
        ItemStackHandler importItems = new ItemStackHandler(1);
        ItemStackHandler exportItems = new ItemStackHandler(2);
        exportItems.setStackInSlot(0, new ItemStack(Items.STICK, 8));
        exportItems.setStackInSlot(1, new ItemStack(Items.COAL, 5));
        ItemHandlerProxy proxy = new ItemHandlerProxy(importItems, exportItems);
        ItemStackHandler backing = new ItemStackHandler(1);
        backing.setStackInSlot(0, new ItemStack(Items.STICK, 60));
        IItemHandler dualAlias = new ItemHandlerList(
                new ItemHandlerDelegate(backing), new ItemHandlerDelegate(backing));
        AtomicLong timer = new AtomicLong(0L);
        CoverEnderItemLink cover = createLink(created, timer, null, CoverConveyor.ConveyorMode.IMPORT, 0x9B100008);
        SimpleItemFilter filter = new SimpleItemFilter(new ItemStack(Items.PAPER));
        filter.getFilterReader().setStackInSlot(0, new ItemStack(Items.STICK));
        cover.getItemFilterContainer().setFilter(filter);

        tickRange(timer, cover, 1L, 25L);
        assertEquals(CoverEnderItemLink.TRANSFER_RATE, cover.itemsLeftToTransferLastSecond);
        assertEquals(4, cover.doTransferItemsAny(proxy, dualAlias, 100));
        assertEquals(64, backing.getStackInSlot(0).getCount());
        assertEquals(4, exportItems.getStackInSlot(0).getCount());
        assertEquals(5, exportItems.getStackInSlot(1).getCount());
        assertTrue(importItems.getStackInSlot(0).isEmpty());
    }

    @Test
    @SuppressWarnings("unchecked")
    void enderChannelAndVirtualChestNbtDeserializationRestoresCustomSlotSize() {
        IItemHandler channel = trackChannel(created, 0x9B100009);
        INBTSerializable<NBTTagCompound> nbtCap = (INBTSerializable<NBTTagCompound>) channel;
        NBTTagCompound channelTag = nbtCap.serializeNBT();
        channelTag.setInteger("Size", 8);
        nbtCap.deserializeNBT(channelTag);
        assertEquals(8, channel.getSlots());

        VirtualChest chest = new VirtualChest();
        NBTTagCompound chestTag = chest.serializeNBT();
        chestTag.getCompoundTag("handler").setInteger("Size", 8);
        chest.deserializeNBT(chestTag);
        assertEquals(8, chest.getSlots());
    }
}
