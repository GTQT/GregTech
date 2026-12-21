package gregtech.common.entities;

import net.minecraft.nbt.NBTTagCompound;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTMiningLaserHelperTest {

    @Test
    void headingValidationAnglesExpirationAndRangeDecayHandleBoundaries() {
        assertEquals(5.0D, GTMiningLaserHelper.computeHeadingLength(3.0D, 0.0D, 4.0D), 1e-9);
        assertTrue(GTMiningLaserHelper.isValidHeadingLength(1.0E-7D));
        assertFalse(GTMiningLaserHelper.isValidHeadingLength(9.9E-8D));
        assertFalse(GTMiningLaserHelper.isValidHeadingLength(Double.NaN));
        assertFalse(GTMiningLaserHelper.isValidHeadingLength(Double.POSITIVE_INFINITY));
        assertEquals(90.0F, GTMiningLaserHelper.computeYawDegrees(1.0D, 0.0D), 1e-4F);
        assertEquals(45.0F, GTMiningLaserHelper.computePitchDegrees(3.0D, 5.0D, 4.0D), 1e-4F);

        assertFalse(GTMiningLaserHelper.isLaserExpired(1.0F, 0.1F, 1));
        assertTrue(GTMiningLaserHelper.isLaserExpired(0.99F, 5.0F, 1));
        assertTrue(GTMiningLaserHelper.isLaserExpired(Float.NaN, 5.0F, 1));
        assertTrue(GTMiningLaserHelper.isLaserExpired(10.0F, 0.0F, 1));
        assertTrue(GTMiningLaserHelper.isLaserExpired(10.0F, Float.NaN, 1));
        assertTrue(GTMiningLaserHelper.isLaserExpired(10.0F, 5.0F, 0));
        assertEquals(4.5F, GTMiningLaserHelper.decayPowerInAir(5.0F), 1e-6F);
        assertEquals(9.0F, GTMiningLaserHelper.decrementRange(10.0F, 0.6D, 0.8D, 0.0D), 1e-6F);
    }

    @Test
    void entityHitFilteringAndClosestTargetSelectionAvoidZeroDistanceBug() {
        assertFalse(GTMiningLaserHelper.canHitEntity(false, false, 10));
        assertTrue(GTMiningLaserHelper.canHitEntity(true, false, 0));
        assertFalse(GTMiningLaserHelper.canHitEntity(true, true, 4));
        assertTrue(GTMiningLaserHelper.canHitEntity(true, true, 5));

        assertTrue(GTMiningLaserHelper.isCloserEntityHit(false, 0.0D, 0.0D));
        assertFalse(GTMiningLaserHelper.isCloserEntityHit(true, 1.5D, 0.0D));
        assertFalse(GTMiningLaserHelper.isCloserEntityHit(true, 0.0D, 0.0D));
        assertTrue(GTMiningLaserHelper.isCloserEntityHit(true, 0.4D, 1.2D));
        assertFalse(GTMiningLaserHelper.isCloserEntityHit(true, 1.2D, 1.2D));
    }

    @Test
    void entityDamageFireDurationAndBlockHardnessPowerMathRespectBounds() {
        assertEquals(0, GTMiningLaserHelper.computeEntityDamage(-2.0F));
        assertEquals(0, GTMiningLaserHelper.computeEntityDamage(0.9F));
        assertEquals(5, GTMiningLaserHelper.computeEntityDamage(5.8F));

        assertEquals(0, GTMiningLaserHelper.computeFireDurationSeconds(0, true));
        assertEquals(0, GTMiningLaserHelper.computeFireDurationSeconds(-1, false));
        assertEquals(5, GTMiningLaserHelper.computeFireDurationSeconds(5, false));
        assertEquals(10, GTMiningLaserHelper.computeFireDurationSeconds(5, true));
        assertEquals(Integer.MAX_VALUE, GTMiningLaserHelper.computeFireDurationSeconds(Integer.MAX_VALUE, true));

        assertTrue(GTMiningLaserHelper.isUnbreakableHardness(-1.0F));
        assertTrue(GTMiningLaserHelper.isUnbreakableHardness(Float.NaN));
        assertFalse(GTMiningLaserHelper.isUnbreakableHardness(0.0F));
        assertEquals(3.0F, GTMiningLaserHelper.computeRemainingPowerAfterBlock(5.0F, 3.0F), 1e-6F);
        assertTrue(GTMiningLaserHelper.hasEnoughPowerToBreak(0.0F));
        assertFalse(GTMiningLaserHelper.hasEnoughPowerToBreak(-0.01F));
    }

    @Test
    void blockDropModesSmeltCountIgnitionAndTrailCoordinatesMatchSpec() {
        assertEquals(GTMiningLaserHelper.DROP_MODE_EXPLODE_TNT,
                GTMiningLaserHelper.resolveBlockDropMode(true, true, true));
        assertEquals(GTMiningLaserHelper.DROP_MODE_VAPORIZE_ICE,
                GTMiningLaserHelper.resolveBlockDropMode(false, true, true));
        assertEquals(GTMiningLaserHelper.DROP_MODE_SMELT,
                GTMiningLaserHelper.resolveBlockDropMode(false, true, false));
        assertEquals(GTMiningLaserHelper.DROP_MODE_NORMAL,
                GTMiningLaserHelper.resolveBlockDropMode(false, false, true));

        assertEquals(0, GTMiningLaserHelper.computeSmeltedDropCount(0, 5));
        assertEquals(0, GTMiningLaserHelper.computeSmeltedDropCount(5, -1));
        assertEquals(12, GTMiningLaserHelper.computeSmeltedDropCount(3, 4));
        assertEquals(Integer.MAX_VALUE, GTMiningLaserHelper.computeSmeltedDropCount(Integer.MAX_VALUE, 2));

        assertTrue(GTMiningLaserHelper.shouldSpawnNormalBlockDrops(GTMiningLaserHelper.DROP_MODE_NORMAL, true));
        assertTrue(GTMiningLaserHelper.shouldSpawnNormalBlockDrops(GTMiningLaserHelper.DROP_MODE_SMELT, false));
        assertFalse(GTMiningLaserHelper.shouldSpawnNormalBlockDrops(GTMiningLaserHelper.DROP_MODE_SMELT, true));
        assertFalse(GTMiningLaserHelper.shouldSpawnNormalBlockDrops(GTMiningLaserHelper.DROP_MODE_EXPLODE_TNT, false));
        assertFalse(GTMiningLaserHelper.shouldSpawnNormalBlockDrops(GTMiningLaserHelper.DROP_MODE_VAPORIZE_ICE, false));

        assertTrue(GTMiningLaserHelper.shouldIgniteBlock(0, true));
        assertFalse(GTMiningLaserHelper.shouldIgniteBlock(1, true));
        assertFalse(GTMiningLaserHelper.shouldIgniteBlock(0, false));
        assertEquals(10.0D, GTMiningLaserHelper.computeTrailCoord(10.0D, 2.0D, 0), 1e-9);
        assertEquals(8.5D, GTMiningLaserHelper.computeTrailCoord(10.0D, 2.0D, 3), 1e-9);
    }

    @Test
    void laserNbtRoundTripPreservesAllFields() {
        NBTTagCompound tag = new NBTTagCompound();
        GTMiningLaserHelper.writeLaserNbt(tag, 32.5F, 12.0F, 7, true, false);
        assertEquals(32.5F, GTMiningLaserHelper.readRange(tag), 1e-6F);
        assertEquals(12.0F, GTMiningLaserHelper.readPower(tag), 1e-6F);
        assertEquals(7, GTMiningLaserHelper.readBlockBreaks(tag));
        assertTrue(GTMiningLaserHelper.readExplosive(tag));
        assertFalse(GTMiningLaserHelper.readSmelt(tag));

        NBTTagCompound tag2 = new NBTTagCompound();
        GTMiningLaserHelper.writeLaserNbt(tag2, Float.POSITIVE_INFINITY, 8.0F, Integer.MAX_VALUE, false, true);
        assertEquals(Float.POSITIVE_INFINITY, GTMiningLaserHelper.readRange(tag2));
        assertFalse(GTMiningLaserHelper.readExplosive(tag2));
        assertTrue(GTMiningLaserHelper.readSmelt(tag2));
    }

    @Property
    void smeltedDropCountNeverOverflowsAndMatchesProduct(
            @ForAll @IntRange(min = 1, max = 100_000) int resultCount,
            @ForAll @IntRange(min = 1, max = 100_000) int rawCount) {
        int actual = GTMiningLaserHelper.computeSmeltedDropCount(resultCount, rawCount);
        long expected = Math.min((long) resultCount * (long) rawCount, Integer.MAX_VALUE);
        assertEquals((int) expected, actual);
        assertTrue(actual > 0);
    }
}
