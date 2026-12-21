package gregtech.common.metatileentities.electric;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IControllable;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.impl.HeatContainerHandler;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeadlessServerWorld;
import gregtech.testutil.HeatConductorTestSupport;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static gregtech.api.capability.GregtechCapabilities.CAPABILITY_HEAT_CONTAINER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;

@ExtendWith({ HeadlessMteTestExtension.class, HeatConductorTestSupport.class })
class ElectricHeaterWarmupTest {

    @Test
    void ulvWarmupWaitsForAFullEightEuPayment() {
        TestHeater heater = new TestHeater(GTValues.ULV);
        heater.energy().addEnergy(7);
        heater.tick(1);
        assertEquals(7, heater.energy().getEnergyStored());
        assertEquals(0, heater.writeToNBT(new NBTTagCompound()).getLong("WarmupHu"));
        assertFalse(heater.isActive());

        heater.energy().addEnergy(1);
        heater.tick(1);
        assertEquals(0, heater.energy().getEnergyStored());
        assertEquals(8, heater.writeToNBT(new NBTTagCompound()).getLong("WarmupHu"));
        assertEquals(8, heater.heatable.getHeatStored());
        assertTrue(heater.isActive());
    }

    @Test
    void ulvReachesItsPlateauAfterFortyEightPaymentsAndChargesTheEntireReserve() {
        TestHeater heater = new TestHeater(GTValues.ULV);
        HeatContainerHandler emitter = (HeatContainerHandler) heater.heatable;
        assertTrue(heater.isWorkingEnabled());
        assertEquals(512, heater.energy().addEnergy(512));
        heater.tick(47);
        assertEquals(376, emitter.getHeatStored());
        assertTrue(heater.heatable.getTemperature() < 473);
        heater.tick(1);
        assertEquals(473, emitter.getTemperature());
        assertEquals(0, emitter.getUsableHeat(473));
        heater.tick(16);
        assertEquals(0, heater.energy().getEnergyStored());
        assertEquals(512, emitter.getHeatStored());
        assertEquals(473, emitter.getTemperature());
        assertEquals(128, emitter.getUsableHeat(473));
    }

    @Test
    void lvResumesPaidWarmupAfterReloadAndChargesOnlyForAvailableSpace() {
        TestHeater before = new TestHeater(GTValues.LV);
        before.energy().addEnergy(1024);
        before.tick(16);
        assertEquals(512, before.heatable.getHeatStored());
        NBTTagCompound saved = before.writeToNBT(new NBTTagCompound());
        assertEquals(512, saved.getLong("WarmupHu"));
        TestHeater heater = new TestHeater(GTValues.LV);
        heater.readFromNBT(saved);
        assertEquals(before.heatable.getTemperature(), heater.heatable.getTemperature());
        heater.tick(16);
        assertEquals(1024, heater.heatable.getHeatStored());
        assertTrue(heater.heatable.getTemperature() < 673);
        assertEquals(0, heater.energy().getEnergyStored());

        HeatContainerHandler emitter = (HeatContainerHandler) heater.heatable;
        emitter.changeHeatExact(1020.5);
        heater.energy().addEnergy(64);
        heater.tick(2);
        assertEquals(61, heater.energy().getEnergyStored());
        assertEquals(2047.5, emitter.getSensibleHeatLedger().storedHu());
        assertEquals(673, emitter.getTemperature());
    }

    @Test
    void preWarmupSaveKeepsLegacyEnablementWithoutConvertingTemperatureIntoCredit() {
        TestHeater legacy = new TestHeater(GTValues.ULV);
        legacy.setWorkingEnabled(false);
        NBTTagCompound saved = legacy.writeToNBT(new NBTTagCompound());
        NBTTagCompound trait = saved.getCompoundTag("HeatContainerHandler");
        trait.removeTag("ThermalModelVersion");
        trait.setInteger("Temperature", 471);
        saved.removeTag("WarmupHu");
        assertFalse(saved.getBoolean("isWorkingEnabled"));
        TestHeater heater = new TestHeater(GTValues.ULV);
        heater.readFromNBT(saved);
        assertTrue(heater.isWorkingEnabled());
        assertEquals(293, heater.heatable.getTemperature());
        assertEquals(0, heater.heatable.getHeatStored());
        heater.energy().addEnergy(8);
        heater.tick(1);
        assertEquals(0, heater.energy().getEnergyStored());
        assertEquals(8, heater.heatable.getHeatStored());
    }

