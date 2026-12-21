package gregtech.common.entities;

import gregtech.common.entities.GTBoatEntity.GTBoatType;

import net.minecraft.nbt.NBTTagCompound;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTBoatHelperTest {

    @Test
    void boatTypeEnumPropertiesAndLookupPreserveAllFourVariants() {
        assertEquals(0.0D, GTBoatType.RUBBER_WOOD_BOAT.getMaxSpeed(false));
        assertEquals(0.0D, GTBoatType.TREATED_WOOD_BOAT.getMaxSpeed(true));
        assertEquals(1.0D, GTBoatType.RUBBER_WOOD_BOAT.getSpeedBoostFactor());
        assertEquals(1.12D, GTBoatType.CARBON_FIBER_BOAT.getMaxSpeed(false));
        assertEquals(1.25D, GTBoatType.CARBON_FIBER_BOAT.getSpeedBoostFactor());
        assertTrue(GTBoatType.CARBON_FIBER_BOAT.canSailOnLava());
        assertFalse(GTBoatType.ELECTRIC_BOAT.canSailOnLava());
        assertEquals(0.62D, GTBoatType.ELECTRIC_BOAT.getMaxSpeed(false));
        assertEquals(2.73D, GTBoatType.ELECTRIC_BOAT.getMaxSpeed(true));
        assertEquals(1.4D, GTBoatType.ELECTRIC_BOAT.getSpeedBoostFactor());

        assertEquals(GTBoatType.RUBBER_WOOD_BOAT, GTBoatType.byId(-1));
        assertEquals(GTBoatType.CARBON_FIBER_BOAT, GTBoatType.byId(2));
        assertEquals(GTBoatType.ELECTRIC_BOAT, GTBoatType.byId(3));
        assertEquals(GTBoatType.RUBBER_WOOD_BOAT, GTBoatType.byId(4));
        assertEquals(GTBoatType.TREATED_WOOD_BOAT, GTBoatType.byName("TREATED_WOOD_BOAT"));
        assertNull(GTBoatType.byName("UNKNOWN"));
        assertNull(GTBoatType.byName(null));
    }

    @Test
    void lavaBuoyancyAndSurfaceAccumulationComputeExactMotionY() {
        assertTrue(Double.isNaN(GTBoatHelper.finalizeLavaSurface(Double.NEGATIVE_INFINITY)));
        double surface = GTBoatHelper.accumulateLavaSurface(Double.NEGATIVE_INFINITY, 10, 0.875F);
        surface = GTBoatHelper.accumulateLavaSurface(surface, 10, 0.5F);
        assertEquals(10.875D, GTBoatHelper.finalizeLavaSurface(surface), 1e-9);

        assertEquals(-0.2D, GTBoatHelper.computeLavaBuoyancyMotionY(10.0D, -0.2D, Double.NaN), 1e-9);
        assertEquals(0.05D, GTBoatHelper.computeLavaBuoyancyMotionY(10.68D, 0.0D, 11.0D), 1e-9);
        assertEquals(0.12D, GTBoatHelper.computeLavaBuoyancyMotionY(9.0D, 0.0D, 11.0D), 1e-9);
        assertEquals(-0.1D, GTBoatHelper.computeLavaBuoyancyMotionY(10.88D, -0.2D, 11.0D), 1e-9);
        assertEquals(-0.08D, GTBoatHelper.computeLavaBuoyancyMotionY(11.0D, -0.08D, 11.0D), 1e-9);
        assertEquals(0.02D, GTBoatHelper.computeLavaBuoyancyMotionY(11.0D, 0.02D, 11.0D), 1e-9);
    }

    @Test
    void electricPowerDrainsWhenPaddledForwardAndClampsCapacity() {
        assertTrue(GTBoatHelper.isPaddledForward(true, true));
        assertFalse(GTBoatHelper.isPaddledForward(true, false));
        assertFalse(GTBoatHelper.isPaddledForward(false, true));
        assertTrue(GTBoatHelper.shouldUpdateElectricPower(GTBoatType.ELECTRIC_BOAT, false));
        assertFalse(GTBoatHelper.shouldUpdateElectricPower(GTBoatType.ELECTRIC_BOAT, true));
        assertFalse(GTBoatHelper.shouldUpdateElectricPower(GTBoatType.CARBON_FIBER_BOAT, false));

        assertEquals(0L, GTBoatHelper.clampStoredEnergy(-50L));
        assertEquals(40_000L, GTBoatHelper.clampStoredEnergy(40_000L));
        assertEquals(GTBoatHelper.ELECTRIC_BOAT_CAPACITY, GTBoatHelper.clampStoredEnergy(250_000L));
        assertEquals(68L, GTBoatHelper.consumeElectricTick(100L, true));
        assertEquals(0L, GTBoatHelper.consumeElectricTick(10L, true));
        assertEquals(0L, GTBoatHelper.consumeElectricTick(0L, true));
        assertEquals(100L, GTBoatHelper.consumeElectricTick(100L, false));
        assertTrue(GTBoatHelper.isElectricPowered(1L));
        assertFalse(GTBoatHelper.isElectricPowered(0L));
    }

    @Test
    void speedBoostScaleHonorsCapBoostFactorAndNonFiniteGuards() {
        assertEquals(1.0D, GTBoatHelper.computeSpeedBoostScale(false, GTBoatType.ELECTRIC_BOAT, true, 0.5D, 0.0D));
        assertEquals(1.0D, GTBoatHelper.computeSpeedBoostScale(true, null, true, 0.5D, 0.0D));
        assertEquals(1.0D, GTBoatHelper.computeSpeedBoostScale(true, GTBoatType.RUBBER_WOOD_BOAT, false, 0.5D, 0.0D));
        assertEquals(1.0D, GTBoatHelper.computeSpeedBoostScale(true, 1.0D, 1.0D, 0.5D, 0.0D));
        assertEquals(1.0D, GTBoatHelper.computeSpeedBoostScale(true, 0.0D, 1.5D, 0.5D, 0.0D));
        assertEquals(1.0D, GTBoatHelper.computeSpeedBoostScale(true, GTBoatType.ELECTRIC_BOAT, true, 1.0E-4D, 0.0D));
        assertEquals(1.0D, GTBoatHelper.computeSpeedBoostScale(true, GTBoatType.ELECTRIC_BOAT, true, Double.NaN, 0.0D));
        assertEquals(1.0D, GTBoatHelper.computeSpeedBoostScale(true, GTBoatType.ELECTRIC_BOAT, true,
                Double.POSITIVE_INFINITY, 0.0D));
        assertEquals(1.0D, GTBoatHelper.computeSpeedBoostScale(true, GTBoatType.CARBON_FIBER_BOAT, false, 1.12D, 0.0D));
        assertEquals(1.25D,
                GTBoatHelper.computeSpeedBoostScale(true, GTBoatType.CARBON_FIBER_BOAT, false, 0.3D, 0.4D), 1e-9);
        assertEquals(1.12D / 1.0D,
                GTBoatHelper.computeSpeedBoostScale(true, GTBoatType.CARBON_FIBER_BOAT, false, 0.6D, 0.8D), 1e-9);
        assertEquals(1.4D,
                GTBoatHelper.computeSpeedBoostScale(true, GTBoatType.ELECTRIC_BOAT, true, 1.0D, 0.0D), 1e-9);
        assertEquals(0.62D / 0.5D,
                GTBoatHelper.computeSpeedBoostScale(true, GTBoatType.ELECTRIC_BOAT, false, 0.3D, 0.4D), 1e-9);
    }

    @Test
    void attackDamageDropsAndFallRulesMatchBoatTypeContracts() {
        assertTrue(GTBoatHelper.shouldDropDestroyedWoodParts(GTBoatType.RUBBER_WOOD_BOAT, true));
        assertFalse(GTBoatHelper.shouldDropDestroyedWoodParts(GTBoatType.RUBBER_WOOD_BOAT, false));
        assertFalse(GTBoatHelper.shouldDropDestroyedWoodParts(GTBoatType.TREATED_WOOD_BOAT, true));
        assertTrue(GTBoatHelper.shouldChargeElectricDrop(1L));
        assertFalse(GTBoatHelper.shouldChargeElectricDrop(0L));

        assertTrue(GTBoatHelper.isIndirectSelfPassengerHit(true, true, true));
        assertFalse(GTBoatHelper.isIndirectSelfPassengerHit(false, true, true));
        assertFalse(GTBoatHelper.isIndirectSelfPassengerHit(true, false, true));
        assertFalse(GTBoatHelper.isIndirectSelfPassengerHit(true, true, false));
        assertEquals(35.0F, GTBoatHelper.computeNextDamageTaken(15.0F, 2.0F), 1e-6F);
        assertTrue(GTBoatHelper.shouldBreakOnAttack(true, 0.0F));
        assertTrue(GTBoatHelper.shouldBreakOnAttack(false, 40.1F));
        assertFalse(GTBoatHelper.shouldBreakOnAttack(false, 40.0F));
        assertTrue(GTBoatHelper.shouldDropOnAttackBreak(false, true));
        assertFalse(GTBoatHelper.shouldDropOnAttackBreak(true, true));
        assertFalse(GTBoatHelper.shouldDropOnAttackBreak(false, false));
    }

    @Test
    void fallDistanceAndBoatNbtRoundTripPreserveExactState() {
        assertTrue(GTBoatHelper.shouldCrashOnLanding(3.1F, true));
        assertFalse(GTBoatHelper.shouldCrashOnLanding(3.0F, true));
        assertFalse(GTBoatHelper.shouldCrashOnLanding(5.0F, false));

        assertEquals(2.5F, GTBoatHelper.accumulateFallDistance(1.0F, -1.5D, false, false, false), 1e-6F);
        assertEquals(2.5F, GTBoatHelper.accumulateFallDistance(1.0F, -1.5D, false, false, true), 1e-6F);
        assertEquals(1.0F, GTBoatHelper.accumulateFallDistance(1.0F, 0.0D, false, false, false), 1e-6F);
        assertEquals(1.0F, GTBoatHelper.accumulateFallDistance(1.0F, -1.5D, true, false, false), 1e-6F);
        assertEquals(1.0F, GTBoatHelper.accumulateFallDistance(1.0F, -1.5D, false, true, true), 1e-6F);
        assertEquals(2.5F, GTBoatHelper.accumulateFallDistance(1.0F, -1.5D, false, true, false), 1e-6F);

        NBTTagCompound tag = new NBTTagCompound();
        GTBoatHelper.writeBoatNbt(tag, GTBoatType.ELECTRIC_BOAT, 55_000L);
        assertEquals("ELECTRIC_BOAT", GTBoatHelper.readBoatTypeName(tag));
        assertEquals(55_000L, GTBoatHelper.readBoatEnergy(tag));
        tag.setLong(GTBoatHelper.NBT_ENERGY_KEY, 999_999L);
        assertEquals(GTBoatHelper.ELECTRIC_BOAT_CAPACITY, GTBoatHelper.readBoatEnergy(tag));
    }

    @Property
    void storedEnergyAlwaysStaysWithinZeroAndCapacity(@ForAll long rawEnergy, @ForAll boolean paddled) {
        long clamped = GTBoatHelper.clampStoredEnergy(rawEnergy);
        assertTrue(clamped >= 0L && clamped <= GTBoatHelper.ELECTRIC_BOAT_CAPACITY);
        long afterTick = GTBoatHelper.consumeElectricTick(clamped, paddled);
        assertTrue(afterTick >= 0L && afterTick <= clamped);
    }
}
