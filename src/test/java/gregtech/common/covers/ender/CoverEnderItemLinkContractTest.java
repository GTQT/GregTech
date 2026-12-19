package gregtech.common.covers.ender;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IControllable;
import gregtech.api.capability.ISlotModifiableHandler;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.util.virtualregistry.VirtualChest;
import gregtech.api.util.virtualregistry.VirtualEnderRegistry;
import gregtech.common.covers.CoverConveyor.ConveyorMode;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CoverEnderItemLinkContractTest {

    private static final UUID OWNER = new UUID(3L, 4L);
    private static final UUID OTHER = new UUID(5L, 6L);
    private static Capability<IItemHandler> prevItemCap;
    private static Capability<IControllable> prevControlCap;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void init() {
        prevItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
        prevControlCap = GregtechTileCapabilities.CAPABILITY_CONTROLLABLE;
        if (GregtechTileCapabilities.CAPABILITY_CONTROLLABLE == null) {
            GregtechTileCapabilities.CAPABILITY_CONTROLLABLE = mock(Capability.class, CALLS_REAL_METHODS);
        }
    }

    @AfterEach
    void tearDownSession() {
        VirtualEnderRegistry.endTestSession();
    }

    @AfterAll
    static void restore() {
        ItemHandlerTestSupport.restoreItemHandlerCapability(prevItemCap);
        GregtechTileCapabilities.CAPABILITY_CONTROLLABLE = prevControlCap;
    }

    private static CoverEnderItemLink createLink(CoverableView host) {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_eil_contract"),
                CoverEnderItemLink::new, ItemStack.EMPTY);
        CoverEnderItemLink link = new CoverEnderItemLink(def, host, EnumFacing.NORTH) {
            @Override protected boolean isSameTeam(@NotNull UUID owner, @NotNull UUID other) { return false; }
        };
        when(host.isValid()).thenReturn(true);
        when(host.getCoverAtSide(EnumFacing.NORTH)).thenReturn(link);
        return link;
    }

    @Test
    void metadataCanAttachCapabilitiesAndNbtOrdinalFallbackWork() {
        CoverableView host = mock(CoverableView.class);
        when(host.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.WEST)).thenReturn(true);
        CoverEnderItemLink link = createLink(host);

        assertFalse(link.canAttach(host, EnumFacing.NORTH));
        assertTrue(link.canAttach(host, EnumFacing.WEST));
        assertEquals(220, link.getPanelHeight());
        assertNotNull(link.getItemFilterContainer());
        assertFalse(link.isIOEnabled());
        assertSame(link, link.getCapability(GregtechTileCapabilities.CAPABILITY_CONTROLLABLE, null));
        assertEquals("fb", link.getCapability(null, "fb"));

        link.setConveyorMode(ConveyorMode.EXPORT);
        NBTTagCompound tag = new NBTTagCompound();
        link.writeToNBT(tag);
        link.readFromNBT(tag);
        assertEquals(ConveyorMode.EXPORT, link.getConveyorMode());
        tag.setInteger("ConveyorMode", 42);
        link.readFromNBT(tag);
        assertEquals(ConveyorMode.IMPORT, link.getConveyorMode());
        tag.setInteger("ConveyorMode", -2);
        link.readFromNBT(tag);
        assertEquals(ConveyorMode.IMPORT, link.getConveyorMode());
    }

    @Test
    void moveInventoryItemsRejectsInvalidBoundsAndBreaksOnSimContractViolation() {
        CoverEnderItemLink link = createLink(mock(CoverableView.class));
        ItemStackHandler src = new ItemStackHandler(1);
        src.setStackInSlot(0, new ItemStack(Items.STICK, 8));
        ItemStackHandler badTarget = new ItemStackHandler(1) {
            @NotNull @Override public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean sim) {
                return new ItemStack(Items.DIAMOND, 4);
            }
        };

        assertEquals(0, link.moveInventoryItems(null, badTarget, 8));
        assertEquals(0, link.moveInventoryItems(src, null, 8));
        assertEquals(0, link.moveInventoryItems(src, badTarget, 0));
        assertEquals(0, link.moveInventoryItems(src, badTarget, 8));
        assertEquals(8, src.getStackInSlot(0).getCount());
    }

    @Test
    void accessCheckedHandlerIsReadOnlyAndEnforcesOwnership() {
        VirtualEnderRegistry.beginTestSession();
        CoverableView host = mock(CoverableView.class);
        CoverEnderItemLink link = createLink(host);
        link.applyServerBindingChange(0x000000BB, true, OWNER, true);
        IItemHandler raw = link.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        raw.insertItem(0, new ItemStack(Items.DIAMOND, 7), false);

        IItemHandlerModifiable ownerView = link.createAccessCheckedHandler(OWNER);
        IItemHandlerModifiable otherView = link.createAccessCheckedHandler(OTHER);
        ISlotModifiableHandler slotFlags = (ISlotModifiableHandler) ownerView;

        assertEquals(VirtualChest.DEFAULT_SIZE, ownerView.getSlots());
        assertEquals(7, ownerView.getStackInSlot(0).getCount());
        assertEquals(64, ownerView.getSlotLimit(0));
        assertTrue(otherView.getStackInSlot(0).isEmpty());
        assertEquals(0, otherView.getSlotLimit(0));

        ItemStack probe = new ItemStack(Items.STICK, 1);
        assertSame(probe, ownerView.insertItem(0, probe, false));
        assertTrue(ownerView.extractItem(0, 1, false).isEmpty());
        assertFalse(ownerView.isItemValid(0, probe));
        assertFalse(slotFlags.isSlotModifiable(0));
        assertFalse(slotFlags.isSlotInsertReversible(0));
        ownerView.setStackInSlot(0, ItemStack.EMPTY);
        assertEquals(7, ownerView.getStackInSlot(0).getCount());
    }
}
