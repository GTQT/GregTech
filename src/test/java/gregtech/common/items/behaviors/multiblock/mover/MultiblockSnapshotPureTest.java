package gregtech.common.items.behaviors.multiblock.mover;

import gregtech.common.items.behaviors.multiblock.mover.MoverSessionManager.MoverFailure;
import gregtech.common.items.behaviors.multiblock.mover.MoverTransform.RotationStep;
import gregtech.common.items.behaviors.multiblock.mover.MultiblockSnapshot.BlockEntry;
import gregtech.common.items.behaviors.multiblock.mover.MultiblockSnapshot.PreviewBlock;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MultiblockSnapshotPureTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @AfterEach
    void clearSessions() {
        MoverSessionManager.INSTANCE.clearAll();
    }

    @Test
    void snapshot_getDimensionAndContentEqualsDetectEveryFieldDifference() {
        BlockEntry stone = new BlockEntry(BlockPos.ORIGIN, Blocks.STONE.getDefaultState(), null, true);
        BlockEntry iron = new BlockEntry(BlockPos.ORIGIN, Blocks.IRON_BLOCK.getDefaultState(), null, true);
        BlockEntry extra = new BlockEntry(new BlockPos(1, 0, 0), Blocks.STONE.getDefaultState(), null, false);
        MultiblockSnapshot base = new MultiblockSnapshot(-1, BlockPos.ORIGIN, EnumFacing.NORTH, EnumFacing.UP, false,
                Collections.singletonList(stone));

        assertEquals(-1, base.getDimension());
        assertFalse(base.contentEquals(new MultiblockSnapshot(-1, new BlockPos(1, 0, 0),
                EnumFacing.NORTH, EnumFacing.UP, false, Collections.singletonList(stone))));
        assertFalse(base.contentEquals(new MultiblockSnapshot(-1, BlockPos.ORIGIN,
                EnumFacing.SOUTH, EnumFacing.UP, false, Collections.singletonList(stone))));
        assertFalse(base.contentEquals(new MultiblockSnapshot(-1, BlockPos.ORIGIN,
                EnumFacing.NORTH, EnumFacing.NORTH, false, Collections.singletonList(stone))));
        assertFalse(base.contentEquals(new MultiblockSnapshot(-1, BlockPos.ORIGIN,
                EnumFacing.NORTH, EnumFacing.UP, true, Collections.singletonList(stone))));
        assertFalse(base.contentEquals(new MultiblockSnapshot(-1, BlockPos.ORIGIN,
                EnumFacing.NORTH, EnumFacing.UP, false, Arrays.asList(stone, extra))));
        assertFalse(base.contentEquals(new MultiblockSnapshot(-1, BlockPos.ORIGIN,
                EnumFacing.NORTH, EnumFacing.UP, false, Collections.singletonList(iron))));
    }

    @Test
    void snapshot_rotateTransformsTileNbtAndRejectsCollisions() throws MoverFailure {
        NBTTagCompound meta = new NBTTagCompound();
        meta.setInteger("FrontFacing", EnumFacing.NORTH.getIndex());
        NBTTagCompound holder = new NBTTagCompound();
        holder.setTag("MetaTileEntity", meta);
        BlockEntry ctrl = new BlockEntry(BlockPos.ORIGIN, Blocks.IRON_BLOCK.getDefaultState(), holder, true);
        MultiblockSnapshot single = new MultiblockSnapshot(0, BlockPos.ORIGIN, EnumFacing.NORTH, EnumFacing.UP, false,
                Collections.singletonList(ctrl));

        List<BlockEntry> rotated = single.rotate(RotationStep.CLOCKWISE_90);
        assertEquals(EnumFacing.EAST.getIndex(),
                rotated.get(0).getTileNbtCopy().getCompoundTag("MetaTileEntity").getInteger("FrontFacing"));

        MultiblockSnapshot colliding = new MultiblockSnapshot(0, BlockPos.ORIGIN, EnumFacing.NORTH, EnumFacing.UP,
                false, Arrays.asList(ctrl, new BlockEntry(BlockPos.ORIGIN, Blocks.STONE.getDefaultState(), null, false)));
        MoverFailure fail = assertThrows(MoverFailure.class, () -> colliding.rotate(RotationStep.CLOCKWISE_90));
        assertEquals("gregtech.multiblock_mover.error.rotation_collision", fail.getTranslationKey());
    }

    @Test
    void blockEntry_exposesStateDefensiveCopyAndContentEquals() {
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setInteger("k", 5);
        BlockEntry base = new BlockEntry(BlockPos.ORIGIN, new BlockPos(1, 0, 0),
                Blocks.IRON_BLOCK.getDefaultState(), nbt, true);
        NBTTagCompound copy = base.getTileNbtCopy();
        assertNotSame(nbt, copy);
        copy.setInteger("k", 99);
        assertEquals(5, base.getTileNbtCopy().getInteger("k"));
        assertEquals(Blocks.IRON_BLOCK.getDefaultState(), base.getState());
        assertNull(new BlockEntry(BlockPos.ORIGIN, Blocks.STONE.getDefaultState(), null, false).getTileNbtCopy());

        assertTrue(base.contentEquals(new BlockEntry(BlockPos.ORIGIN, new BlockPos(1, 0, 0),
                Blocks.IRON_BLOCK.getDefaultState(), nbt, true)));
        assertFalse(base.contentEquals(null));
        assertFalse(base.contentEquals(new BlockEntry(new BlockPos(2, 0, 0), new BlockPos(1, 0, 0),
                Blocks.IRON_BLOCK.getDefaultState(), nbt, true)));
        assertFalse(base.contentEquals(new BlockEntry(BlockPos.ORIGIN, new BlockPos(2, 0, 0),
                Blocks.IRON_BLOCK.getDefaultState(), nbt, true)));
        assertFalse(base.contentEquals(new BlockEntry(BlockPos.ORIGIN, new BlockPos(1, 0, 0),
                Blocks.STONE.getDefaultState(), nbt, true)));
        assertFalse(base.contentEquals(new BlockEntry(BlockPos.ORIGIN, new BlockPos(1, 0, 0),
                Blocks.IRON_BLOCK.getDefaultState(), null, true)));
        assertFalse(base.contentEquals(new BlockEntry(BlockPos.ORIGIN, new BlockPos(1, 0, 0),
                Blocks.IRON_BLOCK.getDefaultState(), nbt, false)));
    }

    @Test
    void toPreviewBlocks_coversEmptyMissingIdEmptyIdAndDefaultPaintingColor() {
        assertTrue(MultiblockSnapshot.toPreviewBlocks(Collections.emptyList()).isEmpty());
        NBTTagCompound emptyId = new NBTTagCompound();
        emptyId.setString("MetaId", "");
        NBTTagCompound noColor = new NBTTagCompound();
        noColor.setString("MetaId", "gregtech:mte");
        NBTTagCompound meta = new NBTTagCompound();
        meta.setInteger("FrontFacing", EnumFacing.SOUTH.getIndex());
        noColor.setTag("MetaTileEntity", meta);

        List<PreviewBlock> previews = MultiblockSnapshot.toPreviewBlocks(Arrays.asList(
                new BlockEntry(BlockPos.ORIGIN, Blocks.STONE.getDefaultState(), null, false),
                new BlockEntry(BlockPos.ORIGIN, Blocks.STONE.getDefaultState(), new NBTTagCompound(), false),
                new BlockEntry(BlockPos.ORIGIN, Blocks.STONE.getDefaultState(), emptyId, false),
                new BlockEntry(BlockPos.ORIGIN, Blocks.STONE.getDefaultState(), noColor, true)));

        assertEquals(4, previews.size());
        assertNull(previews.get(0).getMetaTileEntityId());
        assertNull(previews.get(1).getMetaTileEntityId());
        assertNull(previews.get(2).getMetaTileEntityId());
        assertEquals(new ResourceLocation("gregtech", "mte"), previews.get(3).getMetaTileEntityId());
        assertEquals(EnumFacing.SOUTH.getIndex(), previews.get(3).getFrontFacing());
        assertEquals(-1, previews.get(3).getPaintingColor());
        assertEquals(Block.getStateId(Blocks.STONE.getDefaultState()), previews.get(3).getBlockStateId());
    }
}
