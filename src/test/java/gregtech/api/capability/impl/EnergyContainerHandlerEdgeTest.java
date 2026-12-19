package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class EnergyContainerHandlerEdgeTest {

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
    void forgeEnergyChargingCapsByStoredEnergyAndIgnoresZeroCapacity() {
        StubMte mte = new StubMte();
        EnergyContainerHandler small = EnergyContainerHandler.receiverContainer(mte, 30L, GTValues.V[GTValues.LV], 1L);
        small.setEnergyStored(25L);
        EnergyStorage target = new EnergyStorage(1000, 1000, 0);
        assertTrue(small.dischargeOrRechargeEnergyContainers(feStack(target)));
        assertEquals(100, target.getEnergyStored());
        assertEquals(0L, small.getEnergyStored());

        EnergyContainerHandler zeroCap = EnergyContainerHandler.receiverContainer(mte, 0L, GTValues.V[GTValues.LV], 1L);
        assertFalse(zeroCap.dischargeOrRechargeEnergyContainers(feStack(new EnergyStorage(1000, 1000, 0))));
    }

    @Test
    void overVoltageIgnoredWhenAmperageNonPositiveAndDeserializeClamps() {
        StubMte mte = new StubMte();
        EnergyContainerHandler handler = EnergyContainerHandler.receiverContainer(mte, 100L, 32L, 2L);
        assertEquals(0L, handler.acceptEnergyFromNetwork(EnumFacing.NORTH, 128L, 0L));
        assertEquals(0L, handler.acceptEnergyFromNetwork(EnumFacing.NORTH, 128L, -3L));
        assertEquals(0, mte.explosions);

        NBTTagCompound tag = new NBTTagCompound();
        tag.setLong("EnergyStored", -50L);
        handler.deserializeNBT(tag);
        assertEquals(0L, handler.getEnergyStored());
        tag.setLong("EnergyStored", 999L);
        handler.deserializeNBT(tag);
        assertEquals(100L, handler.getEnergyStored());
    }

    @Test
    void changeEnergyClampsSignedOverflowWithoutWrapping() {
        StubMte mte = new StubMte();
        EnergyContainerHandler handler = EnergyContainerHandler.receiverContainer(mte, 100L, 32L, 2L);
        handler.setEnergyStored(80L);
        assertEquals(20L, handler.changeEnergy(Long.MAX_VALUE));
        assertEquals(100L, handler.getEnergyStored());
        assertEquals(-100L, handler.changeEnergy(Long.MIN_VALUE));
        assertEquals(0L, handler.getEnergyStored());
        assertEquals(0L, handler.changeEnergy(-10L));
    }

    @Test
    void updateClampsOverReturningNeighborAndLeavesNonNegativeStored() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        StubMte mte = new StubMte();
        BlockPos pos = new BlockPos(0, 64, 0);
        world.placeMte(pos, mte, true);
        IEnergyContainer greedy = mock(IEnergyContainer.class);
        when(greedy.inputsEnergy(EnumFacing.SOUTH)).thenReturn(true);
        when(greedy.acceptEnergyFromNetwork(EnumFacing.SOUTH, 32L, 2L)).thenReturn(5L);
        world.putTile(pos.offset(EnumFacing.NORTH),
                new LongDistanceTestWorld.CapTile<>(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, greedy), true);

        EnergyContainerHandler emitter = EnergyContainerHandler.emitterContainer(mte, 100L, 32L, 2L);
        emitter.setEnergyStored(64L);
        emitter.update();
        assertEquals(0L, emitter.getEnergyStored());
        assertTrue(emitter.toString().contains("EnergyContainerHandler"));
    }

    @Test
    void handleElectricItemDischargesLowAndChargesHigh() {
        StubMte mte = new StubMte();
        EnergyContainerHandler handler = new EnergyContainerHandler(mte, 100L, 32L, 1L, 32L, 1L);
        IElectricItem battery = mock(IElectricItem.class);
        when(battery.canProvideChargeExternally()).thenReturn(true);
        when(battery.getTier()).thenReturn(GTValues.LV);
        when(battery.discharge(100L, GTValues.LV, false, true, false)).thenReturn(32L);
        when(battery.charge(80L, GTValues.LV, false, false)).thenReturn(20L);
        ItemStack stack = capStack(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, battery);

        assertTrue(handler.dischargeOrRechargeEnergyContainers(stack));
        assertEquals(32L, handler.getEnergyStored());
        handler.setEnergyStored(80L);
        assertTrue(handler.dischargeOrRechargeEnergyContainers(stack));
        assertEquals(60L, handler.getEnergyStored());
    }

    private static ItemStack feStack(IEnergyStorage storage) {
        return capStack(CapabilityEnergy.ENERGY, storage);
    }

    private static <T> ItemStack capStack(Capability<T> cap, T val) {
        return new ItemStack(new Item() {
            @Override
            public ICapabilityProvider initCapabilities(ItemStack stack, NBTTagCompound nbt) {
                return new ICapabilityProvider() {
                    @Override
                    public boolean hasCapability(Capability<?> c, EnumFacing f) { return c == cap; }
                    @Override
                    @SuppressWarnings("unchecked")
                    public <U> U getCapability(Capability<U> c, EnumFacing f) { return c == cap ? (U) val : null; }
                };
            }
        });
    }

    private static final class StubMte extends MetaTileEntity {

        int explosions;

        StubMte() { super(new ResourceLocation("gregtech", "test_energy_handler_mte")); }
        @Override public void doExplosion(float power) { explosions++; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity h) { return this; }
        @Override public Pair<TextureAtlasSprite, Integer> getParticleTexture() { return null; }
        @Override public void renderMetaTileEntity(CCRenderState r, Matrix4 t, IVertexOperation[] p) {}
        @Override protected boolean openGUIOnRightClick() { return false; }
    }
}
