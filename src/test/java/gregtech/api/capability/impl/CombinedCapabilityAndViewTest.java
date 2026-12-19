package gregtech.api.capability.impl;

import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.INBTSerializable;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CombinedCapabilityAndViewTest {

    private static Fluid water;

    @BeforeAll
    static void init() {
        Bootstrap.register();
        water = RecipeUnitTestFixtures.testFluid("combined_view_water");
    }

    @Test
    @SuppressWarnings("unchecked")
    void combinedProviderSkipsNullEntriesAndRoundTripsSerializableSubTags() {
        Capability<Object> cap = mock(Capability.class);
        Object value = new Object();
        SerializableCap first = new SerializableCap(cap, value, 7);
        SerializableCap second = new SerializableCap(mock(Capability.class), null, 42);
        CombinedCapabilityProvider provider = new CombinedCapabilityProvider(Arrays.asList(null, first, second));

        assertTrue(provider.hasCapability(cap, EnumFacing.NORTH));
        assertFalse(provider.hasCapability(mock(Capability.class), null));
        assertSame(value, provider.getCapability(cap, null));
        assertNull(provider.getCapability(mock(Capability.class), null));

        NBTTagCompound tag = provider.serializeNBT();
        first.state = 0;
        second.state = 0;
        provider.deserializeNBT(null);
        assertEquals(0, first.state);

        tag.removeTag("1");
        provider.deserializeNBT(tag);
        assertEquals(7, first.state);
        assertEquals(0, second.state);
    }

    @Test
    void fluidTankViewHandlesEmptyPropertiesAndBlocksAllMutations() {
        IFluidHandler emptyHandler = mock(IFluidHandler.class);
        when(emptyHandler.getTankProperties()).thenReturn(new IFluidTankProperties[0]);
        FluidTankView emptyView = FluidTankView.of(emptyHandler);
        assertNull(emptyView.getFluid());
        assertEquals(0, emptyView.getCapacity());

        FluidTank backing = new FluidTank(new FluidStack(water, 500), 1000);
        FluidTankView view = FluidTankView.of(backing);
        assertEquals(500, view.getFluidAmount());
        assertEquals(1000, view.getCapacity());
        assertFalse(view.canFill());
        assertNull(view.drain(100, true));
        assertNull(view.drain(new FluidStack(water, 100), true));
        assertEquals(100, view.drain(100, false).amount);
        assertEquals(100, view.drain(new FluidStack(water, 100), false).amount);
        view.setFluid(null);
        view.setCapacity(10);
        view.setTileEntity(null);
        assertSame(view, view.readFromNBT(new NBTTagCompound()));
        assertTrue(view.writeToNBT(new NBTTagCompound()).isEmpty());
        assertEquals(500, view.getFluidAmount());
        assertEquals(1000, view.getCapacity());
    }

    @Test
    void fluidTankViewFullUsesSingleUnitSnapshot() {
        FluidTank backing = new FluidTank(new FluidStack(water, 500), 1000);
        FluidTankView full = FluidTankView.full(backing);

        assertEquals(1, full.getCapacity());
        assertEquals(1, full.getFluidAmount());
        assertEquals(water, full.getFluid().getFluid());
    }

    @Test
    @SuppressWarnings("unchecked")
    void combinedProviderVarargsConstructorDelegatesLookup() {
        Capability<Object> cap = mock(Capability.class);
        Object value = new Object();
        SerializableCap first = new SerializableCap(cap, value, 9);
        CombinedCapabilityProvider provider = new CombinedCapabilityProvider(null, first);

        assertTrue(provider.hasCapability(cap, EnumFacing.UP));
        assertSame(value, provider.getCapability(cap, EnumFacing.UP));
        assertEquals(9, provider.serializeNBT().getInteger("0"));
    }

    private static final class SerializableCap implements ICapabilityProvider, INBTSerializable<NBTBase> {

        private final Capability<Object> cap;
        private final Object value;
        private int state;

        SerializableCap(Capability<Object> cap, Object value, int state) {
            this.cap = cap;
            this.value = value;
            this.state = state;
        }

        @Override
        public boolean hasCapability(@NotNull Capability<?> capability, @Nullable EnumFacing facing) {
            return capability == cap;
        }

        @Nullable
        @Override
        @SuppressWarnings("unchecked")
        public <T> T getCapability(@NotNull Capability<T> capability, @Nullable EnumFacing facing) {
            return capability == cap ? (T) value : null;
        }

        @Override
        public NBTBase serializeNBT() {
            return new NBTTagInt(state);
        }

        @Override
        public void deserializeNBT(NBTBase nbt) {
            this.state = ((NBTTagInt) nbt).getInt();
        }
    }
}
