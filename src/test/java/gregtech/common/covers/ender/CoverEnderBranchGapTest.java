package gregtech.common.covers.ender;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.util.virtualregistry.EntryTypes;
import gregtech.api.util.virtualregistry.VirtualEnderRegistry;
import gregtech.api.util.virtualregistry.VirtualEntry;
import gregtech.api.util.virtualregistry.entries.VirtualTank;
import gregtech.common.covers.CoverConveyor.ConveyorMode;
import gregtech.common.covers.ender.EnderSelectorSyncHandler.PageSnapshot;
import gregtech.common.covers.ender.EnderSelectorSyncHandler.RowSnapshot;
import gregtech.testutil.ItemHandlerTestSupport;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CoverEnderBranchGapTest {

    private static final UUID OWNER = new UUID(4L, 12L);
    private static final UUID OTHER = new UUID(8L, 16L);
    private static Capability<IItemHandler> prevItemCap;
    private static Capability<IFluidHandler> prevFluidCap;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void init() {
        prevItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
        prevFluidCap = CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY;
        if (CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY == null) {
            CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = mock(Capability.class, CALLS_REAL_METHODS);
        }
    }

    @AfterEach
    void tearDownSession() {
        VirtualEnderRegistry.endTestSession();
    }

    @AfterAll
    static void restore() {
        CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = prevFluidCap;
        ItemHandlerTestSupport.restoreItemHandlerCapability(prevItemCap);
    }

    private static CoverEnderFluidLink fluidLink(CoverableView host) {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_efl_gap"),
                CoverEnderFluidLink::new, ItemStack.EMPTY);
        CoverEnderFluidLink link = new CoverEnderFluidLink(def, host, EnumFacing.NORTH) {
            @Override protected boolean isSameTeam(@NotNull UUID owner, @NotNull UUID other) { return false; }
        };
        when(host.isValid()).thenReturn(true);
        when(host.getCoverAtSide(EnumFacing.NORTH)).thenReturn(link);
        return link;
    }

    private static CoverEnderItemLink itemLink(CoverableView host) {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_eil_gap"),
                CoverEnderItemLink::new, ItemStack.EMPTY);
        CoverEnderItemLink link = new CoverEnderItemLink(def, host, EnumFacing.NORTH) {
            @Override protected boolean isSameTeam(@NotNull UUID owner, @NotNull UUID other) { return false; }
        };
        when(host.isValid()).thenReturn(true);
        when(host.getCoverAtSide(EnumFacing.NORTH)).thenReturn(link);
        return link;
    }

    @Test
    void abstractEnderLinkHandlesClientColorEditsAndWritesOwnerUuid() {
        CoverableView host = mock(CoverableView.class);
        when(host.getWorld()).thenReturn(new QueuedUnloadTestWorld(true));
        CoverEnderFluidLink link = fluidLink(host);
        link.onUiColorChanged("00001234", OWNER, true);
        assertEquals("00001234", link.getColorStr());
        link.onUiColorChanged("00001234", OWNER, true);
        assertEquals("00001234", link.getColorStr());

        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean("Private", true);
        tag.setString("PlacedUUID", OWNER.toString());
        tag.setInteger("Frequency", 0x00005678);
        link.readFromNBT(tag);
        link.onUiColorChanged("00009999", OTHER, true);
        assertEquals("00005678", link.getColorStr());
        link.onUiColorChanged("00009999", OWNER, true);
        assertEquals("00009999", link.getColorStr());

        NBTTagCompound saved = new NBTTagCompound();
        link.writeToNBT(saved);
        assertEquals(OWNER.toString(), saved.getString("PlacedUUID"));
    }

    @Test
    void fluidAndItemLinksHandleNullHandlerUnlinkedTanksAndEmptyExtract() {
        VirtualEnderRegistry.beginTestSession();
        CoverableView host = mock(CoverableView.class);
        CoverEnderFluidLink fl = fluidLink(host);
        VirtualTank tank = VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_FLUID, "EFLink#00000033");
        fl.transferFluids(tank);
        IFluidTank unlinked = fl.createAccessCheckedTank(OWNER);
        assertNull(unlinked.getFluid());
        assertEquals(0, unlinked.getFluidAmount());

        CoverEnderItemLink il = itemLink(host);
        il.setConveyorMode(ConveyorMode.EXPORT);
        ItemStackHandler lie = new ItemStackHandler(1) {
            @NotNull @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return simulate ? new ItemStack(Items.STICK, 4) : ItemStack.EMPTY;
            }
        };
        lie.setStackInSlot(0, new ItemStack(Items.STICK, 4));
        assertEquals(0, il.doTransferItemsAny(new ItemStackHandler(1), lie, 4));
        assertEquals(0, il.moveInventoryItems(lie, new ItemStackHandler(1), -1));
    }

    @Test
    void pageSnapshotAndRowSnapshotDetectEveryFieldChange() {
        RowSnapshot a = new RowSnapshot(1L, 0x10, "EFLink#00000010", "a", 1, true,
                EnderSelectorSyncHandler.PREVIEW_EMPTY, ItemStack.EMPTY, 0, null);
        RowSnapshot b = new RowSnapshot(2L, 0x10, "EFLink#00000010", "a", 1, true,
                EnderSelectorSyncHandler.PREVIEW_EMPTY, ItemStack.EMPTY, 0, null);
        RowSnapshot c = new RowSnapshot(1L, 0x11, "EFLink#00000010", "a", 1, true,
                EnderSelectorSyncHandler.PREVIEW_EMPTY, ItemStack.EMPTY, 0, null);
        RowSnapshot d = new RowSnapshot(1L, 0x10, "EFLink#00000010", "a", 1, false,
                EnderSelectorSyncHandler.PREVIEW_EMPTY, ItemStack.EMPTY, 0, null);
        RowSnapshot e = new RowSnapshot(1L, 0x10, "EFLink#00000010", "b", 1, true,
                EnderSelectorSyncHandler.PREVIEW_EMPTY, ItemStack.EMPTY, 0, null);
        assertFalse(a.sameAs(b));
        assertFalse(a.sameAs(c));
        assertFalse(a.sameAs(d));
        assertFalse(a.sameAs(e));

        PageSnapshot base = new PageSnapshot(0, 1, 1, VirtualEntry.DEFAULT_COLOR_INT, true, false,
                Collections.singletonList(a));
        assertFalse(base.sameAs(new PageSnapshot(0, 2, 1, VirtualEntry.DEFAULT_COLOR_INT, true, false,
                Collections.singletonList(a))));
        assertFalse(base.sameAs(new PageSnapshot(0, 1, 2, VirtualEntry.DEFAULT_COLOR_INT, true, false,
                Collections.singletonList(a))));
        assertFalse(base.sameAs(new PageSnapshot(0, 1, 1, 0x123, true, false,
                Collections.singletonList(a))));
        assertFalse(base.sameAs(new PageSnapshot(0, 1, 1, VirtualEntry.DEFAULT_COLOR_INT, false, false,
                Collections.singletonList(a))));
        assertFalse(base.sameAs(new PageSnapshot(0, 1, 1, VirtualEntry.DEFAULT_COLOR_INT, true, true,
                Collections.singletonList(a))));
    }

    @Test
    void selectorDetachedSnapshotAndConflictStatusWorkCleanly() {
        VirtualEnderRegistry.beginTestSession();
        CoverableView host = mock(CoverableView.class);
        CoverEnderFluidLink cover = fluidLink(host);
        when(host.isValid()).thenReturn(false);
        EnderSelectorSyncHandler<VirtualTank> sh = new EnderSelectorSyncHandler<>(cover, EntryTypes.ENDER_FLUID, OWNER);
        PageSnapshot detached = sh.computeServerPageSnapshot(0);
        assertFalse(detached.canEdit);
        assertTrue(detached.rows.isEmpty());
        assertEquals(VirtualEnderRegistry.EditStatus.DENIED,
                sh.handleEditDescription(1L, "EFLink#00000001", 0, "x").getStatus());
        assertEquals(2, sh.handleDelete(1L, "EFLink#00000001"));
    }
}
