package gregtech.common.items.behaviors.multiblock.mover;

import gregtech.common.items.behaviors.multiblock.mover.MoverSessionManager.MoverFailure;
import gregtech.common.items.behaviors.multiblock.mover.MoverTransform.RotationStep;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.util.Constants;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MoverTransformTest {

    @Test
    void worldHeightIncludesTheFloorAndExcludesTheCeiling() {
        assertFalse(MoverTransform.isWithinWorldHeight(-65, -64, 320));
        assertTrue(MoverTransform.isWithinWorldHeight(-64, -64, 320));
        assertTrue(MoverTransform.isWithinWorldHeight(319, -64, 320));
        assertFalse(MoverTransform.isWithinWorldHeight(320, -64, 320));
        assertFalse(MoverTransform.isWithinWorldHeight(-1, 0, 256));
        assertTrue(MoverTransform.isWithinWorldHeight(0, 0, 256));
        assertTrue(MoverTransform.isWithinWorldHeight(255, 0, 256));
        assertFalse(MoverTransform.isWithinWorldHeight(256, 0, 256));
        assertFalse(MoverTransform.isWithinWorldHeight(-1, 128));
        assertTrue(MoverTransform.isWithinWorldHeight(127, 128));
        assertFalse(MoverTransform.isWithinWorldHeight(128, 128));
    }

    @Test
    void rotationStep_cyclesWrapsAndInversesAcrossQuarterTurns() {
        assertEquals(RotationStep.CLOCKWISE_90, RotationStep.NONE.step(1));
        assertEquals(RotationStep.COUNTERCLOCKWISE_90, RotationStep.NONE.step(-1));
        assertEquals(RotationStep.COUNTERCLOCKWISE_90, RotationStep.byQuarterTurns(-1));
        assertEquals(RotationStep.CLOCKWISE_90, RotationStep.byQuarterTurns(5));

        assertEquals(0, RotationStep.NONE.getChargedQuarterTurns());
        assertEquals(1, RotationStep.CLOCKWISE_90.getChargedQuarterTurns());
        assertEquals(2, RotationStep.CLOCKWISE_180.getChargedQuarterTurns());
        assertEquals(1, RotationStep.COUNTERCLOCKWISE_90.getChargedQuarterTurns());

        for (RotationStep step : RotationStep.values()) {
            assertEquals(RotationStep.NONE, RotationStep.byQuarterTurns(
                    step.getQuarterTurns() + step.inverse().getQuarterTurns()));
        }
    }

    @Test
    void rotateOffset_transformsAndRoundTripsAsymmetricCoordinates() {
        BlockPos original = new BlockPos(3, -7, 5);
        assertEquals(new BlockPos(-5, -7, 3), RotationStep.CLOCKWISE_90.rotateOffset(original));
        assertEquals(new BlockPos(-3, -7, -5), RotationStep.CLOCKWISE_180.rotateOffset(original));
        assertEquals(new BlockPos(5, -7, -3), RotationStep.COUNTERCLOCKWISE_90.rotateOffset(original));

        for (RotationStep step : RotationStep.values()) {
            BlockPos rotated = step.rotateOffset(original);
            assertEquals(original, step.inverseOffset(rotated));
        }
    }

    @Test
    void relocateMteNbt_translatesCoordinatesAndFormedPieceCenters() {
        BlockPos source = new BlockPos(10, 64, -5);
        BlockPos destination = new BlockPos(30, 70, 5);
        NBTTagCompound tag = createMteHolderTag(source, EnumFacing.NORTH, EnumFacing.NORTH,
                new BlockPos(12, 65, -2), EnumFacing.EAST);

        MoverTransform.relocateMteNbt(tag, source, destination);

        assertEquals(30, tag.getInteger("x"));
        assertEquals(70, tag.getInteger("y"));
        assertEquals(5, tag.getInteger("z"));
        NBTTagCompound centers = tag.getCompoundTag("MetaTileEntity")
                .getCompoundTag("FormedMetadata").getCompoundTag("PieceCenters");
        assertEquals(new BlockPos(32, 71, 8), BlockPos.fromLong(centers.getLong("wing")));
    }

    @Test
    void rotateAndVerifyMteNbt_horizontalControllerRoundTripsAllRotations() throws MoverFailure {
        BlockPos origin = new BlockPos(10, 64, 20);
        NBTTagCompound original = createMteHolderTag(origin, EnumFacing.NORTH, EnumFacing.NORTH,
                new BlockPos(13, 66, 22), EnumFacing.EAST);

        NBTTagCompound cw90 = MoverTransform.rotateAndVerifyMteNbt(original, RotationStep.CLOCKWISE_90);
        NBTTagCompound meta = cw90.getCompoundTag("MetaTileEntity");
        assertEquals(EnumFacing.EAST.getIndex(), meta.getInteger("FrontFacing"));
        assertEquals(EnumFacing.SOUTH.getIndex(),
                meta.getTagList("Covers", Constants.NBT.TAG_COMPOUND).getCompoundTagAt(0).getByte("Side"));
        BlockPos rotatedCenter = BlockPos.fromLong(
                meta.getCompoundTag("FormedMetadata").getCompoundTag("PieceCenters").getLong("wing"));
        assertEquals(new BlockPos(8, 66, 23), rotatedCenter);

        for (RotationStep step : RotationStep.values()) {
            NBTTagCompound rotated = MoverTransform.rotateAndVerifyMteNbt(original, step);
            assertEquals(original, MoverTransform.rotateAndVerifyMteNbt(rotated, step.inverse()));
        }
    }

    @Test
    void rotateAndVerifyMteNbt_verticalControllerRotatesUpwardsDirectly() throws MoverFailure {
        NBTTagCompound original = createMteHolderTag(BlockPos.ORIGIN, EnumFacing.UP, EnumFacing.NORTH,
                new BlockPos(1, 0, 2), EnumFacing.WEST);

        NBTTagCompound cw90 = MoverTransform.rotateAndVerifyMteNbt(original, RotationStep.CLOCKWISE_90);
        NBTTagCompound meta = cw90.getCompoundTag("MetaTileEntity");
        assertEquals(EnumFacing.UP.getIndex(), meta.getInteger("FrontFacing"));
        assertEquals(EnumFacing.EAST.getIndex(), meta.getByte("UpwardsFacing"));
        assertEquals(EnumFacing.NORTH.getIndex(),
                meta.getTagList("Covers", Constants.NBT.TAG_COMPOUND).getCompoundTagAt(0).getByte("Side"));
    }

    @Test
    void calculateEnergyCost_isSymmetricForQuarterTurnsAndClampsNegatives() {
        long baseNone = MoverTransform.calculateEnergyCost(10, 2, RotationStep.NONE, 1000, 100, 500, 2500);
        long cw90 = MoverTransform.calculateEnergyCost(10, 2, RotationStep.CLOCKWISE_90, 1000, 100, 500, 2500);
        long cw180 = MoverTransform.calculateEnergyCost(10, 2, RotationStep.CLOCKWISE_180, 1000, 100, 500, 2500);
        long ccw90 = MoverTransform.calculateEnergyCost(10, 2, RotationStep.COUNTERCLOCKWISE_90, 1000, 100, 500, 2500);

        assertEquals(3000L, baseNone);
        assertEquals(5500L, cw90);
        assertEquals(8000L, cw180);
        assertEquals(cw90, ccw90);
        assertEquals(0L, MoverTransform.calculateEnergyCost(-5, -2, RotationStep.CLOCKWISE_180, -1, -2, -3, -4));
    }

    @Test
    void validateSpan_enforcesEmptyCountAndAxisBounds() throws MoverFailure {
        List<BlockPos> valid = Arrays.asList(new BlockPos(0, 0, 0), new BlockPos(3, 0, 0));
        MoverTransform.validateSpan(valid, 4, 2);

        MoverFailure empty = assertThrows(MoverFailure.class,
                () -> MoverTransform.validateSpan(Collections.emptyList(), 4, 4));
        assertEquals("gregtech.multiblock_mover.error.empty_pattern", empty.getTranslationKey());

        MoverFailure tooMany = assertThrows(MoverFailure.class,
                () -> MoverTransform.validateSpan(valid, 4, 1));
        assertEquals("gregtech.multiblock_mover.error.too_large", tooMany.getTranslationKey());

        MoverFailure tooWide = assertThrows(MoverFailure.class,
                () -> MoverTransform.validateSpan(valid, 3, 10));
        assertEquals("gregtech.multiblock_mover.error.too_large", tooWide.getTranslationKey());
    }

    @Test
    void isFluidSensitivePosition_matchesSelfAndSixOrthogonalNeighborsOnly() {
        BlockPos fluid = new BlockPos(4, 10, 8);
        Set<BlockPos> fluids = Collections.singleton(fluid);

        assertTrue(MoverTransform.isFluidSensitivePosition(fluid, fluids));
        for (EnumFacing side : EnumFacing.VALUES) {
            assertTrue(MoverTransform.isFluidSensitivePosition(fluid.offset(side), fluids));
        }
        assertFalse(MoverTransform.isFluidSensitivePosition(fluid.add(1, 1, 0), fluids));
        assertFalse(MoverTransform.isFluidSensitivePosition(fluid.add(2, 0, 0), fluids));
    }

    private static NBTTagCompound createMteHolderTag(BlockPos origin, EnumFacing front, EnumFacing upwards,
                                                     BlockPos pieceCenter, EnumFacing coverSide) {
        NBTTagCompound holder = new NBTTagCompound();
        holder.setInteger("x", origin.getX());
        holder.setInteger("y", origin.getY());
        holder.setInteger("z", origin.getZ());

        NBTTagCompound meta = new NBTTagCompound();
        meta.setInteger("FrontFacing", front.getIndex());
        meta.setByte("UpwardsFacing", (byte) upwards.getIndex());

        NBTTagCompound centers = new NBTTagCompound();
        centers.setLong("wing", pieceCenter.toLong());
        NBTTagCompound formedMetadata = new NBTTagCompound();
        formedMetadata.setTag("PieceCenters", centers);
        meta.setTag("FormedMetadata", formedMetadata);

        NBTTagList covers = new NBTTagList();
        NBTTagCompound cover = new NBTTagCompound();
        cover.setByte("Side", (byte) coverSide.getIndex());
        covers.appendTag(cover);
        meta.setTag("Covers", covers);

        holder.setTag("MetaTileEntity", meta);
        return holder;
    }
}
