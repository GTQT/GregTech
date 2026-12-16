package gregtech.common.covers.ender;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.util.virtualregistry.EntryTypes;
import gregtech.api.util.virtualregistry.VirtualEnderRegistry;
import gregtech.api.util.virtualregistry.VirtualEntry;
import gregtech.common.covers.CoverConveyor;

import net.minecraft.init.Bootstrap;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EnderItemLinkTransferTest {

    private static final EnumFacing SIDE = EnumFacing.EAST;
    private static final UUID PLACER_UUID = new UUID(0L, 60L);

    private static Capability<IItemHandler> previousItemCap;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void setUpStaticState() {
        Bootstrap.register();
        previousItemCap = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = mock(Capability.class, CALLS_REAL_METHODS);
    }

    @BeforeEach
    void setUpSession() {
        VirtualEnderRegistry.beginTestSession();
    }

    @AfterEach
    void tearDownSession() {
        VirtualEnderRegistry.endTestSession();
    }

    @AfterAll
    static void tearDownStaticState() {
        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = previousItemCap;
    }

    @Test
    void importWithNullHostDoesNotThrowPreservesChannelAndRefreshesQuota() {
        AtomicLong timer = new AtomicLong(1L);
        AtomicReference<IItemHandler> hostHandler = new AtomicReference<>(null);
        int freq = 0x00600001;
        IItemHandler channel = createChannel(freq);
        CoverEnderItemLink cover = createConfiguredLink(timer, hostHandler, CoverConveyor.ConveyorMode.IMPORT, freq);
        channel.insertItem(0, new ItemStack(Items.IRON_INGOT, 3), false);

        tickRange(timer, cover, 1L, 25L);
        assertEquals(3, countItem(channel, Items.IRON_INGOT));

        ItemStackHandler attached = new ItemStackHandler(1);
        attached.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 2));
        hostHandler.set(attached);
        tickRange(timer, cover, 26L, 30L);

        assertTrue(attached.getStackInSlot(0).isEmpty());
        assertEquals(3, countItem(channel, Items.IRON_INGOT));
        assertEquals(2, countItem(channel, Items.GOLD_INGOT));
    }

    @Test
    void exportWithNullHostDoesNotThrowAndConservesChannelItems() {
        AtomicLong timer = new AtomicLong(1L);
        AtomicReference<IItemHandler> hostHandler = new AtomicReference<>(null);
        int freq = 0x00600002;
        IItemHandler channel = createChannel(freq);
        CoverEnderItemLink cover = createConfiguredLink(timer, hostHandler, CoverConveyor.ConveyorMode.EXPORT, freq);
        channel.insertItem(0, new ItemStack(Items.IRON_INGOT, 5), false);

        tickRange(timer, cover, 1L, 30L);

        assertEquals(5, countItem(channel, Items.IRON_INGOT));
    }

    @Test
    void importTransfersItemsFromRealHostInventory() {
        AtomicLong timer = new AtomicLong(1L);
        ItemStackHandler hostInv = new ItemStackHandler(1);
        hostInv.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 4));
        int freq = 0x00600003;
        IItemHandler channel = createChannel(freq);
        CoverEnderItemLink cover = createConfiguredLink(
                timer, new AtomicReference<>(hostInv), CoverConveyor.ConveyorMode.IMPORT, freq);

        tickRange(timer, cover, 1L, 25L);

        assertTrue(hostInv.getStackInSlot(0).isEmpty());
        assertEquals(4, countItem(channel, Items.IRON_INGOT));
    }

    @Test
    void exportTransfersItemsToRealHostInventory() {
        AtomicLong timer = new AtomicLong(1L);
        ItemStackHandler hostInv = new ItemStackHandler(1);
        int freq = 0x00600004;
        IItemHandler channel = createChannel(freq);
        CoverEnderItemLink cover = createConfiguredLink(
                timer, new AtomicReference<>(hostInv), CoverConveyor.ConveyorMode.EXPORT, freq);
        channel.insertItem(0, new ItemStack(Items.IRON_INGOT, 6), false);

        tickRange(timer, cover, 1L, 25L);

        assertEquals(0, countItem(channel, Items.IRON_INGOT));
        assertEquals(6, countItem(hostInv, Items.IRON_INGOT));
    }

    private CoverEnderItemLink createConfiguredLink(AtomicLong timer, AtomicReference<IItemHandler> hostHandler,
                                                    CoverConveyor.ConveyorMode mode, int frequency) {
        CoverableView host = mock(CoverableView.class);
        when(host.getOffsetTimer()).thenAnswer(inv -> timer.get());
        when(host.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, SIDE))
                .thenAnswer(inv -> hostHandler.get());

        CoverDefinition def = new CoverDefinition(
                new ResourceLocation("gregtech", "test_ender_item_link"), CoverEnderItemLink::new, ItemStack.EMPTY);
        CoverEnderItemLink cover = new CoverEnderItemLink(def, host, SIDE);
        when(host.isValid()).thenReturn(true);
        when(host.getCoverAtSide(SIDE)).thenReturn(cover);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("ConveyorMode", mode.ordinal());
        tag.setTag("Filter", new NBTTagCompound());
        tag.setBoolean("WorkingAllowed", true);
        tag.setBoolean("IOAllowed", true);
        tag.setBoolean("Private", false);
        tag.setString("PlacedUUID", PLACER_UUID.toString());
        tag.setInteger("Frequency", frequency);
        cover.readFromNBT(tag);
        return cover;
    }

    private IItemHandler createChannel(int frequency) {
        String key = "EILink#" + VirtualEntry.formatColor(frequency);
        return VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_ITEM, key);
    }

    private static void tickRange(AtomicLong timer, CoverEnderItemLink cover, long startTick, long endTick) {
        for (long t = startTick; t <= endTick; t++) {
            timer.set(t);
            cover.update();
        }
    }

    private static int countItem(IItemHandler handler, Item item) {
        int total = 0;
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (!stack.isEmpty() && stack.getItem() == item) {
                total += stack.getCount();
            }
        }
        return total;
    }
}
