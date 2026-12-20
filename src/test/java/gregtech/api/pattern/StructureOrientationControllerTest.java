package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.MultiblockWorldData;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.StructureGuardTestSupport;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class StructureOrientationControllerTest {

    @Test
    void fromControllerAndMatchesRespectFacingAndFlipState() {
        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        try {
            StructureGuardTestSupport.TestController controller =
                    StructureGuardTestSupport.placeTwoBlockController(world, BlockPos.ORIGIN);
            StructureOrientation captured = StructureOrientation.fromController(controller);
            assertTrue(captured.matchesControllerForCheck(controller));
            assertTrue(captured.matchesControllerExactly(controller));
            StructureOrientation flipped = captured.withFlipped(!captured.isFlipped());
            assertSame(captured, captured.withFlipped(captured.isFlipped()));
            assertTrue(flipped.matchesControllerForCheck(controller));
            assertFalse(flipped.matchesControllerExactly(controller));
            assertFalse(StructureOrientation.of(captured.getFront(), EnumFacing.EAST,
                    captured.getUp(), captured.isFlipped(), captured.allowsFlip())
                    .matchesControllerForCheck(controller));
            assertFalse(StructureOrientation.of(captured.getFront(), captured.getStructureFront(),
                    EnumFacing.EAST, captured.isFlipped(), captured.allowsFlip())
                    .matchesControllerForCheck(controller));
            assertFalse(StructureOrientation.of(captured.getFront(), captured.getStructureFront(),
                    captured.getUp(), captured.isFlipped(), !captured.allowsFlip())
                    .matchesControllerForCheck(controller));
            controller.setFrontFacing(EnumFacing.EAST);
            assertFalse(captured.matchesControllerForCheck(controller));
            assertFalse(captured.matchesControllerExactly(controller));
        } finally {
            MultiblockWorldData.remove(world);
        }
    }

    @Test
    void equalsHashCodeAndToStringCoverAllFields() {
        StructureOrientation base = StructureOrientation.of(
                EnumFacing.NORTH, EnumFacing.NORTH, EnumFacing.UP, false, true);
        StructureOrientation same = StructureOrientation.of(
                EnumFacing.NORTH, EnumFacing.NORTH, EnumFacing.UP, false, true);
        assertEquals(base, base);
        assertEquals(base, same);
        assertEquals(base.hashCode(), same.hashCode());
        assertNotEquals(base, "not-orientation");
        assertNotEquals(base, null);
        assertNotEquals(base, StructureOrientation.of(
                EnumFacing.SOUTH, EnumFacing.NORTH, EnumFacing.UP, false, true));
        assertNotEquals(base, StructureOrientation.of(
                EnumFacing.NORTH, EnumFacing.SOUTH, EnumFacing.UP, false, true));
        assertNotEquals(base, StructureOrientation.of(
                EnumFacing.NORTH, EnumFacing.NORTH, EnumFacing.DOWN, false, true));
        assertNotEquals(base, StructureOrientation.of(
                EnumFacing.NORTH, EnumFacing.NORTH, EnumFacing.UP, true, true));
        assertNotEquals(base, StructureOrientation.of(
                EnumFacing.NORTH, EnumFacing.NORTH, EnumFacing.UP, false, false));
        assertEquals("front=north, structureFront=north, up=up, flipped=false, allowsFlip=true",
                base.toString());
    }
}