    @Test
    @SuppressWarnings("unchecked")
    void playerDisableSurvivesPowerAndReloadUntilExplicitlyEnabled() {
        Capability<IControllable> previous = GregtechTileCapabilities.CAPABILITY_CONTROLLABLE;
        try {
            Capability<IControllable> control = mock(Capability.class, CALLS_REAL_METHODS);
            GregtechTileCapabilities.CAPABILITY_CONTROLLABLE = control;
            TestHeater heater = new TestHeater(GTValues.ULV);
            assertSame(heater, heater.getCapability(control, null));
            heater.getCapability(control, null).setWorkingEnabled(false);
            heater.energy().addEnergy(8);
            heater.tick(2);
            assertFalse(heater.isWorkingEnabled());
            assertFalse(heater.isActive());
            assertEquals(8, heater.energy().getEnergyStored());
            assertEquals(293, heater.heatable.getTemperature());

            TestHeater restored = new TestHeater(GTValues.ULV);
            restored.readFromNBT(heater.writeToNBT(new NBTTagCompound()));
            assertFalse(restored.isWorkingEnabled());
            restored.setWorkingEnabled(true);
            restored.tick(1);
            assertEquals(0, restored.energy().getEnergyStored());
            assertTrue(restored.heatable.getTemperature() > 293);
        } finally {
            GregtechTileCapabilities.CAPABILITY_CONTROLLABLE = previous;
        }
    }

    @Test
    void rotatedHeatCapabilityRemainsExclusiveToTheFront() {
        TestHeater heater = new TestHeater(GTValues.ULV);
        assertSame(heater.heatable, heater.getCapability(CAPABILITY_HEAT_CONTAINER, null));
        for (EnumFacing front : new EnumFacing[] { EnumFacing.NORTH, EnumFacing.EAST }) {
            heater.setFrontFacing(front);
            assertSame(heater.heatable, heater.getCapability(CAPABILITY_HEAT_CONTAINER, front));
            for (EnumFacing side : EnumFacing.VALUES) {
                if (side == front) continue;
                assertNull(heater.getCapability(CAPABILITY_HEAT_CONTAINER, side));
            }
        }
    }

    @Test
    void unpoweredHeaterCoolsOnlyOnTwentyTickBoundaries() {
        TestHeater heater = new TestHeater(GTValues.ULV);
        heater.energy().addEnergy(8);
        heater.tick(1);
        int heated = heater.heatable.getTemperature();
        assertTrue(heated > 293);
        heater.tick(18);
        assertEquals(heated, heater.heatable.getTemperature());
        heater.tick(1);
        assertTrue(heater.heatable.getTemperature() < heated);
        heater.tick(20);
        assertEquals(293, heater.heatable.getTemperature());
        assertEquals(0, heater.writeToNBT(new NBTTagCompound()).getLong("WarmupHu"));
        assertTrue(heater.isWorkingEnabled());
    }

    private static final class TestHeater extends MetaTileEntityElectricHeater {

        private final World world = new HeadlessServerWorld();
        private long timer;

        private TestHeater(int tier) {
            super(new ResourceLocation("gregtech", "test_electric_heater"), tier);
        }

        private IEnergyContainer energy() {
            return energyContainer;
        }

        private void tick(int count) {
            for (int i = 0; i < count; i++) {
                world.getWorldInfo().setWorldTotalTime(++timer);
                update();
            }
        }

        @Override public World getWorld() { return world; }
        @Override public long getOffsetTimer() { return timer; }
        @Override public boolean getIsWeatherOrTerrainResistant() { return true; }
    }
}
