package gregtech.api.capability.impl;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IEnergyContainer;
import gregtech.common.ConfigHolder;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeadlessServerWorld;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityDispatcher;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.event.AttachCapabilitiesEvent;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;

class EUToFEProviderPersistenceTest {

    @RegisterExtension
    static final HeadlessMteTestExtension HEADLESS = new HeadlessMteTestExtension();

    private boolean previousNativeEuToFe;
    private int previousEuToFeRatio;
    private Capability<IEnergyStorage> previousEnergyCap;
    private Capability<IEnergyContainer> previousEuCap;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUpCapabilities() {
        previousNativeEuToFe = ConfigHolder.compat.energy.nativeEUToFE;
        previousEuToFeRatio = ConfigHolder.compat.energy.euToFeRatio;
        previousEnergyCap = CapabilityEnergy.ENERGY;
        previousEuCap = GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER;

        ConfigHolder.compat.energy.nativeEUToFE = true;
        ConfigHolder.compat.energy.euToFeRatio = 4;
        CapabilityEnergy.ENERGY = mock(Capability.class, CALLS_REAL_METHODS);
        GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER = mock(Capability.class, CALLS_REAL_METHODS);
        if (TileEntity.getKey(TrackingFeTileEntity.class) == null) {
            TileEntity.register("gregtech:test_tracking_fe", TrackingFeTileEntity.class);
        }
    }

    @AfterEach
    void restoreCapabilities() {
        ConfigHolder.compat.energy.nativeEUToFE = previousNativeEuToFe;
        ConfigHolder.compat.energy.euToFeRatio = previousEuToFeRatio;
        CapabilityEnergy.ENERGY = previousEnergyCap;
        GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER = previousEuCap;
    }

    @Test
    void tileDataRoundTripPreservesBufferAcrossReloadAndMarksDirty() {
        TrackingFeTileEntity te = new TrackingFeTileEntity(new EnergyStorage(10_000, 100, 0), true);
        CapabilityDispatcher dispatcher = attachDispatcher(te);
        IEnergyContainer wrapper = dispatcher.getCapability(
                GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, EnumFacing.NORTH);

        assertEquals(1L, wrapper.acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 1L));
        assertEquals(100, te.storage.getEnergyStored());
        assertEquals(1, te.dirtyCalls);

        NBTTagCompound savedCaps = dispatcher.serializeNBT();
        assertFalse(savedCaps.hasKey("gregtech:fe_capability"));
        NBTTagCompound savedTile = te.writeToNBT(new NBTTagCompound());
        assertEquals(28L, savedTile.getCompoundTag("ForgeData").getLong("gregtech:feBuffer"));

        TrackingFeTileEntity reloadedTe = new TrackingFeTileEntity(new EnergyStorage(10_000, 100, 0, 100), true);
        reloadedTe.readFromNBT(savedTile);
        IEnergyContainer reloadedWrapper = attachWrapper(reloadedTe);
        assertEquals(0, reloadedTe.dirtyCalls);

