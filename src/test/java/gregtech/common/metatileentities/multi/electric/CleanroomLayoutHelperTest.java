package gregtech.common.metatileentities.multi.electric;

import gregtech.api.GTValues;

import net.minecraft.util.EnumFacing;

import org.junit.jupiter.api.Test;

import static gregtech.common.metatileentities.multi.electric.CleanroomLayoutHelper.CELL_BASE_BOUNDARY;
import static gregtech.common.metatileentities.multi.electric.CleanroomLayoutHelper.CELL_CONTROLLER;
import static gregtech.common.metatileentities.multi.electric.CleanroomLayoutHelper.CELL_FILTER;
import static gregtech.common.metatileentities.multi.electric.CleanroomLayoutHelper.CELL_FOUNDATION;
import static gregtech.common.metatileentities.multi.electric.CleanroomLayoutHelper.CELL_INTERIOR;
import static gregtech.common.metatileentities.multi.electric.CleanroomLayoutHelper.CELL_WALL_SLOT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CleanroomLayoutHelperTest {

    @Test
    void computeMaxProgressUsesFormulaMinimumAndSaturation() {
        assertEquals(100, CleanroomLayoutHelper.computeMaxProgress(5, 5, 5));
        assertEquals(100, CleanroomLayoutHelper.computeMaxProgress(5, 5, 4));
        assertEquals(100, CleanroomLayoutHelper.computeMaxProgress(5, 5, 0));
        assertEquals(125, CleanroomLayoutHelper.computeMaxProgress(5, 5, 6));
        assertEquals(225, CleanroomLayoutHelper.computeMaxProgress(5, 5, 10));
        assertEquals(200, CleanroomLayoutHelper.computeMaxProgress(5, 10, 5));
        assertEquals(Integer.MAX_VALUE - 1, CleanroomLayoutHelper.computeMaxProgress(1, 1, Integer.MAX_VALUE));
        assertEquals(Integer.MAX_VALUE, CleanroomLayoutHelper.computeMaxProgress(Integer.MAX_VALUE, 1, 2));
        assertEquals(Integer.MAX_VALUE, CleanroomLayoutHelper.computeMaxProgress(Integer.MAX_VALUE, 1, 3));
        assertEquals(Integer.MAX_VALUE, CleanroomLayoutHelper.computeMaxProgress(100_000, 100_000, 10));
    }

    @Test
    void resolveChannelSizeHandlesNullSpecialAndClampedValues() {
        assertEquals(15, CleanroomLayoutHelper.resolveChannelSize(null, 5, 15));
        assertEquals(15, CleanroomLayoutHelper.resolveChannelSize(0, 5, 15));
        assertEquals(15, CleanroomLayoutHelper.resolveChannelSize(-3, 5, 15));
        assertEquals(5, CleanroomLayoutHelper.resolveChannelSize(1, 5, 15));
        assertEquals(5, CleanroomLayoutHelper.resolveChannelSize(2, 5, 15));
        assertEquals(5, CleanroomLayoutHelper.resolveChannelSize(5, 5, 15));
        assertEquals(10, CleanroomLayoutHelper.resolveChannelSize(10, 5, 15));
        assertEquals(15, CleanroomLayoutHelper.resolveChannelSize(15, 5, 15));
        assertEquals(15, CleanroomLayoutHelper.resolveChannelSize(20, 5, 15));
    }

    @Test
    void centeredBoundsSplitOddAndEvenSpans() {
        assertEquals(0, CleanroomLayoutHelper.centeredNegBound(1));
        assertEquals(0, CleanroomLayoutHelper.centeredPosBound(1));
        assertEquals(2, CleanroomLayoutHelper.centeredNegBound(5));
        assertEquals(2, CleanroomLayoutHelper.centeredPosBound(5));
        assertEquals(2, CleanroomLayoutHelper.centeredNegBound(6));
        assertEquals(3, CleanroomLayoutHelper.centeredPosBound(6));
        assertEquals(3, CleanroomLayoutHelper.centeredNegBound(8));
        assertEquals(4, CleanroomLayoutHelper.centeredPosBound(8));
        assertEquals(7, CleanroomLayoutHelper.centeredNegBound(15));
        assertEquals(7, CleanroomLayoutHelper.centeredPosBound(15));
    }

    @Test
    void classifyCellCoversTopAndBottomLayers() {
        // Asymmetric bounds: left=2, right=3, back=2, front=4, height=4
        assertEquals(CELL_CONTROLLER, CleanroomLayoutHelper.classifyCell(0, 0, 0, 2, 3, 2, 4, 4));
        assertEquals(CELL_BASE_BOUNDARY, CleanroomLayoutHelper.classifyCell(-2, 0, 0, 2, 3, 2, 4, 4));
        assertEquals(CELL_BASE_BOUNDARY, CleanroomLayoutHelper.classifyCell(3, 0, 0, 2, 3, 2, 4, 4));
        assertEquals(CELL_BASE_BOUNDARY, CleanroomLayoutHelper.classifyCell(0, -2, 0, 2, 3, 2, 4, 4));
        assertEquals(CELL_BASE_BOUNDARY, CleanroomLayoutHelper.classifyCell(0, 4, 0, 2, 3, 2, 4, 4));
        assertEquals(CELL_FILTER, CleanroomLayoutHelper.classifyCell(1, 2, 0, 2, 3, 2, 4, 4));
        assertEquals(CELL_BASE_BOUNDARY, CleanroomLayoutHelper.classifyCell(-2, 0, 4, 2, 3, 2, 4, 4));
        assertEquals(CELL_BASE_BOUNDARY, CleanroomLayoutHelper.classifyCell(3, 0, 4, 2, 3, 2, 4, 4));
        assertEquals(CELL_BASE_BOUNDARY, CleanroomLayoutHelper.classifyCell(0, -2, 4, 2, 3, 2, 4, 4));
        assertEquals(CELL_BASE_BOUNDARY, CleanroomLayoutHelper.classifyCell(0, 4, 4, 2, 3, 2, 4, 4));
        assertEquals(CELL_FOUNDATION, CleanroomLayoutHelper.classifyCell(0, 0, 4, 2, 3, 2, 4, 4));
        assertEquals(CELL_WALL_SLOT, CleanroomLayoutHelper.classifyCell(1, 0, 4, 2, 3, 2, 4, 4));
        assertEquals(CELL_WALL_SLOT, CleanroomLayoutHelper.classifyCell(0, 1, 4, 2, 3, 2, 4, 4));
    }

    @Test
    void classifyCellCoversMiddleLayerCornersWallsAndInterior() {
        assertEquals(CELL_BASE_BOUNDARY, CleanroomLayoutHelper.classifyCell(-2, -2, 2, 2, 3, 2, 4, 4));
        assertEquals(CELL_BASE_BOUNDARY, CleanroomLayoutHelper.classifyCell(-2, 4, 2, 2, 3, 2, 4, 4));
        assertEquals(CELL_BASE_BOUNDARY, CleanroomLayoutHelper.classifyCell(3, -2, 2, 2, 3, 2, 4, 4));
        assertEquals(CELL_BASE_BOUNDARY, CleanroomLayoutHelper.classifyCell(3, 4, 2, 2, 3, 2, 4, 4));
        assertEquals(CELL_WALL_SLOT, CleanroomLayoutHelper.classifyCell(-2, 1, 2, 2, 3, 2, 4, 4));
        assertEquals(CELL_WALL_SLOT, CleanroomLayoutHelper.classifyCell(3, 1, 2, 2, 3, 2, 4, 4));
        assertEquals(CELL_WALL_SLOT, CleanroomLayoutHelper.classifyCell(1, -2, 2, 2, 3, 2, 4, 4));
        assertEquals(CELL_WALL_SLOT, CleanroomLayoutHelper.classifyCell(1, 4, 2, 2, 3, 2, 4, 4));
        assertEquals(CELL_INTERIOR, CleanroomLayoutHelper.classifyCell(0, 0, 2, 2, 3, 2, 4, 4));
        assertEquals(CELL_INTERIOR, CleanroomLayoutHelper.classifyCell(2, 3, 1, 2, 3, 2, 4, 4));
        assertEquals(CELL_INTERIOR, CleanroomLayoutHelper.classifyCell(-1, -1, 3, 2, 3, 2, 4, 4));
    }

    @Test
    void getActualDoorFacingHandlesClosedLeftAndRightHinges() {
        assertEquals(EnumFacing.NORTH, CleanroomLayoutHelper.getActualDoorFacing(EnumFacing.NORTH, true, false));
        assertEquals(EnumFacing.NORTH, CleanroomLayoutHelper.getActualDoorFacing(EnumFacing.NORTH, false, false));
        assertEquals(EnumFacing.EAST, CleanroomLayoutHelper.getActualDoorFacing(EnumFacing.EAST, true, false));
        assertEquals(EnumFacing.SOUTH, CleanroomLayoutHelper.getActualDoorFacing(EnumFacing.SOUTH, false, false));
        assertEquals(EnumFacing.EAST, CleanroomLayoutHelper.getActualDoorFacing(EnumFacing.NORTH, true, true));
        assertEquals(EnumFacing.SOUTH, CleanroomLayoutHelper.getActualDoorFacing(EnumFacing.EAST, true, true));
        assertEquals(EnumFacing.WEST, CleanroomLayoutHelper.getActualDoorFacing(EnumFacing.SOUTH, true, true));
        assertEquals(EnumFacing.NORTH, CleanroomLayoutHelper.getActualDoorFacing(EnumFacing.WEST, true, true));
        assertEquals(EnumFacing.WEST, CleanroomLayoutHelper.getActualDoorFacing(EnumFacing.NORTH, false, true));
        assertEquals(EnumFacing.NORTH, CleanroomLayoutHelper.getActualDoorFacing(EnumFacing.EAST, false, true));
        assertEquals(EnumFacing.EAST, CleanroomLayoutHelper.getActualDoorFacing(EnumFacing.SOUTH, false, true));
        assertEquals(EnumFacing.SOUTH, CleanroomLayoutHelper.getActualDoorFacing(EnumFacing.WEST, false, true));
    }

    @Test
    void computeDoorCheckAxesAndPairCompatibilityMatchGeometry() {
        assertEquals(1, CleanroomLayoutHelper.computeDoorCheckX(EnumFacing.NORTH, false));
        assertEquals(0, CleanroomLayoutHelper.computeDoorCheckX(EnumFacing.NORTH, true));
        assertEquals(1, CleanroomLayoutHelper.computeDoorCheckX(EnumFacing.SOUTH, false));
        assertEquals(0, CleanroomLayoutHelper.computeDoorCheckX(EnumFacing.SOUTH, true));
        assertEquals(0, CleanroomLayoutHelper.computeDoorCheckX(EnumFacing.EAST, false));
        assertEquals(1, CleanroomLayoutHelper.computeDoorCheckX(EnumFacing.EAST, true));
        assertEquals(0, CleanroomLayoutHelper.computeDoorCheckX(EnumFacing.WEST, false));
        assertEquals(1, CleanroomLayoutHelper.computeDoorCheckX(EnumFacing.WEST, true));
        assertEquals(1, CleanroomLayoutHelper.computeDoorCheckZ(0));
        assertEquals(0, CleanroomLayoutHelper.computeDoorCheckZ(1));
        assertTrue(CleanroomLayoutHelper.isDoorPairCompatible(EnumFacing.NORTH, EnumFacing.NORTH));
        assertTrue(CleanroomLayoutHelper.isDoorPairCompatible(EnumFacing.NORTH, EnumFacing.EAST));
        assertTrue(CleanroomLayoutHelper.isDoorPairCompatible(EnumFacing.NORTH, EnumFacing.WEST));
        assertFalse(CleanroomLayoutHelper.isDoorPairCompatible(EnumFacing.NORTH, EnumFacing.SOUTH));
        assertFalse(CleanroomLayoutHelper.isDoorPairCompatible(EnumFacing.EAST, EnumFacing.WEST));
    }

    @Test
    void cleanAmountClampAndAdjustPreventOutOfRangeAndOverflow() {
        assertEquals(0, CleanroomLayoutHelper.clampCleanAmount(Integer.MIN_VALUE));
        assertEquals(0, CleanroomLayoutHelper.clampCleanAmount(-1));
        assertEquals(0, CleanroomLayoutHelper.clampCleanAmount(0));
        assertEquals(50, CleanroomLayoutHelper.clampCleanAmount(50));
        assertEquals(100, CleanroomLayoutHelper.clampCleanAmount(100));
        assertEquals(100, CleanroomLayoutHelper.clampCleanAmount(101));
        assertEquals(100, CleanroomLayoutHelper.clampCleanAmount(Integer.MAX_VALUE));
        assertEquals(0, CleanroomLayoutHelper.adjustCleanAmount(0, 0));
        assertEquals(0, CleanroomLayoutHelper.adjustCleanAmount(10, -20));
        assertEquals(0, CleanroomLayoutHelper.adjustCleanAmount(Integer.MIN_VALUE, -1));
        assertEquals(75, CleanroomLayoutHelper.adjustCleanAmount(50, 25));
        assertEquals(25, CleanroomLayoutHelper.adjustCleanAmount(50, -25));
        assertEquals(100, CleanroomLayoutHelper.adjustCleanAmount(100, 0));
        assertEquals(100, CleanroomLayoutHelper.adjustCleanAmount(80, 30));
        assertEquals(100, CleanroomLayoutHelper.adjustCleanAmount(Integer.MAX_VALUE, 1));
    }

    @Test
    void energyTierAndDrainClampBoundsAndUseCleanTrickle() {
        assertEquals(GTValues.LV, CleanroomLayoutHelper.computeCleanEnergyTier(-5));
        assertEquals(GTValues.LV, CleanroomLayoutHelper.computeCleanEnergyTier(0));
        assertEquals(GTValues.LV, CleanroomLayoutHelper.computeCleanEnergyTier(GTValues.LV));
        assertEquals(GTValues.IV, CleanroomLayoutHelper.computeCleanEnergyTier(GTValues.IV));
        assertEquals(GTValues.MAX, CleanroomLayoutHelper.computeCleanEnergyTier(GTValues.MAX));
        assertEquals(GTValues.MAX, CleanroomLayoutHelper.computeCleanEnergyTier(GTValues.MAX + 1));
        assertEquals(4L, CleanroomLayoutHelper.computeEnergyDrain(true, GTValues.LV));
        assertEquals(4L, CleanroomLayoutHelper.computeEnergyDrain(true, GTValues.MAX));
        assertEquals(30L, CleanroomLayoutHelper.computeEnergyDrain(false, GTValues.ULV));
        assertEquals(30L, CleanroomLayoutHelper.computeEnergyDrain(false, GTValues.LV));
        assertEquals(480L, CleanroomLayoutHelper.computeEnergyDrain(false, GTValues.HV));
        assertEquals(2013265920L, CleanroomLayoutHelper.computeEnergyDrain(false, 99));
    }
}
