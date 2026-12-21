package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.heat.SensibleHeatLedger;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.util.TaskScheduler;
import gregtech.common.metatileentities.electric.MetaTileEntityElectricHeater;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityHeatHatch;
import gregtech.common.pipelike.heat.net.HeatNet;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeatConductorTestSupport;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.world.WorldEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static gregtech.api.capability.GregtechCapabilities.CAPABILITY_HEAT_CONTAINER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith({ HeadlessMteTestExtension.class, HeatConductorTestSupport.class })
class HeatMigrationTest {

    private QueuedUnloadTestWorld world;

    @AfterEach
    void releaseWorld() {
        if (world == null) return;
        WorldEvent.Unload event = new WorldEvent.Unload(world);
        HeatNet.onWorldUnload(event);
        TaskScheduler.onWorldUnload(event);
    }

    @Test
    void hotLegacyHatchRetainsOnlyItsSinglePaidHu() {
        HeatContainerHandler input = inputHatch();
        input.deserializeNBT(legacyTrait(1, 673));
        assertEquals(1.0, input.getSensibleHeatLedger().storedHu());
        assertTrue(input.getSensibleHeatLedger().temperatureK() < 294.0);
        assertEquals(0, input.getUsableHeat(573));
        NBTTagCompound upgraded = input.serializeNBT();
        assertEquals(2, upgraded.getInteger("ThermalModelVersion"));
        input.deserializeNBT(upgraded);
        assertEquals(upgraded, input.serializeNBT());
        assertEquals(1, input.getHeatStored());
    }

    @Test
    void legacyHatchClampsAtBothBoundsAndKeepsTheFullWorkingReserve() {
        HeatContainerHandler input = inputHatch();
        input.deserializeNBT(legacyTrait(Long.MAX_VALUE, 293));
        assertEquals(2048, input.getHeatStored());
        assertEquals(673, input.getTemperature());
        assertEquals(512, input.getUsableHeat(673));
        assertEquals(0, input.getUsableHeat(674));
        input.deserializeNBT(legacyTrait(-1, 673));
        assertEquals(0, input.getHeatStored());
        assertEquals(293, input.getTemperature());
        assertEquals(0, input.getUsableHeat(293));
    }

    @Test
    void heaterMigratesWarmupOnceEvenIfTheOldKeyOutlivesAWithdrawal() {
        MetaTileEntityElectricHeater heater = heater();
        assertEquals(GTValues.V[GTValues.LV] * 20, container(heater).getMaxOutputHeatFlow());
        NBTTagCompound old = heater.writeToNBT(new NBTTagCompound());
        old.setTag("HeatContainerHandler", legacyTrait(73, 483));
        old.setLong("WarmupHu", 512L);
        old.setBoolean("isWorkingEnabled", false);
        heater.readFromNBT(old);
        assertFalse(heater.isWorkingEnabled());
        assertEquals(512, container(heater).getHeatStored());
        assertEquals(-32.25, container(heater).changeHeatExact(-32.25));
        NBTTagCompound saved = heater.writeToNBT(new NBTTagCompound());
        saved.setLong("WarmupHu", 512L);
        MetaTileEntityElectricHeater loaded = heater();
        loaded.readFromNBT(saved);
        assertEquals(479.75, container(loaded).getSensibleHeatLedger().storedHu());
        assertFalse(loaded.isWorkingEnabled());
        loaded.readFromNBT(loaded.writeToNBT(new NBTTagCompound()));
        assertEquals(479.75, container(loaded).getSensibleHeatLedger().storedHu());
    }

    @Test
    void higherLegacyOutputBufferWinsWithoutAddingWarmupAgain() {
        MetaTileEntityElectricHeater heater = heater();
        NBTTagCompound saved = heater.writeToNBT(new NBTTagCompound());
        saved.setTag("HeatContainerHandler", legacyTrait(1600, 673));
        saved.setLong("WarmupHu", 1024L);
        heater.readFromNBT(saved);
        assertEquals(1600, container(heater).getHeatStored());
        assertEquals(64, container(heater).getUsableHeat(673));
        NBTTagCompound upgraded = heater.writeToNBT(new NBTTagCompound());
        heater.readFromNBT(upgraded);
        assertEquals(1600, container(heater).getHeatStored());
    }

