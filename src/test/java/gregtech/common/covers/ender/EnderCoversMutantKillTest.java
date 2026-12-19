package gregtech.common.covers.ender;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.modules.IModuleManager;
import gregtech.api.util.virtualregistry.EntryTypes;
import gregtech.api.util.virtualregistry.VirtualEnderRegistry;
import gregtech.api.util.virtualregistry.entries.VirtualTank;
import gregtech.common.covers.CoverConveyor;
import gregtech.common.covers.CoverPump;
import gregtech.testutil.ItemHandlerTestSupport;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EnderCoversMutantKillTest {

    private static final EnumFacing SIDE = EnumFacing.NORTH;
    private static final UUID OWNER = new UUID(3L, 30L);
    private static IModuleManager prevModules;
    private static Capability<IFluidHandler> prevFluidCap;
    private static Capability<IItemHandler> prevItemCap;
    private static Fluid water;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        water = RecipeUnitTestFixtures.testFluid("gt_unit_ender_kill_water");
        prevFluidCap = CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY;
        if (CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY == null) {
            CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = mock(Capability.class, CALLS_REAL_METHODS);
        }
        prevItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
    }

    @AfterEach
    void tearDownSession() { VirtualEnderRegistry.endTestSession(); }

    @AfterAll
    static void restore() {
        CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = prevFluidCap;
        ItemHandlerTestSupport.restoreItemHandlerCapability(prevItemCap);
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    private static CoverEnderFluidLink fluidCover(CoverableView host, AtomicInteger nulls) {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_efl_kill"),
                CoverEnderFluidLink::new, ItemStack.EMPTY);
        CoverEnderFluidLink link = new CoverEnderFluidLink(def, host, SIDE) {
            @Override protected boolean isSameTeam(@NotNull UUID owner, @NotNull UUID other) { return false; }
            @Override protected void onActiveEntryChanged(@Nullable VirtualTank entry) {
                super.onActiveEntryChanged(entry);
                if (nulls != null && entry == null) nulls.incrementAndGet();
            }
        };
        when(host.isValid()).thenReturn(true);
        when(host.getCoverAtSide(SIDE)).thenReturn(link);
        return link;
    }

    private static CoverEnderItemLink itemCover(CoverableView host) {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_eil_kill"),
                CoverEnderItemLink::new, ItemStack.EMPTY);
        CoverEnderItemLink link = new CoverEnderItemLink(def, host, SIDE) {
            @Override protected boolean isSameTeam(@NotNull UUID owner, @NotNull UUID other) { return false; }
        };
        when(host.isValid()).thenReturn(true);
        when(host.getCoverAtSide(SIDE)).thenReturn(link);
        return link;
    }

    @Test
    void abstractEnderLinkIsLinkedConfigAndWriteNbtBooleansWork() {
        CoverEnderFluidLink link = fluidCover(mock(CoverableView.class), null);
        assertFalse(link.isLinked());
        NBTTagCompound input = new NBTTagCompound();
        input.setBoolean("IOAllowed", true);
        input.setBoolean("Private", true);
        input.setString("PlacedUUID", OWNER.toString());
        input.setInteger("Frequency", 0x00123456);
        link.readFromNBT(input);
        assertTrue(link.isLinked());
        NBTTagCompound out = new NBTTagCompound();
        link.writeToNBT(out);
        assertTrue(out.getBoolean("IOAllowed"));
        assertTrue(out.getBoolean("Private"));
        assertEquals(0x00123456, out.getInteger("Frequency"));
    }

    @Test
    void resolveServerEntryClearsInvalidConfigSetsCreatedColorAndNotifiesNull() {
        VirtualEnderRegistry.beginTestSession();
        AtomicInteger nulls = new AtomicInteger();
        CoverEnderFluidLink link = fluidCover(mock(CoverableView.class), nulls);
        assertNull(link.resolveServerEntry(false));
        assertEquals(1, nulls.get());
        link.applyServerBindingChange(0x00000042, true, OWNER, true);
        VirtualTank created = VirtualEnderRegistry.getEntry(OWNER, EntryTypes.ENDER_FLUID, "EFLink#00000042");
        assertNotNull(created);
        assertEquals(0x00000042, created.getColor());
        NBTTagCompound invalid = new NBTTagCompound();
        invalid.setBoolean("Private", true);
        invalid.setInteger("Frequency", 0x00000042);
        link.readFromNBT(invalid);
        assertNull(link.resolveServerEntry(false));
        assertTrue(nulls.get() >= 3);
    }

    @Test
    void fluidLinkSetPumpModeMarksDirtyFilterNbtRoundTripsAndOrdinalUpperBound() {
        VirtualEnderRegistry.beginTestSession();
        CoverableView host = mock(CoverableView.class);
        CoverEnderFluidLink src = fluidCover(host, null);
        src.setPumpMode(CoverPump.PumpMode.EXPORT);
        verify(host, atLeastOnce()).markDirty();
        src.getFluidFilterContainer().setMaxTransferSize(16);
        src.getFluidFilterContainer().setTransferSize(9);
        NBTTagCompound tag = new NBTTagCompound();
        src.writeToNBT(tag);
        assertTrue(tag.hasKey("Filter"));
        CoverEnderFluidLink dst = fluidCover(mock(CoverableView.class), null);
        dst.getFluidFilterContainer().setMaxTransferSize(16);
        dst.readFromNBT(tag);
        assertEquals(9, dst.getFluidFilterContainer().getTransferSize());
        tag.setInteger("PumpMode", CoverPump.PumpMode.VALUES.length);
        dst.readFromNBT(tag);
        assertEquals(CoverPump.PumpMode.IMPORT, dst.getPumpMode());
    }

    @Test
    void fluidLinkAccessCheckedTankRejectsWhenUnlinkedEvenWithAccess() {
        VirtualEnderRegistry.beginTestSession();
        CoverEnderFluidLink link = fluidCover(mock(CoverableView.class), null);
        link.applyServerBindingChange(0x00000055, false, null, false);
        IFluidTank tank = link.createAccessCheckedTank(OWNER);
        assertNull(tank.getFluid());
        assertEquals(0, tank.getCapacity());
        assertEquals(0, tank.fill(new FluidStack(water, 500), true));
        assertNull(tank.drain(500, true));
    }

    @Test
    void itemLinkModeDirtyFlagIoFlagFilterNbtAndOrdinalUpperBoundWork() {
        CoverableView host = mock(CoverableView.class);
        CoverEnderItemLink src = itemCover(host);
        src.setConveyorMode(CoverConveyor.ConveyorMode.EXPORT);
        verify(host, atLeastOnce()).markDirty();
        NBTTagCompound io = new NBTTagCompound();
        io.setBoolean("IOAllowed", true);
        io.setInteger("Frequency", 0x00000077);
        src.readFromNBT(io);
        assertTrue(src.isIOEnabled());
        src.getItemFilterContainer().setMaxTransferSize(16);
        src.getItemFilterContainer().setTransferSize(7);
        NBTTagCompound tag = new NBTTagCompound();
        src.writeToNBT(tag);
        assertEquals(0x00000077, tag.getInteger("Frequency"));
        assertTrue(tag.hasKey("Filter"));
        CoverEnderItemLink dst = itemCover(mock(CoverableView.class));
        dst.getItemFilterContainer().setMaxTransferSize(16);
        dst.readFromNBT(tag);
        assertEquals(7, dst.getItemFilterContainer().getTransferSize());
        tag.setInteger("ConveyorMode", CoverConveyor.ConveyorMode.VALUES.length);
        dst.readFromNBT(tag);
        assertEquals(CoverConveyor.ConveyorMode.IMPORT, dst.getConveyorMode());
    }
}
