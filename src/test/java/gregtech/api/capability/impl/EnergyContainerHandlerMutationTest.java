package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.IElectricItem;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.common.ConfigHolder;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.energy.IEnergyStorage;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class EnergyContainerHandlerMutationTest {

    private Capability<IEnergyStorage> prevFeCap;
    private Capability<IEnergyContainer> prevEuCap;
    private Capability<IElectricItem> prevElCap;
    private boolean prevNative;
    private int prevRatio;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        prevFeCap = CapabilityEnergy.ENERGY;
        prevEuCap = GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER;
        prevElCap = GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM;
        prevNative = ConfigHolder.compat.energy.nativeEUToFE;
        prevRatio = ConfigHolder.compat.energy.euToFeRatio;
        CapabilityEnergy.ENERGY = mock(Capability.class, CALLS_REAL_METHODS);
        GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER = mock(Capability.class, CALLS_REAL_METHODS);
        GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = mock(Capability.class, CALLS_REAL_METHODS);
        ConfigHolder.compat.energy.nativeEUToFE = true;
        ConfigHolder.compat.energy.euToFeRatio = 4;
    }

    @AfterEach
    void tearDown() {
        CapabilityEnergy.ENERGY = prevFeCap;
        GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER = prevEuCap;
        GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = prevElCap;
        ConfigHolder.compat.energy.nativeEUToFE = prevNative;
        ConfigHolder.compat.energy.euToFeRatio = prevRatio;
    }

    @Test
    void nbtNameAndListenerRoundTripPreserveGridStateAndFuseBaseline() {
        StubMte mte = new StubMte();
        EnergyContainerHandler handler = EnergyContainerHandler.receiverContainer(mte, 100L, 32L, 2L);
        assertEquals(GregtechDataCodes.ENERGY_CONTAINER_TRAIT, handler.getName());

        NBTTagCompound tag = new NBTTagCompound();
        tag.setLong("EnergyStored", 50L);
        tag.setBoolean("GridDisconnected", true);
        tag.setIntArray("FuseBaseline", new int[] { 1, 2 });
        handler.deserializeNBT(tag);
        assertEquals(1, mte.initChanges);
        assertFalse(handler.inputsEnergy(EnumFacing.NORTH));
        assertEquals(0L, handler.acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 1L));

        NBTTagCompound saved = handler.serializeNBT();
        assertTrue(saved.getBoolean("GridDisconnected"));
        assertArrayEquals(new int[] { 1, 2 }, saved.getIntArray("FuseBaseline"));
        handler.deserializeNBT(new NBTTagCompound());
        assertFalse(handler.serializeNBT().hasKey("FuseBaseline"));
        assertTrue(handler.inputsEnergy(EnumFacing.NORTH));
    }

    @Test
    void setEnergyStoredTracksExactPerSecondDeltasAndMarksDirtyOnServer() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        StubMte mte = new StubMte();
        world.placeMte(new BlockPos(0, 64, 0), mte, true);
        EnergyContainerHandler handler = new EnergyContainerHandler(mte, 500L, 32L, 2L, 32L, 1L);
        handler.setSideOutputCondition(side -> side == EnumFacing.SOUTH);
        handler.setSideInputCondition(side -> side == EnumFacing.NORTH);

        assertTrue(handler.inputsEnergy(EnumFacing.NORTH));
        assertFalse(handler.inputsEnergy(EnumFacing.SOUTH));
        assertFalse(handler.inputsEnergy(EnumFacing.WEST));
        handler.setEnergyStored(100L);
        handler.setEnergyStored(40L);
        assertEquals(2, mte.dirtyCalls);
        assertEquals(2, mte.runtimeChanges);
        mte.timer = 20L;
        handler.update();
        assertEquals(100L, handler.getInputPerSec());
        assertEquals(60L, handler.getOutputPerSec());
    }

    @Test
    void electricAndForgeItemsReturnFalseWhenThresholdMissedOrZeroMoved() {
        StubMte mte = new StubMte();
        EnergyContainerHandler handler = new EnergyContainerHandler(mte, 100L, 32L, 1L, 32L, 1L);
        IElectricItem bat = mock(IElectricItem.class);
        when(bat.canProvideChargeExternally()).thenReturn(true);
        when(bat.getTier()).thenReturn(GTValues.LV);
        when(bat.discharge(67L, GTValues.LV, false, true, false)).thenReturn(0L);
        when(bat.charge(67L, GTValues.LV, false, false)).thenReturn(0L);
        ItemStack batStack = capStack(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, bat);

        handler.setEnergyStored(33L);
        assertFalse(handler.dischargeOrRechargeEnergyContainers(batStack));
        handler.setEnergyStored(50L);
        assertFalse(handler.dischargeOrRechargeEnergyContainers(batStack));
        handler.setEnergyStored(67L);
        assertFalse(handler.dischargeOrRechargeEnergyContainers(batStack));

        EnergyStorage full = new EnergyStorage(100, 100, 0, 100);
        ItemStack feStack = capStack(CapabilityEnergy.ENERGY, full);
        assertFalse(handler.dischargeOrRechargeEnergyContainers(feStack));
        handler.setEnergyStored(66L);
        assertFalse(handler.dischargeOrRechargeEnergyContainers(feStack));
    }

    @Test
    void updateDistributesOutputAcrossTwoNeighborsAndStopsAtAmpCap() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        StubMte mte = new StubMte();
        BlockPos pos = new BlockPos(0, 64, 0);
        world.placeMte(pos, mte, true);
        IEnergyContainer first = mock(IEnergyContainer.class);
        IEnergyContainer second = mock(IEnergyContainer.class);
        when(first.inputsEnergy(EnumFacing.UP)).thenReturn(true);
        when(first.acceptEnergyFromNetwork(EnumFacing.UP, 32L, 2L)).thenReturn(1L);
        when(second.inputsEnergy(EnumFacing.DOWN)).thenReturn(true);
        when(second.acceptEnergyFromNetwork(EnumFacing.DOWN, 32L, 1L)).thenReturn(1L);
        world.putTile(pos.offset(EnumFacing.DOWN),
                new LongDistanceTestWorld.CapTile<>(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, first), true);
        world.putTile(pos.offset(EnumFacing.UP),
                new LongDistanceTestWorld.CapTile<>(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, second), true);

        EnergyContainerHandler emitter = EnergyContainerHandler.emitterContainer(mte, 200L, 32L, 2L);
        emitter.setEnergyStored(100L);
        mte.timer = 1L;
        emitter.update();
        assertEquals(36L, emitter.getEnergyStored());
    }

    private static <T> ItemStack capStack(Capability<T> cap, T val) {
        return new ItemStack(new Item() {
            @Override
            public ICapabilityProvider initCapabilities(ItemStack stack, NBTTagCompound nbt) {
                return new ICapabilityProvider() {
                    @Override public boolean hasCapability(Capability<?> c, EnumFacing f) { return c == cap; }
                    @Override @SuppressWarnings("unchecked")
                    public <U> U getCapability(Capability<U> c, EnumFacing f) { return c == cap ? (U) val : null; }
                };
            }
        });
    }

    private static final class StubMte extends MetaTileEntity implements EnergyContainerHandler.IEnergyChangeListener {
        int dirtyCalls;
        int initChanges;
        int runtimeChanges;
        long timer = 1L;
        StubMte() { super(new ResourceLocation("gregtech", "test_energy_handler_mut_mte")); }
        @Override public long getOffsetTimer() { return timer; }
        @Override public void markDirty() { dirtyCalls++; }
        @Override public void onEnergyChanged(IEnergyContainer c, boolean init) {
            if (init) initChanges++; else runtimeChanges++;
        }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity h) { return this; }
        @Override public Pair<TextureAtlasSprite, Integer> getParticleTexture() { return null; }
        @Override public void renderMetaTileEntity(CCRenderState r, Matrix4 t, IVertexOperation[] p) {}
        @Override protected boolean openGUIOnRightClick() { return false; }
    }
}
