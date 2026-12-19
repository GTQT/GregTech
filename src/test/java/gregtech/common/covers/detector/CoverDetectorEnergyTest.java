package gregtech.common.covers.detector;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.cover.ICustomEnergyCover;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

class CoverDetectorEnergyTest {

    private static final CoverDefinition DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_det_eu"), CoverDetectorEnergy::new, ItemStack.EMPTY);
    private static final CoverDefinition ADV_DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_det_eu_adv"), CoverDetectorEnergyAdvanced::new, ItemStack.EMPTY);
    private static Capability<IEnergyContainer> prevEnergyCap;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void setUpCap() {
        prevEnergyCap = GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER;
        GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER = mock(Capability.class, CALLS_REAL_METHODS);
    }

    @AfterAll
    static void tearDownCap() {
        GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER = prevEnergyCap;
    }

    @Test
    void energyDetectorReadsCapabilityAndAvoidsLongMultiplicationOverflow() {
        CoverableView view = mock(CoverableView.class);
        IEnergyContainer container = mock(IEnergyContainer.class);
        when(view.getOffsetTimer()).thenReturn(20L);
        CoverDetectorEnergy cover = new CoverDetectorEnergy(DEF, view, EnumFacing.NORTH);

        assertFalse(cover.canAttach(view, EnumFacing.NORTH));
        when(view.hasCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, null)).thenReturn(true);
        when(view.getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, null)).thenReturn(container);
        assertTrue(cover.canAttach(view, EnumFacing.NORTH));

        when(container.getEnergyCapacity()).thenReturn(Long.MAX_VALUE);
        when(container.getEnergyStored()).thenReturn(Long.MAX_VALUE / 2L);
        cover.update();
        assertEquals(7, cover.getRedstoneSignalOutput());

        when(container.getEnergyCapacity()).thenReturn(0L);
        cover.update();
        assertEquals(7, cover.getRedstoneSignalOutput());
    }

    @Test
    void energyDetectorSupportsCustomEnergyCoverHost() {
        CoverableView customView = mock(CoverableView.class, withSettings().extraInterfaces(ICustomEnergyCover.class));
        ICustomEnergyCover custom = (ICustomEnergyCover) customView;
        when(customView.getOffsetTimer()).thenReturn(20L);
        when(custom.getCoverCapacity()).thenReturn(1000L);
        when(custom.getCoverStored()).thenReturn(1000L);

        CoverDetectorEnergy cover = new CoverDetectorEnergy(DEF, customView, EnumFacing.UP);
        assertTrue(cover.canAttach(customView, EnumFacing.UP));
        assertEquals(1000L, cover.getCoverHolderCapacity());
        assertEquals(1000L, cover.getCoverHolderStored());
        cover.update();
        assertEquals(15, cover.getRedstoneSignalOutput());
    }

    @Test
    void advancedEnergyDetectorOperatesInEuAndPercentLatchedModes() {
        CoverableView view = mock(CoverableView.class);
        IEnergyContainer container = mock(IEnergyContainer.class);
        when(view.getOffsetTimer()).thenReturn(20L);
        when(view.getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, null)).thenReturn(container);
        when(container.getEnergyCapacity()).thenReturn(10_000_000_000L);
        CoverDetectorEnergyAdvanced cover = new CoverDetectorEnergyAdvanced(ADV_DEF, view, EnumFacing.EAST);

        cover.setMaxValue(8_000_000_000L);
        cover.setMinValue(2_000_000_000L);
        when(container.getEnergyStored()).thenReturn(1_000_000_000L);
        cover.update();
        assertEquals(15, cover.getRedstoneSignalOutput());

        when(container.getEnergyStored()).thenReturn(5_000_000_000L);
        cover.update();
        assertEquals(15, cover.getRedstoneSignalOutput());

        cover.setUsePercent(true);
        assertTrue(cover.isUsePercent());
        assertEquals(20L, cover.getMinValue());
        assertEquals(80L, cover.getMaxValue());
        when(container.getEnergyStored()).thenReturn(9_000_000_000L);
        cover.update();
        assertEquals(0, cover.getRedstoneSignalOutput());
    }

    @Test
    void advancedEnergyDetectorHandlesZeroCapacityPercentAndModeSwitch() {
        CoverableView view = mock(CoverableView.class);
        IEnergyContainer container = mock(IEnergyContainer.class);
        when(view.getOffsetTimer()).thenReturn(20L);
        when(view.getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, null)).thenReturn(container);
        when(container.getEnergyCapacity()).thenReturn(0L);
        CoverDetectorEnergyAdvanced cover = new CoverDetectorEnergyAdvanced(ADV_DEF, view, EnumFacing.SOUTH);

        cover.setUsePercent(true);
        assertEquals(0L, cover.getMinValue());
        assertEquals(100L, cover.getMaxValue());
        cover.update();
        assertEquals(15, cover.getRedstoneSignalOutput());

        cover.setInverted(true);
        cover.update();
        assertEquals(0, cover.getRedstoneSignalOutput());

        cover.setUsePercent(false);
        assertEquals(0L, cover.getMinValue());
        assertEquals(2048L, cover.getMaxValue());
        verify(view, atLeastOnce()).markDirty();
    }

    @Test
    void advancedEnergyDetectorRoundTripsNbtLegacyInvertedAndSyncPacket() {
        CoverableView view = mock(CoverableView.class);
        CoverDetectorEnergyAdvanced src = new CoverDetectorEnergyAdvanced(ADV_DEF, view, EnumFacing.WEST);
        src.setMaxValue(5_000_000_000L);
        src.setMinValue(1_000_000_000L);
        src.setInverted(true);
        NBTTagCompound tag = new NBTTagCompound();
        src.writeToNBT(tag);

        CoverDetectorEnergyAdvanced dst = new CoverDetectorEnergyAdvanced(ADV_DEF, view, EnumFacing.WEST);
        dst.readFromNBT(tag);
        assertEquals(1_000_000_000L, dst.getMinValue());
        assertEquals(5_000_000_000L, dst.getMaxValue());
        assertTrue(dst.isInverted());

        NBTTagCompound legacy = new NBTTagCompound();
        legacy.setBoolean("inverted", true);
        CoverDetectorEnergyAdvanced legacyDst = new CoverDetectorEnergyAdvanced(ADV_DEF, view, EnumFacing.WEST);
        legacyDst.readFromNBT(legacy);
        assertTrue(legacyDst.isInverted());

        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        src.writeInitialSyncData(buf);
        CoverDetectorEnergyAdvanced synced = new CoverDetectorEnergyAdvanced(ADV_DEF, view, EnumFacing.WEST);
        synced.readInitialSyncData(buf);
        assertEquals(5_000_000_000L, synced.getMaxValue());
    }

    @Test
    void energyDetectorsGuardOffIntervalNullContainerAndSameModeToggle() {
        CoverableView view = mock(CoverableView.class);
        when(view.getOffsetTimer()).thenReturn(1L);
        CoverDetectorEnergy normal = new CoverDetectorEnergy(DEF, view, EnumFacing.NORTH);
        assertEquals(0L, normal.getCoverHolderCapacity());
        assertEquals(0L, normal.getCoverHolderStored());
        normal.update();
        assertEquals(0, normal.getRedstoneSignalOutput());

        CoverDetectorEnergyAdvanced adv = new CoverDetectorEnergyAdvanced(ADV_DEF, view, EnumFacing.NORTH);
        adv.setUsePercent(false);
        assertFalse(adv.isUsePercent());
        adv.update();
        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean("isInverted", false);
        tag.setBoolean("inverted", true);
        adv.readFromNBT(tag);
        assertFalse(adv.isInverted());
    }
}
