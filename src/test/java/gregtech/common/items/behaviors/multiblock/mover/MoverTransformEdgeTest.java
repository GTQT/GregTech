package gregtech.common.items.behaviors.multiblock.mover;

import gregtech.common.ConfigHolder;
import gregtech.common.items.behaviors.multiblock.mover.MoverSessionManager.MoverFailure;
import gregtech.common.items.behaviors.multiblock.mover.MoverTransform.RotationStep;
import gregtech.testutil.FluidSyncTestFixtures;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MoverTransformEdgeTest {

    private int prevAirDistance;
    private int prevBaseCost;
    private int prevPerBlock;
    private int prevPerTile;
    private int prevPerQuarterTurn;

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @BeforeEach
    void saveConfig() {
        prevAirDistance = ConfigHolder.multiblockMover.airTargetDistance;
        prevBaseCost = ConfigHolder.multiblockMover.baseEnergyCost;
        prevPerBlock = ConfigHolder.multiblockMover.energyPerBlock;
        prevPerTile = ConfigHolder.multiblockMover.energyPerTileEntity;
        prevPerQuarterTurn = ConfigHolder.multiblockMover.rotationEnergyPerQuarterTurn;
    }

    @AfterEach
    void restoreState() {
        ConfigHolder.multiblockMover.airTargetDistance = prevAirDistance;
        ConfigHolder.multiblockMover.baseEnergyCost = prevBaseCost;
        ConfigHolder.multiblockMover.energyPerBlock = prevPerBlock;
        ConfigHolder.multiblockMover.energyPerTileEntity = prevPerTile;
        ConfigHolder.multiblockMover.rotationEnergyPerQuarterTurn = prevPerQuarterTurn;
        MoverSessionManager.INSTANCE.clearAll();
    }

    @Test
    void rotationStep_getDegreesMatchesQuarterTurns() {
        assertEquals(0, RotationStep.NONE.getDegrees());
        assertEquals(90, RotationStep.CLOCKWISE_90.getDegrees());
        assertEquals(180, RotationStep.CLOCKWISE_180.getDegrees());
        assertEquals(270, RotationStep.COUNTERCLOCKWISE_90.getDegrees());
        assertEquals(RotationStep.NONE, RotationStep.NONE.inverse());
        assertEquals(RotationStep.CLOCKWISE_180, RotationStep.CLOCKWISE_180.inverse());
        assertEquals(RotationStep.COUNTERCLOCKWISE_90, RotationStep.CLOCKWISE_90.inverse());
        assertEquals(RotationStep.CLOCKWISE_90, RotationStep.COUNTERCLOCKWISE_90.inverse());
        assertEquals(Rotation.CLOCKWISE_180, RotationStep.CLOCKWISE_180.getMinecraftRotation());
    }

    @Test
    void resolveTarget_usesBlockHitOffsetOrAirTargetDistance() {
        EntityPlayer player = FluidSyncTestFixtures.newPlayer(false);
        player.setPosition(10.0D, 64.0D, 20.0D);
        player.rotationYaw = 0.0F;
        player.rotationPitch = 0.0F;
        ConfigHolder.multiblockMover.airTargetDistance = 6;
        Vec3d eyes = player.getPositionEyes(1.0F);
        Vec3d look = player.getLook(1.0F);
        BlockPos airExpected = new BlockPos(eyes.add(look.scale(6.0D)));

        RayTraceResult blockHit = new RayTraceResult(Vec3d.ZERO, EnumFacing.UP, new BlockPos(3, 64, 5));
        assertEquals(new BlockPos(3, 65, 5), MoverTransform.resolveTarget(player, blockHit, 1.0F));
        assertEquals(airExpected, MoverTransform.resolveTarget(player, null, 1.0F));
        assertEquals(airExpected, MoverTransform.resolveTarget(player,
                new RayTraceResult(RayTraceResult.Type.MISS, Vec3d.ZERO, EnumFacing.UP, BlockPos.ORIGIN), 1.0F));
        assertEquals(airExpected, MoverTransform.resolveTarget(player,
                new RayTraceResult(RayTraceResult.Type.BLOCK, Vec3d.ZERO, null, BlockPos.ORIGIN), 1.0F));
        assertEquals(airExpected, MoverTransform.resolveTarget(player,
                new RayTraceResult(RayTraceResult.Type.BLOCK, Vec3d.ZERO, EnumFacing.UP, null), 1.0F));
    }

    @Test
    void calculateEnergyCostAndValidateSpan_coverConfigAndAllAxes() {
        ConfigHolder.multiblockMover.baseEnergyCost = 100;
        ConfigHolder.multiblockMover.energyPerBlock = 20;
        ConfigHolder.multiblockMover.energyPerTileEntity = 50;
        ConfigHolder.multiblockMover.rotationEnergyPerQuarterTurn = 300;
        assertEquals(700L, MoverTransform.calculateEnergyCost(10, 2, RotationStep.CLOCKWISE_90));
        assertEquals(10L, MoverTransform.calculateEnergyCost(0, 0, RotationStep.NONE, 10, 0, 5, 2));

        MoverFailure yFail = assertThrows(MoverFailure.class, () -> MoverTransform.validateSpan(
                Arrays.asList(BlockPos.ORIGIN, new BlockPos(0, 4, 0)), 4, 10));
        MoverFailure zFail = assertThrows(MoverFailure.class, () -> MoverTransform.validateSpan(
                Arrays.asList(BlockPos.ORIGIN, new BlockPos(0, 0, 4)), 4, 10));
        assertEquals("gregtech.multiblock_mover.error.too_large", yFail.getTranslationKey());
        assertEquals("gregtech.multiblock_mover.error.too_large", zFail.getTranslationKey());
    }

    @Test
    void relocateAndRotateMteNbt_skipMissingOptionalCompounds() {
        NBTTagCompound noMeta = new NBTTagCompound();
        MoverTransform.relocateMteNbt(noMeta, BlockPos.ORIGIN, new BlockPos(3, 4, 5));
        assertEquals(3, noMeta.getInteger("x"));
        assertFalse(noMeta.hasKey("MetaTileEntity"));
        MoverTransform.rotateMteNbt(noMeta, Rotation.CLOCKWISE_90);

        NBTTagCompound metaOnly = new NBTTagCompound();
        NBTTagCompound meta = new NBTTagCompound();
        meta.setInteger("FrontFacing", EnumFacing.NORTH.getIndex());
        NBTTagList covers = new NBTTagList();
        covers.appendTag(new NBTTagCompound());
        meta.setTag("Covers", covers);
        metaOnly.setTag("MetaTileEntity", meta);
        MoverTransform.relocateMteNbt(metaOnly, BlockPos.ORIGIN, new BlockPos(1, 2, 3));
        MoverTransform.rotateMteNbt(metaOnly, Rotation.NONE);
        assertEquals(EnumFacing.NORTH.getIndex(), meta.getInteger("FrontFacing"));
        MoverTransform.rotateMteNbt(metaOnly, Rotation.CLOCKWISE_90);
        assertEquals(EnumFacing.EAST.getIndex(), meta.getInteger("FrontFacing"));
    }

    @Test
    void rotateMteNbt_skipsPieceCentersWhenAnyOriginCoordIsMissing() {
        NBTTagCompound holder = new NBTTagCompound();
        NBTTagCompound meta = new NBTTagCompound();
        NBTTagCompound centers = new NBTTagCompound();
        long originalCenter = new BlockPos(2, 0, 3).toLong();
        centers.setLong("wing", originalCenter);
        NBTTagCompound formed = new NBTTagCompound();
        formed.setTag("PieceCenters", centers);
        meta.setTag("FormedMetadata", formed);
        holder.setTag("MetaTileEntity", meta);

        MoverTransform.rotateMteNbt(holder, Rotation.CLOCKWISE_90);
        assertEquals(originalCenter, centers.getLong("wing"));
        holder.setInteger("x", 0);
        MoverTransform.rotateMteNbt(holder, Rotation.CLOCKWISE_90);
        assertEquals(originalCenter, centers.getLong("wing"));
        holder.setInteger("y", 0);
        MoverTransform.rotateMteNbt(holder, Rotation.CLOCKWISE_90);
        assertEquals(originalCenter, centers.getLong("wing"));
    }

    @Test
    void rotateAndVerifyMteNbt_copiesNoneAndRejectsTypeChangingRoundTrip() throws MoverFailure {
        NBTTagCompound original = new NBTTagCompound();
        NBTTagCompound meta = new NBTTagCompound();
        meta.setInteger("FrontFacing", EnumFacing.NORTH.getIndex());
        meta.setInteger("UpwardsFacing", EnumFacing.NORTH.getIndex());
        original.setTag("MetaTileEntity", meta);

        NBTTagCompound copied = MoverTransform.rotateAndVerifyMteNbt(original, RotationStep.NONE);
        assertNotSame(original, copied);
        assertEquals(original, copied);

        MoverFailure fail = assertThrows(MoverFailure.class,
                () -> MoverTransform.rotateAndVerifyMteNbt(original, RotationStep.CLOCKWISE_90));
        assertEquals("gregtech.multiblock_mover.error.rotation_unsafe_state", fail.getTranslationKey());
    }
}
