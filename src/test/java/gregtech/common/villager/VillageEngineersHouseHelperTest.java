package gregtech.common.villager;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.gen.structure.StructureBoundingBox;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VillageEngineersHouseHelperTest {

    @Test
    void groundLevelAbortVerticalOffsetAndCrateDecisionEnforceBoundaries() {
        assertTrue(VillageEngineersHouseHelper.shouldAbortOnGroundLevel(-1));
        assertFalse(VillageEngineersHouseHelper.shouldAbortOnGroundLevel(0));
        assertFalse(VillageEngineersHouseHelper.shouldAbortOnGroundLevel(64));

        assertEquals(3, VillageEngineersHouseHelper.computeVerticalOffset(64, 70));
        assertEquals(-1, VillageEngineersHouseHelper.computeVerticalOffset(60, 70));
        assertEquals(15, VillageEngineersHouseHelper.PIECE_WEIGHT);

        assertTrue(VillageEngineersHouseHelper.shouldPlaceCrate(true, false));
        assertFalse(VillageEngineersHouseHelper.shouldPlaceCrate(true, true));
        assertFalse(VillageEngineersHouseHelper.shouldPlaceCrate(false, false));
        assertFalse(VillageEngineersHouseHelper.shouldPlaceCrate(false, true));
    }

    @Test
    void itemFrameFacingCheckBoxAndSpawnGuardHandleAllOrientations() {
        assertNull(VillageEngineersHouseHelper.resolveItemFrameFacing(null));
        assertEquals(EnumFacing.SOUTH, VillageEngineersHouseHelper.resolveItemFrameFacing(EnumFacing.NORTH));
        assertEquals(EnumFacing.NORTH, VillageEngineersHouseHelper.resolveItemFrameFacing(EnumFacing.SOUTH));
        assertEquals(EnumFacing.WEST, VillageEngineersHouseHelper.resolveItemFrameFacing(EnumFacing.EAST));
        assertEquals(EnumFacing.EAST, VillageEngineersHouseHelper.resolveItemFrameFacing(EnumFacing.WEST));

        AxisAlignedBB box = VillageEngineersHouseHelper.createItemFrameCheckBox(10, 65, -20);
        assertEquals(9.875D, box.minX, 1e-9);
        assertEquals(65.0D, box.minY, 1e-9);
        assertEquals(-20.125D, box.minZ, 1e-9);
        assertEquals(11.125D, box.maxX, 1e-9);
        assertEquals(66.0D, box.maxY, 1e-9);
        assertEquals(-18.875D, box.maxZ, 1e-9);

        assertTrue(VillageEngineersHouseHelper.shouldSpawnItemFrame(true, true, false));
        assertFalse(VillageEngineersHouseHelper.shouldSpawnItemFrame(false, true, false));
        assertFalse(VillageEngineersHouseHelper.shouldSpawnItemFrame(true, false, false));
        assertFalse(VillageEngineersHouseHelper.shouldSpawnItemFrame(true, true, true));
    }

    @Test
    void componentBoundingBoxBuildPredicateAndPieceLimitRespectFacingsAndOverflow() {
        for (EnumFacing facing : EnumFacing.HORIZONTALS) {
            StructureBoundingBox box = VillageEngineersHouseHelper.createComponentBoundingBox(100, 64, 200, facing);
            assertEquals(10, box.getYSize());
            if (facing.getAxis() == EnumFacing.Axis.Z) {
                assertEquals(11, box.getXSize());
                assertEquals(9, box.getZSize());
            } else {
                assertEquals(9, box.getXSize());
                assertEquals(11, box.getZSize());
            }
        }

        assertTrue(VillageEngineersHouseHelper.canBuildComponent(true, false));
        assertFalse(VillageEngineersHouseHelper.canBuildComponent(false, false));
        assertFalse(VillageEngineersHouseHelper.canBuildComponent(true, true));
        assertEquals(Integer.MAX_VALUE,
                VillageEngineersHouseHelper.rollPieceLimit(new Random(7L), Integer.MAX_VALUE));
        boolean sawUpper = false;
        for (long seed = 0; seed < 32 && !sawUpper; seed++) {
            sawUpper = VillageEngineersHouseHelper.rollPieceLimit(new Random(seed), 3) == 4;
        }
        assertTrue(sawUpper);
    }

    @Property
    void rolledPieceLimitAlwaysWithinVillageSizeToPlusOne(
            @ForAll long seed,
            @ForAll @IntRange(min = 0, max = 100) int villageSize) {
        int rolled = VillageEngineersHouseHelper.rollPieceLimit(new Random(seed), villageSize);
        assertTrue(rolled == villageSize || rolled == villageSize + 1);
    }
}
