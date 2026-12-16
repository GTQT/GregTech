package gregtech.common.covers.ender;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.util.FluidTankSwitchShim;
import gregtech.api.util.virtualregistry.EntryTypes;
import gregtech.api.util.virtualregistry.VirtualEnderRegistry;
import gregtech.api.util.virtualregistry.VirtualEntry;
import gregtech.api.util.virtualregistry.entries.VirtualTank;
import gregtech.common.covers.CoverConveyor;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CoverEnderLinkLifecycleTest {

    private static final EnumFacing SIDE = EnumFacing.NORTH;
    private static final UUID OWNER = new UUID(1L, 100L);
    private static Capability<IItemHandler> prevItemCap;
    private static Capability<IFluidHandler> prevFluidCap;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void setUpCaps() {
        prevItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
        prevFluidCap = CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY;
        CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = mock(Capability.class, CALLS_REAL_METHODS);
    }

    @AfterEach
    void tearDownSession() {
        VirtualEnderRegistry.endTestSession();
    }

    @AfterAll
    static void tearDownCaps() {
        ItemHandlerTestSupport.restoreItemHandlerCapability(prevItemCap);
        CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = prevFluidCap;
    }

    @Test
    void constructorAndReadFromNbtDoNotRegisterChannelsAndDefaultMissingFrequencyDisabled() {
        CoverEnderItemLink itemCover = newItemCover(new AtomicLong(0L), null);
        CoverEnderFluidLink fluidCover = newFluidCover();
        assertFalse(itemCover.allowsCopyPasteTool());
        assertFalse(fluidCover.allowsCopyPasteTool());
        assertEquals(VirtualEntry.DEFAULT_COLOR, itemCover.getColorStr());

        VirtualEnderRegistry.beginTestSession();
        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean("IOAllowed", true);
        tag.setBoolean("WorkingAllowed", true);
        itemCover.readFromNBT(tag);
        assertEquals(VirtualEntry.DEFAULT_COLOR, itemCover.getColorStr());
        assertFalse(itemCover.isLinked());
        assertTrue(VirtualEnderRegistry.getEntryNames(null, EntryTypes.ENDER_ITEM).isEmpty());

        tag.setInteger("Frequency", 0x00001234);
        itemCover.readFromNBT(tag);
        assertEquals("00001234", itemCover.getColorStr());
        assertTrue(VirtualEnderRegistry.getEntryNames(null, EntryTypes.ENDER_ITEM).isEmpty());
    }

    @Test
    void disabledAndOwnerlessPrivateStayUnboundAndStillRefreshQuota() {
        VirtualEnderRegistry.beginTestSession();
        AtomicLong timer = new AtomicLong(0L);
        ItemStackHandler hostInv = new ItemStackHandler(1);
        hostInv.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 8));
        CoverEnderItemLink cover = newItemCover(timer, hostInv);
        cover.setIoEnabled(true);
        cover.itemsLeftToTransferLastSecond = 0;

        timer.set(20L);
        cover.update();
        assertEquals(CoverEnderItemLink.TRANSFER_RATE, cover.itemsLeftToTransferLastSecond);
        assertEquals(8, hostInv.getStackInSlot(0).getCount());
        assertFalse(cover.isLinked());

        NBTTagCompound privNoOwner = new NBTTagCompound();
        privNoOwner.setBoolean("Private", true);
        privNoOwner.setBoolean("IOAllowed", true);
        privNoOwner.setInteger("Frequency", 0x00000001);
        cover.readFromNBT(privNoOwner);
        VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000001");
        cover.update();
        assertFalse(cover.isLinked());
        assertFalse(cover.canAccess(OWNER));
        assertEquals(8, hostInv.getStackInSlot(0).getCount());
    }

    @Test
    void initialAndIncrementalBindingSyncTransferOwnerPrivacyAndColorWithoutCreatingEntries() {
        CoverEnderItemLink serverCover = newItemCover(new AtomicLong(0L), null);
        VirtualEnderRegistry.beginTestSession();
        serverCover.applyServerBindingChange(0x00ABCDEF, true, OWNER, true);
        VirtualEnderRegistry.endTestSession();

        CoverEnderItemLink clientCover = newItemCover(new AtomicLong(0L), null);
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            serverCover.writeInitialSyncData(buf);
            clientCover.readInitialSyncData(buf);
            assertEquals("00ABCDEF", clientCover.getColorStr());
            assertTrue(clientCover.isPrivate());
            assertEquals(OWNER, clientCover.getPlayerUUID());

            buf.clear();
            serverCover.writeInitialSyncData(buf);
            clientCover.readCustomData(GregtechDataCodes.UPDATE_PRIVATE, buf);
            assertEquals("00ABCDEF", clientCover.getColorStr());
        } finally {
            buf.release();
        }
    }

    @Test
    void deletedChannelUnbindsOtherCoversAndFluidCapabilityExposesStableShim() {
        VirtualEnderRegistry.beginTestSession();
        CoverEnderFluidLink coverA = newFluidCover();
        CoverEnderFluidLink coverB = newFluidCover();
        coverA.updateColor("00000077");
        coverB.updateColor("00000077");
        IFluidHandler capB = coverB.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null);
        assertInstanceOf(FluidTankSwitchShim.class, capB);
        assertEquals(1000, capB.fill(new FluidStack(FluidRegistry.WATER, 1000), true));
        assertNotNull(capB.drain(1000, true));

        assertTrue(VirtualEnderRegistry.tryDeleteEntry(null, EntryTypes.ENDER_FLUID, "EFLink#00000077",
                VirtualTank::isEmpty));
        coverB.update();
        assertFalse(coverB.isLinked());
        assertEquals(0, capB.fill(new FluidStack(FluidRegistry.WATER, 1000), true));
        assertNull(VirtualEnderRegistry.getEntry(null, EntryTypes.ENDER_FLUID, "EFLink#00000077"));
    }

    static CoverEnderItemLink newItemCover(AtomicLong timer, IItemHandler hostInv) {
        CoverableView host = mock(CoverableView.class);
        when(host.getOffsetTimer()).thenAnswer(inv -> timer.get());
        when(host.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, SIDE)).thenReturn(hostInv);
        CoverDefinition def = new CoverDefinition(
                new ResourceLocation("gregtech", "test_eil_lifecycle"), CoverEnderItemLink::new, ItemStack.EMPTY);
        CoverEnderItemLink cover = new CoverEnderItemLink(def, host, SIDE) {

            @Override
            protected boolean isSameTeam(UUID owner, UUID other) {
                return false;
            }
        };
        when(host.isValid()).thenReturn(true);
        when(host.getCoverAtSide(SIDE)).thenReturn(cover);
        cover.setConveyorMode(CoverConveyor.ConveyorMode.IMPORT);
        return cover;
    }

    private static CoverEnderFluidLink newFluidCover() {
        CoverableView host = mock(CoverableView.class);
        CoverDefinition def = new CoverDefinition(
                new ResourceLocation("gregtech", "test_efl_lifecycle"), CoverEnderFluidLink::new, ItemStack.EMPTY);
        CoverEnderFluidLink cover = new CoverEnderFluidLink(def, host, SIDE);
        when(host.isValid()).thenReturn(true);
        when(host.getCoverAtSide(SIDE)).thenReturn(cover);
        return cover;
    }
}
