package gregtech.common.covers.ender;

import gregtech.api.capability.impl.ItemHandlerDelegate;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.util.virtualregistry.VirtualContainerRegistry;
import gregtech.common.covers.CoverConveyor;
import gregtech.common.covers.CoverItemVoiding;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CoverEnderItemLinkConservationTest {

    static final EnumFacing SIDE = EnumFacing.EAST;
    static final UUID PLACER = new UUID(0L, 92L);
    static final String DEFAULT_KEY = "EILink#FFFFFFFF";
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
    void exportToDualAliasConservesRemainderAndAccountsConfirmedQuota() {
        ItemStackHandler backing = new ItemStackHandler(1);
        backing.setStackInSlot(0, new ItemStack(Items.STICK, 60));
        IItemHandler dualAlias = new ItemHandlerList(
                new ItemHandlerDelegate(backing), new ItemHandlerDelegate(backing));
        AtomicLong timer = new AtomicLong(0L);
        IItemHandler channel = trackChannel(created, 0x9B100001);
        CoverEnderItemLink cover = createLink(created, timer, dualAlias, CoverConveyor.ConveyorMode.EXPORT, 0x9B100001);
        channel.insertItem(0, new ItemStack(Items.STICK, 8), false);

        tickRange(timer, cover, 20L, 25L);
        assertEquals(64, backing.getStackInSlot(0).getCount());
        assertEquals(4, countItem(channel, Items.STICK));
        assertEquals(CoverEnderItemLink.TRANSFER_RATE - 4, cover.itemsLeftToTransferLastSecond);

        tickRange(timer, cover, 26L, 35L);
        assertEquals(4, countItem(channel, Items.STICK));
        assertEquals(CoverEnderItemLink.TRANSFER_RATE - 4, cover.itemsLeftToTransferLastSecond);
    }

    @Test
    void exportToFullTargetRefusesAllAndLeavesQuotaUnchanged() {
        ItemStackHandler full = new ItemStackHandler(1);
        full.setStackInSlot(0, new ItemStack(Items.STICK, 64));
        AtomicLong timer = new AtomicLong(0L);
        IItemHandler channel = trackChannel(created, 0x9B100002);
        CoverEnderItemLink cover = createLink(created, timer, full, CoverConveyor.ConveyorMode.EXPORT, 0x9B100002);
        channel.insertItem(0, new ItemStack(Items.STICK, 8), false);

        tickRange(timer, cover, 20L, 25L);
        assertEquals(64, full.getStackInSlot(0).getCount());
        assertEquals(8, countItem(channel, Items.STICK));
        assertEquals(CoverEnderItemLink.TRANSFER_RATE, cover.itemsLeftToTransferLastSecond);
    }

    @Test
    void exportToEmptyAndActiveVoidingTargetsTransfersAllEight() {
        ItemStackHandler empty = new ItemStackHandler(1);
        AtomicLong timer = new AtomicLong(0L);
        IItemHandler chanA = trackChannel(created, 0x9B100003);
        CoverEnderItemLink coverA = createLink(created, timer, empty, CoverConveyor.ConveyorMode.EXPORT, 0x9B100003);
        chanA.insertItem(0, new ItemStack(Items.STICK, 8), false);
        tickRange(timer, coverA, 20L, 25L);
        assertEquals(8, empty.getStackInSlot(0).getCount());
        assertEquals(0, countItem(chanA, Items.STICK));
        assertEquals(CoverEnderItemLink.TRANSFER_RATE - 8, coverA.itemsLeftToTransferLastSecond);

        CoverDefinition voidDef = new CoverDefinition(
                new ResourceLocation("gregtech", "test_void"), (d, v, s) -> null, ItemStack.EMPTY);
        IItemHandler voiding = new CoverItemVoiding(voidDef, mock(CoverableView.class), SIDE)
                .getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        IItemHandler chanB = trackChannel(created, 0x9B100004);
        CoverEnderItemLink coverB = createLink(created, timer, voiding, CoverConveyor.ConveyorMode.EXPORT, 0x9B100004);
        chanB.insertItem(0, new ItemStack(Items.STICK, 8), false);
        tickRange(timer, coverB, 20L, 25L);
        assertEquals(0, countItem(chanB, Items.STICK));
        assertEquals(CoverEnderItemLink.TRANSFER_RATE - 8, coverB.itemsLeftToTransferLastSecond);
    }

    static CoverEnderItemLink createLink(List<String> created, AtomicLong timer, IItemHandler hostInv,
                                         CoverConveyor.ConveyorMode mode, int frequency) {
        trackChannel(created, frequency);
        AtomicReference<IItemHandler> ref = new AtomicReference<>(hostInv);
        CoverableView host = mock(CoverableView.class);
        when(host.getOffsetTimer()).thenAnswer(inv -> timer.get());
        when(host.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, SIDE)).thenAnswer(inv -> ref.get());
        CoverDefinition def = new CoverDefinition(
                new ResourceLocation("gregtech", "test_eil_cons"), CoverEnderItemLink::new, ItemStack.EMPTY);
        CoverEnderItemLink cover = new CoverEnderItemLink(def, host, SIDE);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("ConveyorMode", mode.ordinal());
        tag.setTag("Filter", new NBTTagCompound());
        tag.setBoolean("WorkingAllowed", true);
        tag.setBoolean("IOAllowed", true);
        tag.setBoolean("Private", false);
        tag.setString("PlacedUUID", PLACER.toString());
        tag.setInteger("Frequency", frequency);
        cover.readFromNBT(tag);
        return cover;
    }

    static IItemHandler trackChannel(List<String> created, int frequency) {
        String key = "EILink#" + Integer.toHexString(frequency).toUpperCase();
        if (!hasChannel(key) && !created.contains(key)) created.add(key);
        return VirtualContainerRegistry.getContainerCreate(key, null);
    }

    static boolean hasChannel(String key) {
        Map<String, ?> map = VirtualContainerRegistry.getContainerMap().get(null);
        return map != null && map.containsKey(key);
    }

    static void clearChannels(List<String> created) {
        for (String key : created) VirtualContainerRegistry.delContainer(key, null, true);
        created.clear();
    }

    static void restoreDefaultAndCap(boolean hadDefault, Capability<IItemHandler> prevCap) {
        if (!hadDefault && hasChannel(DEFAULT_KEY)) VirtualContainerRegistry.delContainer(DEFAULT_KEY, null, true);
        ItemHandlerTestSupport.restoreItemHandlerCapability(prevCap);
    }

    static void tickRange(AtomicLong timer, CoverEnderItemLink cover, long from, long to) {
        for (long t = from; t <= to; t++) { timer.set(t); cover.update(); }
    }

    static int countItem(IItemHandler h, Item item) {
        int total = 0;
        for (int i = 0; i < h.getSlots(); i++) {
            ItemStack s = h.getStackInSlot(i);
            if (!s.isEmpty() && s.getItem() == item) total += s.getCount();
        }
        return total;
    }
}
