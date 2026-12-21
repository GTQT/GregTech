package gregtech.common.blocks;

import gregtech.api.items.toolitem.ToolClasses;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MaterialBlockHelperTest {

    @Test
    void materialMetaIndexGuardsNegativeAndOutOfRangeValues() {
        assertEquals(0, MaterialBlockHelper.resolveMaterialMetaIndex(Integer.MIN_VALUE, 16));
        assertEquals(0, MaterialBlockHelper.resolveMaterialMetaIndex(-1, 16));
        assertEquals(0, MaterialBlockHelper.resolveMaterialMetaIndex(0, 16));
        assertEquals(7, MaterialBlockHelper.resolveMaterialMetaIndex(7, 16));
        assertEquals(15, MaterialBlockHelper.resolveMaterialMetaIndex(15, 16));
        assertEquals(0, MaterialBlockHelper.resolveMaterialMetaIndex(16, 16));
        assertEquals(0, MaterialBlockHelper.resolveMaterialMetaIndex(99, 16));
    }

    @Test
    void flammabilityAndFireSpreadReturnWoodConstantsWhenFlammable() {
        assertEquals(20, MaterialBlockHelper.resolveFlammability(true, 0));
        assertEquals(20, MaterialBlockHelper.resolveFlammability(true, 7));
        assertEquals(0, MaterialBlockHelper.resolveFlammability(false, 0));
        assertEquals(7, MaterialBlockHelper.resolveFlammability(false, 7));

        assertEquals(5, MaterialBlockHelper.resolveFireSpreadSpeed(true, 0));
        assertEquals(5, MaterialBlockHelper.resolveFireSpreadSpeed(true, 11));
        assertEquals(0, MaterialBlockHelper.resolveFireSpreadSpeed(false, 0));
        assertEquals(11, MaterialBlockHelper.resolveFireSpreadSpeed(false, 11));
    }

    @Test
    void compressedMaterialKindPrioritizesGemOverIngotOverDustOverFallback() {
        assertEquals(MaterialBlockHelper.COMPRESSED_KIND_ROCK,
                MaterialBlockHelper.classifyCompressedMaterialKind(true, true, true));
        assertEquals(MaterialBlockHelper.COMPRESSED_KIND_ROCK,
                MaterialBlockHelper.classifyCompressedMaterialKind(true, false, true));
        assertEquals(MaterialBlockHelper.COMPRESSED_KIND_ROCK,
                MaterialBlockHelper.classifyCompressedMaterialKind(true, false, false));
        assertEquals(MaterialBlockHelper.COMPRESSED_KIND_METAL,
                MaterialBlockHelper.classifyCompressedMaterialKind(false, true, true));
        assertEquals(MaterialBlockHelper.COMPRESSED_KIND_METAL,
                MaterialBlockHelper.classifyCompressedMaterialKind(false, true, false));
        assertEquals(MaterialBlockHelper.COMPRESSED_KIND_SAND,
                MaterialBlockHelper.classifyCompressedMaterialKind(false, false, true));
        assertEquals(MaterialBlockHelper.COMPRESSED_KIND_ROCK,
                MaterialBlockHelper.classifyCompressedMaterialKind(false, false, false));
    }

    @Test
    void compressedHarvestToolAndLevelRespectSolidAndDustProperties() {
        assertEquals(ToolClasses.PICKAXE, MaterialBlockHelper.resolveCompressedHarvestTool(true, true));
        assertEquals(ToolClasses.PICKAXE, MaterialBlockHelper.resolveCompressedHarvestTool(true, false));
        assertEquals(ToolClasses.SHOVEL, MaterialBlockHelper.resolveCompressedHarvestTool(false, true));
        assertEquals(ToolClasses.PICKAXE, MaterialBlockHelper.resolveCompressedHarvestTool(false, false));

        assertEquals(3, MaterialBlockHelper.resolveCompressedHarvestLevel(true, 3));
        assertEquals(0, MaterialBlockHelper.resolveCompressedHarvestLevel(true, 0));
        assertEquals(0, MaterialBlockHelper.resolveCompressedHarvestLevel(false, 3));
        assertEquals(0, MaterialBlockHelper.resolveCompressedHarvestLevel(false, 1));
    }

    @Test
    void woodOrMetalHarvestToolAndDebugIdFormattingProduceExpectedLabels() {
        assertEquals(ToolClasses.AXE, MaterialBlockHelper.resolveWoodOrMetalHarvestTool(true));
        assertEquals(ToolClasses.WRENCH, MaterialBlockHelper.resolveWoodOrMetalHarvestTool(false));

        assertEquals("MetaItem Id: blockIron", MaterialBlockHelper.formatDebugMetaItemId("block", "Iron"));
        assertEquals("MetaItem Id: frameSteel", MaterialBlockHelper.formatDebugMetaItemId("frame", "Steel"));
        assertEquals("MetaItem Id: sheetCopper", MaterialBlockHelper.formatDebugMetaItemId("sheet", "Copper"));
        assertEquals("MetaItem Id: block", MaterialBlockHelper.formatDebugMetaItemId("block", ""));
    }
}
