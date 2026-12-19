package gregtech.common.items.behaviors.multiblock.mover;

import gregtech.api.capability.IElectricItem;
import gregtech.common.items.behaviors.multiblock.mover.MoverSessionManager.MoverFailure;
import gregtech.common.items.behaviors.multiblock.mover.MoverTransform.RotationStep;
import gregtech.common.items.behaviors.multiblock.mover.MultiblockSnapshot.BlockEntry;
import gregtech.common.items.behaviors.multiblock.mover.MultiblockSnapshot.PreviewBlock;

import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MultiblockSnapshotAndRelocatorTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @AfterEach
    void clearSessions() {
        MoverSessionManager.INSTANCE.clearAll();
    }

    @Test
    void snapshot_sortsEntriesCopiesMutablePosAndIsolatesTileNbt() {
        BlockPos.MutableBlockPos mutableCtrl = new BlockPos.MutableBlockPos(10, 64, 10);
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setInteger("v", 1);
        BlockEntry top = new BlockEntry(new BlockPos(0, 1, 0), Blocks.STONE.getDefaultState(), null, false);
        BlockEntry ctrl = new BlockEntry(BlockPos.ORIGIN, Blocks.IRON_BLOCK.getDefaultState(), nbt, true);
        nbt.setInteger("v", 99);

        MultiblockSnapshot snap = new MultiblockSnapshot(0, mutableCtrl, EnumFacing.NORTH, EnumFacing.UP, false,
                Arrays.asList(top, ctrl));
        mutableCtrl.setPos(0, 0, 0);

        assertEquals(new BlockPos(10, 64, 10), snap.getControllerPos());
        assertEquals(2, snap.getBlockCount());
        assertEquals(1, snap.getTileEntityCount());
        assertTrue(snap.getBlocks().get(0).isController());
        assertEquals(1, snap.getBlocks().get(0).getTileNbtCopy().getInteger("v"));
        assertTrue(snap.getSourcePositions().contains(new BlockPos(10, 65, 10)));
    }

    @Test
    void snapshot_rotateTransformsEntriesAndContentEqualsDetectsDifferences() throws MoverFailure {
        BlockEntry ctrl = new BlockEntry(BlockPos.ORIGIN, Blocks.IRON_BLOCK.getDefaultState(), null, true);
        BlockEntry wing = new BlockEntry(new BlockPos(2, 0, 0), Blocks.STONE.getDefaultState(), null, false);
        MultiblockSnapshot a = new MultiblockSnapshot(0, BlockPos.ORIGIN, EnumFacing.NORTH, EnumFacing.UP, false,
                Arrays.asList(ctrl, wing));
        MultiblockSnapshot b = new MultiblockSnapshot(0, BlockPos.ORIGIN, EnumFacing.NORTH, EnumFacing.UP, false,
                Arrays.asList(wing, ctrl));
        MultiblockSnapshot diffDim = new MultiblockSnapshot(-1, BlockPos.ORIGIN, EnumFacing.NORTH, EnumFacing.UP, false,
                Arrays.asList(ctrl, wing));

        assertTrue(a.contentEquals(b));
        assertFalse(a.contentEquals(diffDim));
        assertFalse(a.contentEquals(null));

        List<BlockEntry> rotated = a.rotate(RotationStep.CLOCKWISE_90);
        assertEquals(new BlockPos(0, 0, 2), rotated.get(1).getRelativePos());
        assertEquals(new BlockPos(2, 0, 0), rotated.get(1).getSourceRelativePos());
        assertEquals(a.getBlocks(), a.rotate(RotationStep.NONE));
    }

    @Test
    void previewBlock_readsMetaIdFacingAndPaintingColor() {
        NBTTagCompound meta = new NBTTagCompound();
        meta.setInteger("FrontFacing", EnumFacing.EAST.getIndex());
        meta.setInteger("PaintingColor", 0xAABBCC);
        NBTTagCompound holder = new NBTTagCompound();
        holder.setString("MetaId", "gregtech:test_mte");
        holder.setTag("MetaTileEntity", meta);
        BlockEntry entry = new BlockEntry(new BlockPos(1, 2, 3), Blocks.STONE.getDefaultState(), holder, true);

        PreviewBlock preview = PreviewBlock.fromEntry(entry);
        assertEquals(new BlockPos(1, 2, 3), preview.getRelativePos());
        assertTrue(preview.isController());
        assertEquals(new ResourceLocation("gregtech", "test_mte"), preview.getMetaTileEntityId());
        assertEquals(EnumFacing.EAST.getIndex(), preview.getFrontFacing());
        assertEquals(0xAABBCC, preview.getPaintingColor());
        assertEquals(Blocks.STONE, preview.getBlockState().getBlock());
    }

    @Test
    void relocator_buildDestinationsOffsetsByTargetController() {
        BlockEntry e = new BlockEntry(new BlockPos(2, -1, 3), Blocks.STONE.getDefaultState(), null, false);
        Map<BlockPos, BlockEntry> dest = MultiblockRelocator.buildDestinations(
                Collections.singletonList(e), new BlockPos(10, 64, -5));
        assertEquals(1, dest.size());
        assertTrue(dest.containsKey(new BlockPos(12, 63, -2)));
        assertNotEquals(null, assertThrows(MoverFailure.class,
                () -> MoverTransform.validateSpan(Collections.emptyList(), 5, 5)));
    }

    @Test
    void relocator_consumeElectricItemRollsBackPartialDischarge() {
        assertTrue(MultiblockRelocator.consumeElectricItem(null, 0L));
        assertFalse(MultiblockRelocator.consumeElectricItem(null, 100L));

        IElectricItem partial = Mockito.mock(IElectricItem.class);
        Mockito.when(partial.canUse(100L)).thenReturn(true);
        Mockito.when(partial.discharge(100L, Integer.MAX_VALUE, true, false, false)).thenReturn(40L);
        assertFalse(MultiblockRelocator.consumeElectricItem(partial, 100L));
        Mockito.verify(partial).charge(40L, Integer.MAX_VALUE, true, false);

        IElectricItem exact = Mockito.mock(IElectricItem.class);
        Mockito.when(exact.canUse(100L)).thenReturn(true);
        Mockito.when(exact.discharge(100L, Integer.MAX_VALUE, true, false, false)).thenReturn(100L);
        assertTrue(MultiblockRelocator.consumeElectricItem(exact, 100L));
    }

    @Test
    void sessionManager_hasBindingAndClearBindingHandleNullAndEmpty() {
        assertFalse(MoverSessionManager.hasBinding(null));
        assertFalse(MoverSessionManager.hasBinding(ItemStack.EMPTY));
        assertFalse(MoverSessionManager.clearBindingTag(null));
        assertNull(MoverSessionManager.readBoundSessionId(null));

        ItemStack stack = new ItemStack(Items.STICK);
        NBTTagCompound root = new NBTTagCompound();
        MoverSessionManager.writeBindingTag(root, UUID.randomUUID(), 0, BlockPos.ORIGIN);
        stack.setTagCompound(root);
        assertTrue(MoverSessionManager.hasBinding(stack));
        assertTrue(MoverSessionManager.clearBindingTag(root));
    }
}