    @Test
    void fractionalBalanceAndSubUlpCreditSurviveTheTraitRoundTrip() {
        HeatContainerHandler input = inputHatch();
        input.changeHeatExact(512.125);
        input.changeHeatExact(Math.ulp(512.125) / 4);
        SensibleHeatLedger initial = input.getSensibleHeatLedger();
        assertNotEquals(0.0, initial.compensationHu());
        HeatContainerHandler loaded = inputHatch();
        loaded.deserializeNBT(input.serializeNBT());
        SensibleHeatLedger restored = loaded.getSensibleHeatLedger();
        assertEquals(initial.storedHu(), restored.storedHu());
        assertEquals(initial.compensationHu(), restored.compensationHu());
    }

    @ParameterizedTest
    @CsvSource({ "0,473,7", "1,573,30", "1,673,30", "2,773,120", "2,873,120" })
    void directHeaterSustainsTwoThousandTicksAcrossReload(int tier, int requiredK, int load) {
        HeatContainerHandler source = container(new MetaTileEntityElectricHeater(
                new ResourceLocation("gregtech", "direct_heater"), tier));
        HeatContainerHandler input = container(new MetaTileEntityHeatHatch(
                new ResourceLocation("gregtech", "direct_hatch"), tier, false));
        connect(source.getMetaTileEntity(), input.getMetaTileEntity());
        long power = GTValues.V[tier];
        assertEquals(power, source.getPlatformRate());
        long paid = 0;
        int completed = 0;
        for (int tick = 1; tick <= 2200 && completed < 2000; tick++) {
            paid += source.changeHeat(power);
            conduct(source, input, tick);
            if (completed == 0 && input.getUsableHeat(requiredK) < 3 * load) {
                assertTrue(tick < 200, "Cold start exceeded ten seconds");
                continue;
            }
            assertEquals(load, input.tryConsumeHeat(load, requiredK, false));
            if (++completed == 1000) {
                source.deserializeNBT(source.serializeNBT());
                input.deserializeNBT(input.serializeNBT());
            }
            BigDecimal remaining = balance(source).add(balance(input));
            assertEquals(0, remaining.compareTo(BigDecimal.valueOf(paid - (long) completed * load)));
        }
        assertEquals(2000, completed);
    }

    private void connect(MetaTileEntity heater, MetaTileEntity input) {
        world = new QueuedUnloadTestWorld();
        BlockPos pos = new BlockPos(8, 64, 8);
        heater.setFrontFacing(EnumFacing.EAST);
        input.setFrontFacing(EnumFacing.WEST);
        world.placeMte(pos, heater);
        world.placeMte(pos.east(), input);
    }

    private void conduct(HeatContainerHandler source, HeatContainerHandler input, int tick) {
        world.getWorldInfo().setWorldTotalTime(tick);
        source.update();
        HeatNet.settleWorld(world);
        assertTrue(source.getSensibleHeatLedger().temperatureK() >= input.getSensibleHeatLedger().temperatureK(),
                "Heat transfer inverted the temperature gradient");
    }

    private static BigDecimal balance(HeatContainerHandler container) {
        SensibleHeatLedger heat = container.getSensibleHeatLedger();
        return new BigDecimal(heat.storedHu()).add(new BigDecimal(heat.compensationHu()));
    }

    private static NBTTagCompound legacyTrait(long hu, int temperature) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setLong("HeatStored", hu);
        tag.setInteger("Temperature", temperature);
        tag.setInteger("MaxTemperature", 673);
        tag.setLong("MaxHeatCapacity", 2048);
        return tag;
    }

    private static MetaTileEntityElectricHeater heater() {
        return new MetaTileEntityElectricHeater(new ResourceLocation("gregtech", "migration_heater"), GTValues.LV);
    }

    private static HeatContainerHandler inputHatch() {
        return container(new MetaTileEntityHeatHatch(new ResourceLocation("gregtech", "migration_hatch"),
                GTValues.LV, false));
    }

    private static HeatContainerHandler container(MetaTileEntity machine) {
        return (HeatContainerHandler) machine.getCapability(CAPABILITY_HEAT_CONTAINER, null);
    }
}
