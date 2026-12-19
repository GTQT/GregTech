package gregtech.api.capability;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.IFluidTank;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class CapabilityInterfaceDefaultsTest {

    @Test
    void electricItemCanUseChecksExactSimulatedDischarge() {
        IElectricItem item = mock(IElectricItem.class, CALLS_REAL_METHODS);
        when(item.discharge(0L, Integer.MAX_VALUE, true, false, true)).thenReturn(0L);
        when(item.discharge(50L, Integer.MAX_VALUE, true, false, true)).thenReturn(50L);
        when(item.discharge(51L, Integer.MAX_VALUE, true, false, true)).thenReturn(50L);

        assertTrue(item.canUse(0L));
        assertTrue(item.canUse(50L));
        assertFalse(item.canUse(51L));
    }

    @Test
    void energyContainerDefaultMethodsAndDefaultInstanceBehaveSafely() {
        IEnergyContainer custom = mock(IEnergyContainer.class, CALLS_REAL_METHODS);
        when(custom.getEnergyCapacity()).thenReturn(100L);
        when(custom.getEnergyStored()).thenReturn(40L);
        doReturn(20L).when(custom).changeEnergy(20L);
        doReturn(-15L).when(custom).changeEnergy(-15L);

        assertEquals(60L, custom.getEnergyCanBeInserted());
        assertEquals(20L, custom.addEnergy(20L));
        assertEquals(-15L, custom.removeEnergy(15L));
        assertEquals(0L, custom.insertEnergy(0L));
        assertEquals(0L, custom.extractEnergy(-5L));
        assertFalse(custom.outputsEnergy(EnumFacing.NORTH));
        assertEquals(0L, IEnergyContainer.DEFAULT.acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 1L));
        assertFalse(IEnergyContainer.DEFAULT.inputsEnergy(EnumFacing.NORTH));
        assertEquals(0L, IEnergyContainer.DEFAULT.getEnergyCapacity());
        assertEquals(0L, IEnergyContainer.DEFAULT.getEnergyStored());
        assertEquals(0L, IEnergyContainer.DEFAULT.getInputAmperage());
        assertEquals(0L, IEnergyContainer.DEFAULT.getInputVoltage());
    }

    @Test
    void rotorHolderDefaultsClampOverflowAndRespectMissingRotor() {
        IRotorHolder holder = mock(IRotorHolder.class, CALLS_REAL_METHODS);
        when(holder.getRotorEfficiency()).thenReturn(-1, 120, Integer.MAX_VALUE);
        when(holder.getHolderEfficiency()).thenReturn(-1, 100);
        when(holder.getHolderPowerMultiplier()).thenReturn(Integer.MAX_VALUE);
        when(holder.getRotorPower()).thenReturn(2);

        assertEquals(100, IRotorHolder.getBaseEfficiency());
        assertEquals(-1, holder.getTotalEfficiency());
        assertEquals(-1, holder.getTotalEfficiency());
        assertEquals(Integer.MAX_VALUE, holder.getTotalEfficiency());
        assertEquals(Integer.MAX_VALUE, holder.getTotalPower());

        when(holder.getHolderPowerMultiplier()).thenReturn(Integer.MIN_VALUE);
        assertEquals(Integer.MIN_VALUE, holder.getTotalPower());
    }

    @Test
    void notifiableHandlerRoutesToInputOrOutputAndComputesSize() {
        StubMte mte = new StubMte();
        INotifiableHandler handler = mock(INotifiableHandler.class, CALLS_REAL_METHODS);
        handler.addToNotifiedList(null, handler, false);
        handler.addToNotifiedList(mte, handler, false);
        handler.addToNotifiedList(mte, handler, true);

        assertEquals(1, mte.inputs.size());
        assertEquals(1, mte.outputs.size());
        assertEquals(1, handler.size());

        mte.invalid = true;
        handler.addToNotifiedList(mte, handler, false);
        assertEquals(1, mte.inputs.size());
    }

    @Test
    void multipleTankHandlerEntryDefaultsDelegateAndSerializeNbt() {
        FluidTank backing = new FluidTank(1000);
        IMultipleTankHandler parent = mock(IMultipleTankHandler.class, CALLS_REAL_METHODS);
        when(parent.allowSameFluidFill()).thenReturn(true);
        IMultipleTankHandler.ITankEntry entry = mock(IMultipleTankHandler.ITankEntry.class, CALLS_REAL_METHODS);
        when(entry.getParent()).thenReturn(parent);
        when(entry.getDelegate()).thenReturn(backing);
        when(parent.getFluidTanks()).thenReturn(Collections.singletonList(entry));

        assertTrue(entry.allowSameFluidFill());
        assertEquals(1000, entry.getCapacity());
        assertEquals(0, entry.getFluidAmount());
        assertEquals(0, parent.getIndexOfFluid((FluidStack) null));
        entry.deserializeNBT(entry.serializeNBT());
        IFluidTank delegate = entry.getDelegate();
        assertEquals(1000, delegate.getInfo().capacity);
    }

    private static final class StubMte extends MetaTileEntity {

        boolean invalid;
        final List<Object> inputs = new ArrayList<>();
        final List<Object> outputs = new ArrayList<>();

        StubMte() {
            super(new ResourceLocation("gregtech", "test_cap_defaults_mte"));
        }

        @Override
        public boolean isValid() {
            return !invalid;
        }

        @Override
        public MetaTileEntity createMetaTileEntity(gregtech.api.metatileentity.interfaces.IGregTechTileEntity holder) {
            return this;
        }

        @Override
        public Pair<TextureAtlasSprite, Integer> getParticleTexture() {
            return null;
        }

        @Override
        public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {}

        @Override
        protected boolean openGUIOnRightClick() {
            return false;
        }

        @Override
        public void addNotifiedInput(Object input) {
            inputs.add(input);
        }

        @Override
        public void addNotifiedOutput(Object output) {
            outputs.add(output);
        }
    }
}
