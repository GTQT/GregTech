package gregtech.api.items.toolitem;

import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolStatMathTest {

    @Test
    void saturatingMultiplyAndComputeMaxDurabilityHandleEdges() {
        assertEquals(0, ToolStatMath.saturatingMultiply(0, Integer.MAX_VALUE));
        assertEquals(0, ToolStatMath.saturatingMultiply(Integer.MAX_VALUE, 0));
        assertEquals(Integer.MAX_VALUE, ToolStatMath.saturatingMultiply(50000, 50000));
        assertEquals(Integer.MIN_VALUE, ToolStatMath.saturatingMultiply(-50000, 50000));
        assertEquals(120, ToolStatMath.saturatingMultiply(12, 10));
        assertEquals(199, ToolStatMath.computeMaxDurability(100, 0, 2.0F));
        assertEquals(149, ToolStatMath.computeMaxDurability(100, 25, 2.0F));
        assertEquals(0, ToolStatMath.computeMaxDurability(100, 0, Float.NaN));
        assertEquals(0, ToolStatMath.computeMaxDurability(100, 0, 0.0F));
        assertEquals(99, ToolStatMath.computeMaxDurability(100, 10, 0.0F));
        assertEquals(0, ToolStatMath.computeMaxDurability(0, 0, 1.0F));
        assertEquals(Integer.MAX_VALUE, ToolStatMath.computeMaxDurability(Integer.MAX_VALUE, 0, 2.0F));
        assertEquals(Integer.MAX_VALUE, ToolStatMath.computeMaxDurability(Integer.MAX_VALUE, 100, Float.POSITIVE_INFINITY));
        assertEquals(0, ToolStatMath.computeMaxDurability(0, 0, Float.POSITIVE_INFINITY));
    }

    @Test
    void damageRatioAndElectricCostClampWithoutOverflow() {
        assertEquals(0, ToolStatMath.addDamageSaturated(5, -10));
        assertEquals(Integer.MAX_VALUE, ToolStatMath.addDamageSaturated(Integer.MAX_VALUE, 10));
        assertEquals(17, ToolStatMath.addDamageSaturated(10, 7));
        assertEquals(0.0D, ToolStatMath.durabilityRatio(5, 0));
        assertEquals(0.0D, ToolStatMath.durabilityRatio(-1, 10));
        assertEquals(1.0D, ToolStatMath.durabilityRatio(15, 10));
        assertEquals(0.25D, ToolStatMath.durabilityRatio(25, 100));
        assertEquals(0, ToolStatMath.electricDamageCost(0, 10));
        assertEquals(0, ToolStatMath.electricDamageCost(10, -2));
        assertEquals(Integer.MAX_VALUE, ToolStatMath.electricDamageCost(Integer.MAX_VALUE, 2));
        assertEquals(30, ToolStatMath.electricDamageCost(6, 5));
    }

    @Test
    void aoeFortuneSlotCycleAndSoundHelpersCoverBoundaries() {
        assertEquals(0, ToolStatMath.clampAoE(3, 0));
        assertEquals(0, ToolStatMath.clampAoE(-1, 5));
        assertEquals(3, ToolStatMath.clampAoE(3, 5));
        assertEquals(5, ToolStatMath.clampAoE(9, 5));
        assertEquals(0, ToolStatMath.increaseAoE(2, 1, 0));
        assertEquals(0, ToolStatMath.increaseAoE(0, Integer.MIN_VALUE, 5));
        assertEquals(5, ToolStatMath.increaseAoE(Integer.MAX_VALUE, 10, 5));
        assertEquals(4, ToolStatMath.increaseAoE(2, 2, 5));
        assertEquals(0, ToolStatMath.hammerFortuneBonus(0, 3));
        assertEquals(0, ToolStatMath.hammerFortuneBonus(3, 0));
        assertEquals(2, ToolStatMath.hammerFortuneBonus(3, 9));
        assertEquals(0, ToolStatMath.clampSelectedSlot(2, 0));
        assertEquals(0, ToolStatMath.clampSelectedSlot(-3, 4));
        assertEquals(3, ToolStatMath.clampSelectedSlot(9, 4));
        assertEquals(0, ToolStatMath.cycleToolIndex(1, 0));
        assertEquals(0, ToolStatMath.cycleToolIndex(-1, 3));
        assertEquals(0, ToolStatMath.cycleToolIndex(2, 3));
        assertEquals(2, ToolStatMath.cycleToolIndex(Integer.MAX_VALUE, 3));
        assertTrue(ToolStatMath.isValidCachedSlot(true, 0, 36));
        assertFalse(ToolStatMath.isValidCachedSlot(false, 0, 36));
        assertFalse(ToolStatMath.isValidCachedSlot(true, -1, 36));
        assertFalse(ToolStatMath.isValidCachedSlot(true, 36, 36));
        assertTrue(ToolStatMath.shouldPlayCraftingSound(100, 50, -1));
        assertTrue(ToolStatMath.shouldPlayCraftingSound(Integer.MIN_VALUE, 0, 1000));
        assertFalse(ToolStatMath.shouldPlayCraftingSound(1500, 500, 1000));
        assertTrue(ToolStatMath.shouldPlayCraftingSound(1501, 500, 1000));
    }

    @Test
    void collectTreeOffsetsDeduplicatesSortsTopFirstAndHonorsLimit() {
        Set<BlockPos> logs = new HashSet<>(Arrays.asList(
                new BlockPos(0, 1, 0), new BlockPos(1, 1, 0), new BlockPos(0, 2, 0), new BlockPos(0, 3, 0)));
        List<BlockPos> all = ToolStatMath.collectTreeOffsets(0, 1, 0,
                (x, y, z) -> logs.contains(new BlockPos(x, y, z)), 16);
        assertEquals(3, all.size());
        assertFalse(all.contains(new BlockPos(0, 1, 0)));
        assertEquals(3, all.get(0).getY());
        assertEquals(1, all.get(2).getY());
        assertEquals(Collections.emptyList(), ToolStatMath.collectTreeOffsets(0, 0, 0, null, 10));
        assertEquals(Collections.emptyList(),
                ToolStatMath.collectTreeOffsets(0, 0, 0, (x, y, z) -> true, 0));
        List<BlockPos> capped = ToolStatMath.collectTreeOffsets(0, 1, 0,
                (x, y, z) -> logs.contains(new BlockPos(x, y, z)), 2);
        assertEquals(2, capped.size());
    }
}
