package gregtech.common.covers.ender;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IControllable;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.modules.IModuleManager;
import gregtech.api.util.virtualregistry.EntryTypes;
import gregtech.api.util.virtualregistry.VirtualEnderRegistry;
import gregtech.common.covers.CoverPump.PumpMode;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CoverEnderFluidLinkTest {

    private static final UUID OWNER = new UUID(1L, 7L);
    private static final UUID OTHER = new UUID(2L, 8L);
    private static IModuleManager prevModuleManager;
    private static Capability<IFluidHandler> prevFluidCap;
    private static Capability<IControllable> prevControlCap;
    private static Fluid water;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void init() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        water = RecipeUnitTestFixtures.testFluid("gt_unit_efl_water");
        prevFluidCap = CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY;
        if (CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY == null) {
            CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = mock(Capability.class, CALLS_REAL_METHODS);
        }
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
        CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = prevFluidCap;
        GregtechTileCapabilities.CAPABILITY_CONTROLLABLE = prevControlCap;
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    private static CoverEnderFluidLink createLink(CoverableView host) {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_efl"),
                CoverEnderFluidLink::new, ItemStack.EMPTY);
        CoverEnderFluidLink link = new CoverEnderFluidLink(def, host, EnumFacing.NORTH) {
            @Override protected boolean isSameTeam(@NotNull UUID owner, @NotNull UUID other) { return false; }
        };
        when(host.isValid()).thenReturn(true);
        when(host.getCoverAtSide(EnumFacing.NORTH)).thenReturn(link);
        return link;
    }

    @Test
    void canAttachNbtOrdinalBoundsAndCapabilitiesWorkCleanly() {
        CoverableView host = mock(CoverableView.class);
        when(host.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, EnumFacing.EAST)).thenReturn(true);
        CoverEnderFluidLink link = createLink(host);

        assertFalse(link.canAttach(host, EnumFacing.NORTH));
        assertTrue(link.canAttach(host, EnumFacing.EAST));
        assertNotNull(link.getFluidFilterContainer());
        assertSame(link, link.getCapability(GregtechTileCapabilities.CAPABILITY_CONTROLLABLE, null));
        assertEquals("fb", link.getCapability(null, "fb"));

        link.setPumpMode(PumpMode.EXPORT);
        NBTTagCompound tag = new NBTTagCompound();
        link.writeToNBT(tag);
        link.readFromNBT(tag);
        assertEquals(PumpMode.EXPORT, link.getPumpMode());
        tag.setInteger("PumpMode", 99);
        link.readFromNBT(tag);
        assertEquals(PumpMode.IMPORT, link.getPumpMode());
        tag.setInteger("PumpMode", -1);
        link.readFromNBT(tag);
        assertEquals(PumpMode.IMPORT, link.getPumpMode());
    }

    @Test
    void updateImportsAndExportsFluidsAgainstLinkedVirtualTank() {
        VirtualEnderRegistry.beginTestSession();
        FluidTank hostTank = new FluidTank(new FluidStack(water, 1000), 4000);
        CoverableView host = mock(CoverableView.class);
        when(host.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, EnumFacing.NORTH))
                .thenReturn(hostTank);
        CoverEnderFluidLink link = createLink(host);
        link.applyServerBindingChange(0x00000099, false, OWNER, true);
        link.setIoEnabled(true);

        link.update();
        assertEquals(0, hostTank.getFluidAmount());
        assertEquals(1000, VirtualEnderRegistry.getEntry(null, EntryTypes.ENDER_FLUID, "EFLink#00000099")
                .getFluidAmount());

        link.setPumpMode(PumpMode.EXPORT);
        link.update();
        assertEquals(1000, hostTank.getFluidAmount());
    }

    @Test
    void accessCheckedTankEnforcesOwnershipAndAttachmentOnAllMethods() {
        VirtualEnderRegistry.beginTestSession();
        CoverableView host = mock(CoverableView.class);
        CoverEnderFluidLink link = createLink(host);
        link.applyServerBindingChange(0x000000AA, true, OWNER, true);

        IFluidTank ownerTank = link.createAccessCheckedTank(OWNER);
        IFluidTank otherTank = link.createAccessCheckedTank(OTHER);

        assertEquals(500, ownerTank.fill(new FluidStack(water, 500), true));
        assertEquals(500, ownerTank.getFluidAmount());
        assertEquals(500, ownerTank.getFluid().amount);
        assertTrue(ownerTank.getCapacity() > 0);
        assertEquals(500, ownerTank.getInfo().fluid.amount);
        assertEquals(200, ownerTank.drain(200, true).amount);

        assertEquals(0, otherTank.fill(new FluidStack(water, 500), true));
        assertEquals(0, otherTank.getFluidAmount());
        assertEquals(0, otherTank.getCapacity());
        assertNull(otherTank.getFluid());
        assertNull(otherTank.getInfo().fluid);
        assertNull(otherTank.drain(100, true));
    }
}
