package gregtech.testutil;

import gregtech.api.capability.ISlotModifiableHandler;
import gregtech.api.capability.impl.ItemHandlerDelegate;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.common.covers.CoverConveyor;
import gregtech.common.covers.CoverItemFilter;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.covers.ManualImportExportMode;
import gregtech.common.covers.filter.SimpleItemFilter;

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
import net.minecraftforge.items.IItemHandlerModifiable;

import org.jetbrains.annotations.NotNull;
import org.mockito.Mockito;

public final class ItemHandlerTestSupport {

    private ItemHandlerTestSupport() {}

    @SuppressWarnings("unchecked")
    public static Capability<IItemHandler> initItemHandlerCapability() {
        Bootstrap.register();
        Capability<IItemHandler> previous = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
        if (CapabilityItemHandler.ITEM_HANDLER_CAPABILITY == null) {
            Capability<IItemHandler> cap = Mockito.mock(Capability.class);
            Mockito.when(cap.cast(Mockito.any())).thenAnswer(inv -> inv.getArgument(0));
            CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = cap;
        }
        return previous;
    }

    public static void restoreItemHandlerCapability(Capability<IItemHandler> previous) {
        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = previous;
    }

    public static IItemHandler wrapWithFilterCover(IItemHandler backing, ItemFilterMode mode, Item allowed) {
        return filterCover(mode, allowed).getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, backing);
    }

    public static CoverItemFilter filterCover(ItemFilterMode mode, Item allowed) {
        CoverDefinition def = new CoverDefinition(
                new ResourceLocation("gregtech", "test_filter"), (d, v, s) -> null, ItemStack.EMPTY);
        CoverItemFilter cover = new CoverItemFilter(
                def, Mockito.mock(CoverableView.class), EnumFacing.NORTH, "test", null);
        SimpleItemFilter filter = new SimpleItemFilter(new ItemStack(Items.PAPER));
        filter.getFilterReader().setStackInSlot(0, new ItemStack(allowed));
        cover.getFilterContainer().setFilter(filter);
        cover.setFilterMode(mode);
        return cover;
    }

    public static IItemHandler wrapWithConveyorCover(IItemHandler backing, CoverConveyor.ConveyorMode mode,
                                                     ManualImportExportMode manualMode, Item allowed) {
        return conveyorCover(mode, manualMode, allowed).getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, backing);
    }

    public static CoverConveyor conveyorCover(CoverConveyor.ConveyorMode mode,
                                              ManualImportExportMode manualMode, Item allowed) {
        CoverDefinition def = new CoverDefinition(
                new ResourceLocation("gregtech", "test_conveyor"), (d, v, s) -> null, ItemStack.EMPTY);
        CoverConveyor conveyor = new CoverConveyor(
                def, Mockito.mock(CoverableView.class), EnumFacing.NORTH, 1, 64);
        NBTTagCompound tag = new NBTTagCompound();
        conveyor.writeToNBT(tag);
        tag.setInteger("ConveyorMode", mode.ordinal());
        tag.setInteger("ManualImportExportMode", manualMode.ordinal());
        conveyor.readFromNBT(tag);
        if (allowed != null) {
            SimpleItemFilter filter = new SimpleItemFilter(new ItemStack(Items.PAPER));
            filter.getFilterReader().setStackInSlot(0, new ItemStack(allowed));
            conveyor.getItemFilterContainer().setFilter(filter);
        }
        return conveyor;
    }

    public static IItemHandlerModifiable wrapGuardedModifiable(IItemHandlerModifiable delegate, boolean active) {
        return new GuardedModifiableStub(delegate, active);
    }

    private static final class GuardedModifiableStub extends ItemHandlerDelegate
            implements IItemHandlerModifiable, ISlotModifiableHandler {

        private final boolean active;

        GuardedModifiableStub(IItemHandlerModifiable delegate, boolean active) {
            super(delegate);
            this.active = active;
        }

        @Override public void setStackInSlot(int slot, @NotNull ItemStack stack) { ((IItemHandlerModifiable) delegate).setStackInSlot(slot, stack); }
        @Override public boolean isSlotModifiable(int slot) { return active && ItemHandlerList.isSlotModifiable(delegate, slot); }
    }
}
