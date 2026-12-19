package gregtech.api.capability;

import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagInt;
import net.minecraftforge.common.util.INBTSerializable;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.items.IItemHandler;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

class CapabilityInterfaceEdgeTest {

    private static Fluid water;
    private static Fluid oil;

    @BeforeAll
    static void initFluids() {
        Bootstrap.register();
        water = RecipeUnitTestFixtures.testFluid("cap_iface_edge_water");
        oil = RecipeUnitTestFixtures.testFluid("cap_iface_edge_oil");
    }

    @Test
    void energyContainerOptionalDefaultsAndDefaultSingletonReturnZeroAndFalse() {
        IEnergyContainer custom = mock(IEnergyContainer.class, CALLS_REAL_METHODS);

        assertEquals(0L, custom.getOutputAmperage());
        assertEquals(0L, custom.getOutputVoltage());
        assertEquals(0L, custom.getInputPerSec());
        assertEquals(0L, custom.getOutputPerSec());
        assertFalse(custom.isOneProbeHidden());
        assertEquals(0L, IEnergyContainer.DEFAULT.changeEnergy(25L));
        assertEquals(0L, IEnergyContainer.DEFAULT.getOutputVoltage());
        assertEquals(0L, IEnergyContainer.DEFAULT.getOutputAmperage());
        assertEquals(0L, IEnergyContainer.DEFAULT.getInputPerSec());
        assertEquals(0L, IEnergyContainer.DEFAULT.getOutputPerSec());
        assertFalse(IEnergyContainer.DEFAULT.isOneProbeHidden());
    }

    @Test
    void rotorHolderPowerAndNotifiableSizeCoverNonOverflowAndContainerTypes() {
        IRotorHolder holder = mock(IRotorHolder.class, CALLS_REAL_METHODS);
        when(holder.getHolderPowerMultiplier()).thenReturn(15);
        when(holder.getRotorPower()).thenReturn(120);
        assertEquals(1800, holder.getTotalPower());

        INotifiableHandler tankNotif = mock(INotifiableHandler.class,
                withSettings().extraInterfaces(IMultipleTankHandler.class).defaultAnswer(CALLS_REAL_METHODS));
        when(((IMultipleTankHandler) tankNotif).getTanks()).thenReturn(3);
        assertEquals(3, tankNotif.size());

        INotifiableHandler itemNotif = mock(INotifiableHandler.class,
                withSettings().extraInterfaces(IItemHandler.class).defaultAnswer(CALLS_REAL_METHODS));
        when(((IItemHandler) itemNotif).getSlots()).thenReturn(4);
        assertEquals(4, itemNotif.size());
    }

    @Test
    void multipleTankHandlerIndexLookupAndComparatorOrderEntries() {
        IMultipleTankHandler.ITankEntry emptyA = entryWith(null, null);
        IMultipleTankHandler.ITankEntry emptyB = entryWith(null, null);
        IMultipleTankHandler.ITankEntry waterNoFilter = entryWith(new FluidStack(water, 10), null);
        IMultipleTankHandler.ITankEntry oilFiltered = entryWith(new FluidStack(oil, 5), stack -> true);
        IMultipleTankHandler list = mock(IMultipleTankHandler.class, CALLS_REAL_METHODS);
        when(list.getFluidTanks()).thenReturn(Arrays.asList(emptyA, waterNoFilter, oilFiltered));

        assertEquals(1, list.getIndexOfFluid(new FluidStack(water, 50)));
        assertEquals(2, list.getIndexOfFluid(new FluidStack(oil, 1)));
        assertEquals(-1, list.getIndexOfFluid(new FluidStack(oil, 1, new NBTTagCompound())));
        assertEquals(0, IMultipleTankHandler.ENTRY_COMPARATOR.compare(emptyA, emptyB));
        assertTrue(IMultipleTankHandler.ENTRY_COMPARATOR.compare(waterNoFilter, oilFiltered) > 0);
        assertTrue(IMultipleTankHandler.ENTRY_COMPARATOR.compare(oilFiltered, waterNoFilter) < 0);
    }

    @Test
    @SuppressWarnings("unchecked")
    void tankEntrySerializeDeserializeAndGetInfoHandleSerializableAndPlainDelegates() {
        NBTTagCompound payload = new NBTTagCompound();
        payload.setInteger("lvl", 7);
        IFluidTank compoundTank = mock(IFluidTank.class, withSettings().extraInterfaces(INBTSerializable.class));
        when(((INBTSerializable<NBTBase>) compoundTank).serializeNBT()).thenReturn(payload);
        IMultipleTankHandler.ITankEntry compoundEntry = mock(IMultipleTankHandler.ITankEntry.class, CALLS_REAL_METHODS);
        when(compoundEntry.getDelegate()).thenReturn(compoundTank);
        assertSame(payload, compoundEntry.serializeNBT());
        compoundEntry.deserializeNBT(payload);

        IFluidTank nonCompoundTank = mock(IFluidTank.class, withSettings().extraInterfaces(INBTSerializable.class));
        when(((INBTSerializable<NBTBase>) nonCompoundTank).serializeNBT()).thenReturn(new NBTTagInt(3));
        IMultipleTankHandler.ITankEntry intEntry = mock(IMultipleTankHandler.ITankEntry.class, CALLS_REAL_METHODS);
        when(intEntry.getDelegate()).thenReturn(nonCompoundTank);
        assertTrue(intEntry.serializeNBT().isEmpty());
        intEntry.deserializeNBT(payload);

        FluidTankInfo info = new FluidTankInfo(new FluidStack(water, 20), 100);
        IFluidTank plainTank = mock(IFluidTank.class);
        when(plainTank.getInfo()).thenReturn(info);
        IMultipleTankHandler.ITankEntry plainEntry = mock(IMultipleTankHandler.ITankEntry.class, CALLS_REAL_METHODS);
        when(plainEntry.getDelegate()).thenReturn(plainTank);
        assertTrue(plainEntry.serializeNBT().isEmpty());
        plainEntry.deserializeNBT(payload);
        assertSame(info, plainEntry.getInfo());
    }

    private static IMultipleTankHandler.ITankEntry entryWith(FluidStack contents, IFilter<FluidStack> filter) {
        IMultipleTankHandler.ITankEntry entry = mock(IMultipleTankHandler.ITankEntry.class);
        when(entry.getFluid()).thenReturn(contents);
        when(entry.getFluidAmount()).thenReturn(contents == null ? 0 : contents.amount);
        when(entry.getFilter()).thenReturn(filter);
        return entry;
    }
}
