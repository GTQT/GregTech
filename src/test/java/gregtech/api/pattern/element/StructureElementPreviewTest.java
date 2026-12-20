package gregtech.api.pattern.element;

import gregtech.api.util.BlockInfo;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.QueuedUnloadTestWorld;
import gregtech.testutil.StructureGuardTestSupport;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class StructureElementPreviewTest {

    @Test
    void ofAndBuilderCloneBlockInfoArraysAndHandleEmpty() {
        BlockInfo stone = new BlockInfo(Blocks.STONE.getDefaultState());
        BlockInfo[] raw = new BlockInfo[]{stone};
        StructureElementPreview preview = StructureElementPreview.of(raw);
        raw[0] = null;

        assertEquals(1, preview.getCommon().size());
        BlockInfo[] fetched = preview.getCommon().get(0).getCandidates();
        assertEquals(Blocks.STONE.getDefaultState(), fetched[0].getBlockState());
        fetched[0] = null;
        assertEquals(Blocks.STONE.getDefaultState(), preview.getCommon().get(0).getCandidates()[0].getBlockState());
        assertTrue(StructureElementPreview.empty().isEmpty());
        assertEquals(0, StructureElementPreview.CandidateGroup.of((BlockInfo[]) null).getCandidates().length);
    }

    @Test
    void itemCandidatesGuardNullStreamAndAirBlocks() {
        StructureElementPreview.CandidateGroup nullStream = StructureElementPreview.CandidateGroup.builder(
                        () -> new BlockInfo[]{new BlockInfo(Blocks.STONE.getDefaultState())})
                .itemCandidates(() -> null)
                .build();
        assertEquals(0L, nullStream.getItemCandidates().count());

        StructureElementPreview.CandidateGroup airGroup = StructureElementPreview.CandidateGroup.of(
                new BlockInfo[]{new BlockInfo(Blocks.AIR.getDefaultState()), null});
        List<ItemStack> stacks = airGroup.getItemCandidates().collect(Collectors.toList());
        assertEquals(2, stacks.size());
        assertTrue(stacks.get(0).isEmpty());
        assertTrue(stacks.get(1).isEmpty());
    }

    @Test
    void itemStackFromUsesMetaTileEntityStackFormOrBlockDamageDropped() {
        BlockInfo stone = new BlockInfo(Blocks.STONE.getDefaultState());
        StructureElementPreview.CandidateGroup stoneGroup = StructureElementPreview.CandidateGroup.of(
                new BlockInfo[]{stone});
        ItemStack stoneStack = stoneGroup.getItemCandidates().findFirst().orElse(ItemStack.EMPTY);
        assertEquals(Item.getItemFromBlock(Blocks.STONE), stoneStack.getItem());

        QueuedUnloadTestWorld.TestHolder holder = new QueuedUnloadTestWorld.TestHolder();
        StructureGuardTestSupport.TestAbilityPart part = new StructureGuardTestSupport.TestAbilityPart();
        holder.replace(part);
        ItemStack mteStack = part.getStackForm();
        StructureElementPreview.CandidateGroup mteGroup = StructureElementPreview.CandidateGroup.of(
                new BlockInfo[]{new BlockInfo(Blocks.FURNACE.getDefaultState(), holder)});
        assertEquals(mteStack.getItem(), mteGroup.getItemCandidates().findFirst().orElse(ItemStack.EMPTY).getItem());
    }

    @Test
    void limitedBuilderStoresCountsAndHandlesNullTooltipSupplierResult() {
        StructureElementPreview preview = StructureElementPreview.builder()
                .limited(() -> new BlockInfo[]{new BlockInfo(Blocks.STONE.getDefaultState())}, 1, 3, 0, 2, 2)
                .common(StructureElementPreview.CandidateGroup.builder(
                        () -> new BlockInfo[0]).tooltip(() -> null).build())
                .build();
        StructureElementPreview.CandidateGroup limited = preview.getLimited().get(0);
        assertEquals(1, limited.getMinGlobalCount());
        assertEquals(3, limited.getMaxGlobalCount());
        assertEquals(0, limited.getMinLayerCount());
        assertEquals(2, limited.getMaxLayerCount());
        assertEquals(2, limited.getPreviewCount());
        assertNull(limited.getDefaultCandidate());
        assertEquals(Collections.emptyList(), preview.getCommon().get(0).getTooltip());
        assertEquals(0L, StructureElementPreview.CandidateGroup.builder(() -> null)
                .itemCandidates(() -> Stream.empty()).build().getItemCandidates().count());
    }

    @Test
    void builderCommonArrayIsEmptyAndNullStatesAndEmptyHolderReturnEmpty() {
        BlockInfo[] raw = new BlockInfo[]{new BlockInfo(Blocks.STONE.getDefaultState())};
        StructureElementPreview p = StructureElementPreview.builder().common(raw).build();
        raw[0] = null;
        assertEquals(Blocks.STONE.getDefaultState(), p.getCommon().get(0).getCandidates()[0].getBlockState());
        assertFalse(p.isEmpty());
        assertEquals(0, StructureElementPreview.builder().common((BlockInfo[]) null).build()
                .getCommon().get(0).getCandidates().length);
        assertFalse(StructureElementPreview.builder()
                .limited(() -> new BlockInfo[0], 1, 1, -1, -1, -1).build().isEmpty());

        IBlockState nullBlockState = Mockito.mock(IBlockState.class);
        when(nullBlockState.getBlock()).thenReturn(null);
        QueuedUnloadTestWorld.TestHolder emptyHolder = new QueuedUnloadTestWorld.TestHolder();
        StructureElementPreview.CandidateGroup edgeGroup = StructureElementPreview.CandidateGroup.of(() -> new BlockInfo[]{
                new BlockInfo(nullBlockState),
                new BlockInfo(Blocks.FURNACE.getDefaultState(), emptyHolder),
                new BlockInfo(Blocks.WATER.getDefaultState())
        });
        List<ItemStack> stacks = edgeGroup.getItemCandidates().collect(Collectors.toList());
        assertEquals(3, stacks.size());
        assertTrue(stacks.get(0).isEmpty());
        assertEquals(Item.getItemFromBlock(Blocks.FURNACE), stacks.get(1).getItem());
        assertTrue(stacks.get(2).isEmpty());
        assertEquals(0L, StructureElementPreview.CandidateGroup.of(() -> null).getItemCandidates().count());
    }
}
