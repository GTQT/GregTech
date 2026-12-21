package gregtech.common.blocks.bedrock;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BedrockFluidSpringHelperTest {

    @Test
    void tickGuardRequiresLoadedServerWorld() {
        assertTrue(BedrockFluidSpringHelper.shouldTick(true, false));
        assertFalse(BedrockFluidSpringHelper.shouldTick(false, false));
        assertFalse(BedrockFluidSpringHelper.shouldTick(true, true));
        assertFalse(BedrockFluidSpringHelper.shouldTick(false, true));

        assertEquals(500, BedrockFluidSpringHelper.MIN_INTERVAL);
        assertEquals(800, BedrockFluidSpringHelper.MAX_INTERVAL);
        assertEquals(700, BedrockFluidSpringHelper.INITIAL_INTERVAL);
        assertEquals(301, BedrockFluidSpringHelper.INTERVAL_SPAN);
    }

    @Test
    void timerAdvancementReadinessAndIntervalSpanMatchContract() {
        assertEquals(1, BedrockFluidSpringHelper.advanceTimer(0));
        assertEquals(700, BedrockFluidSpringHelper.advanceTimer(699));

        assertFalse(BedrockFluidSpringHelper.isEruptionReady(699, 700));
        assertTrue(BedrockFluidSpringHelper.isEruptionReady(700, 700));
        assertTrue(BedrockFluidSpringHelper.isEruptionReady(701, 700));

        assertEquals(500, BedrockFluidSpringHelper.computeNextInterval(0));
        assertEquals(650, BedrockFluidSpringHelper.computeNextInterval(150));
        assertEquals(800, BedrockFluidSpringHelper.computeNextInterval(BedrockFluidSpringHelper.INTERVAL_SPAN - 1));
    }

    @Test
    void chunkCoordFromBlockUsesArithmeticShiftAcrossZeroBoundary() {
        assertEquals(0, BedrockFluidSpringHelper.chunkCoordFromBlock(0));
        assertEquals(0, BedrockFluidSpringHelper.chunkCoordFromBlock(15));
        assertEquals(1, BedrockFluidSpringHelper.chunkCoordFromBlock(16));
        assertEquals(2, BedrockFluidSpringHelper.chunkCoordFromBlock(32));
        assertEquals(-1, BedrockFluidSpringHelper.chunkCoordFromBlock(-1));
        assertEquals(-1, BedrockFluidSpringHelper.chunkCoordFromBlock(-16));
        assertEquals(-2, BedrockFluidSpringHelper.chunkCoordFromBlock(-17));
        assertEquals(-3, BedrockFluidSpringHelper.chunkCoordFromBlock(-33));
    }

    @Test
    void eruptionGuardsRejectDepletedVeinsAndPlacelessFluids() {
        assertFalse(BedrockFluidSpringHelper.hasRemainingOperations(-1));
        assertFalse(BedrockFluidSpringHelper.hasRemainingOperations(0));
        assertTrue(BedrockFluidSpringHelper.hasRemainingOperations(1));
        assertTrue(BedrockFluidSpringHelper.hasRemainingOperations(100_000));

        assertTrue(BedrockFluidSpringHelper.canEruptFluid(true, true));
        assertFalse(BedrockFluidSpringHelper.canEruptFluid(true, false));
        assertFalse(BedrockFluidSpringHelper.canEruptFluid(false, true));
        assertFalse(BedrockFluidSpringHelper.canEruptFluid(false, false));
    }

    @Test
    void nbtStateRoundTripsAndFallsBackWhenIntervalKeyIsAbsent() {
        NBTTagCompound tag = new NBTTagCompound();
        assertEquals(0, BedrockFluidSpringHelper.readTimerFromNbt(tag));
        assertEquals(BedrockFluidSpringHelper.INITIAL_INTERVAL,
                BedrockFluidSpringHelper.readTicksUntilEruptionFromNbt(tag));

        BedrockFluidSpringHelper.writeStateToNbt(tag, 345, 612);
        assertEquals(345, tag.getInteger(BedrockFluidSpringHelper.NBT_TIMER));
        assertEquals(612, tag.getInteger(BedrockFluidSpringHelper.NBT_TICKS_UNTIL_ERUPTION));
        assertEquals(345, BedrockFluidSpringHelper.readTimerFromNbt(tag));
        assertEquals(612, BedrockFluidSpringHelper.readTicksUntilEruptionFromNbt(tag));

        NBTTagCompound explicitZero = new NBTTagCompound();
        BedrockFluidSpringHelper.writeStateToNbt(explicitZero, 0, 0);
        assertEquals(0, BedrockFluidSpringHelper.readTicksUntilEruptionFromNbt(explicitZero));
    }

    @Property(tries = 120)
    void computedIntervalAlwaysStaysWithinInclusiveBounds(
            @ForAll @IntRange(min = 0, max = BedrockFluidSpringHelper.INTERVAL_SPAN - 1) int offset,
            @ForAll @IntRange(min = -100_000, max = 100_000) int blockCoord) {
        int interval = BedrockFluidSpringHelper.computeNextInterval(offset);
        assertTrue(interval >= BedrockFluidSpringHelper.MIN_INTERVAL);
        assertTrue(interval <= BedrockFluidSpringHelper.MAX_INTERVAL);

        int chunk = BedrockFluidSpringHelper.chunkCoordFromBlock(blockCoord);
        assertEquals(Math.floorDiv(blockCoord, 16), chunk);
    }
}