        assertEquals(1L, reloadedWrapper.acceptEnergyFromNetwork(EnumFacing.NORTH, 8L, 1L));
        assertEquals(160, reloadedTe.storage.getEnergyStored());
        assertEquals(1, reloadedTe.dirtyCalls);
        assertNoForgeData(reloadedTe);
    }

    @Test
    void drainingBufferPreservesUnrelatedForgeDataKeys() {
        TrackingFeTileEntity te = new TrackingFeTileEntity(new EnergyStorage(10_000, 100, 0), true);
        te.getTileData().setString("otherMod:tag", "keep");
        IEnergyContainer wrapper = attachWrapper(te);

        assertEquals(1L, wrapper.acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 1L));
        assertEquals(28L, te.writeToNBT(new NBTTagCompound()).getCompoundTag("ForgeData").getLong("gregtech:feBuffer"));

        assertEquals(1L, wrapper.acceptEnergyFromNetwork(EnumFacing.NORTH, 8L, 1L));
        NBTTagCompound savedTile = te.writeToNBT(new NBTTagCompound());
        assertTrue(savedTile.hasKey("ForgeData"));
        assertFalse(savedTile.getCompoundTag("ForgeData").hasKey("gregtech:feBuffer"));
        assertEquals("keep", savedTile.getCompoundTag("ForgeData").getString("otherMod:tag"));
        NBTTagCompound updateTag = te.getUpdateTag();
        assertFalse(updateTag.getCompoundTag("ForgeData").hasKey("gregtech:feBuffer"));
        assertEquals("keep", updateTag.getCompoundTag("ForgeData").getString("otherMod:tag"));
    }

    @Test
    void fullAndExactRatioTransfersWriteNoForgeData() {
        TrackingFeTileEntity fullTe = new TrackingFeTileEntity(new EnergyStorage(100, 100, 0, 100), true);
        assertEquals(0L, attachWrapper(fullTe).acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 1L));
        assertEquals(0, fullTe.dirtyCalls);
        assertNoForgeData(fullTe);

        TrackingFeTileEntity exactTe = new TrackingFeTileEntity(new EnergyStorage(10_000, 100, 0), true);
        assertEquals(1L, attachWrapper(exactTe).acceptEnergyFromNetwork(EnumFacing.NORTH, 8L, 1L));
        assertEquals(32, exactTe.storage.getEnergyStored());
        assertEquals(0, exactTe.dirtyCalls);
        assertNoForgeData(exactTe);
    }

    @Test
    void untouchedTileEntitiesWriteNeitherForgeCapsNorForgeData() {
        TileEntity plainTe = new TileEntityChest();
        CapabilityDispatcher dispatcher = attachDispatcher(plainTe);
        NBTTagCompound tileNbt = plainTe.writeToNBT(new NBTTagCompound());
        assertFalse(dispatcher.serializeNBT().hasKey("gregtech:fe_capability"));
        assertFalse(tileNbt.hasKey("ForgeData"));
        assertFalse(tileNbt.hasKey("ForgeCaps"));
        assertFalse(plainTe.getUpdateTag().hasKey("ForgeData"));
    }

    @Test
    void legacySaveWithoutBufferLoadsZeroAndClampsNegativeTileData() {
        TrackingFeTileEntity te = new TrackingFeTileEntity(new EnergyStorage(10_000, 100, 0), true);
        te.getTileData().setLong("gregtech:feBuffer", -50L);
        assertEquals(1L, attachWrapper(te).acceptEnergyFromNetwork(EnumFacing.NORTH, 8L, 1L));
        assertEquals(32, te.storage.getEnergyStored());
        assertEquals(0, te.dirtyCalls);
    }

    @Test
    void missingWorldDoesNotTriggerMarkDirty() {
        TrackingFeTileEntity worldlessTe = new TrackingFeTileEntity(new EnergyStorage(10_000, 100, 0), false);
        assertEquals(1L, attachWrapper(worldlessTe).acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 1L));
        assertEquals(0, worldlessTe.dirtyCalls);
    }

    private static CapabilityDispatcher attachDispatcher(TileEntity te) {
        AttachCapabilitiesEvent<TileEntity> event = new AttachCapabilitiesEvent<>(TileEntity.class, te);
        GregtechCapabilities.attachTileCapability(event);
        return new CapabilityDispatcher(event.getCapabilities());
    }

    private static IEnergyContainer attachWrapper(TileEntity te) {
        return attachDispatcher(te).getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, EnumFacing.NORTH);
    }

    private static void assertNoForgeData(TileEntity te) {
        assertFalse(te.writeToNBT(new NBTTagCompound()).hasKey("ForgeData"));
        assertFalse(te.getUpdateTag().hasKey("ForgeData"));
    }

    private static final class TrackingFeTileEntity extends TileEntity {

        private final EnergyStorage storage;
        private int dirtyCalls;

        private TrackingFeTileEntity(EnergyStorage storage, boolean attachWorld) {
            if (attachWorld) {
                setWorld(new HeadlessServerWorld());
            }
            this.storage = storage;
        }

        @Override
        public void markDirty() {
            dirtyCalls++;
        }

        @Override
        public boolean hasCapability(@NotNull Capability<?> capability, @Nullable EnumFacing facing) {
            return capability == CapabilityEnergy.ENERGY || super.hasCapability(capability, facing);
        }

        @Nullable
        @Override
        @SuppressWarnings("unchecked")
        public <T> T getCapability(@NotNull Capability<T> capability, @Nullable EnumFacing facing) {
            return capability == CapabilityEnergy.ENERGY ? (T) storage : super.getCapability(capability, facing);
        }
    }
}
