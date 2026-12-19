package gregtech.api.worldgen.config;

import gregtech.api.GregTechAPI;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.unification.ore.StoneType;
import gregtech.api.unification.ore.StoneTypes;
import gregtech.api.util.WorldBlockPredicate;
import gregtech.api.worldgen.config.FillerConfigUtils.BlockStateMatcherEntry;
import gregtech.api.worldgen.config.FillerConfigUtils.OreFilterEntry;
import gregtech.api.worldgen.config.FillerConfigUtils.WeightRandomMatcherEntry;
import gregtech.api.worldgen.filler.FillerEntry;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FillerConfigUtilsTest {

    private static IModuleManager prevModuleManager;
    private static Field namedModsField;
    private static Object prevNamedMods;
    private static MarkerMaterialRegistry prevMarker;
    private static Material[] prevMaterials;

    @BeforeAll
    static void initStoneTypes() throws IllegalAccessException {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        namedModsField = ReflectionHelper.findField(Loader.class, "namedMods");
        prevNamedMods = namedModsField.get(Loader.instance());
        if (prevNamedMods == null) namedModsField.set(Loader.instance(), Collections.emptyMap());
        prevMarker = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevMaterials = new Material[] {
                Materials.Stone, Materials.Netherrack, Materials.Endstone, Materials.SiliconDioxide,
                Materials.Granite, Materials.Diorite, Materials.Andesite, Materials.GraniteBlack,
                Materials.GraniteRed, Materials.Marble, Materials.Basalt
        };
        Material dust = mock(Material.class);
        when(dust.hasProperty(PropertyKey.DUST)).thenReturn(true);
        if (Materials.Stone == null) Materials.Stone = dust; if (Materials.Netherrack == null) Materials.Netherrack = dust;
        if (Materials.Endstone == null) Materials.Endstone = dust; if (Materials.SiliconDioxide == null) Materials.SiliconDioxide = dust;
        if (Materials.Granite == null) Materials.Granite = dust; if (Materials.Diorite == null) Materials.Diorite = dust;
        if (Materials.Andesite == null) Materials.Andesite = dust; if (Materials.GraniteBlack == null) Materials.GraniteBlack = dust;
        if (Materials.GraniteRed == null) Materials.GraniteRed = dust; if (Materials.Marble == null) Materials.Marble = dust;
        if (Materials.Basalt == null) Materials.Basalt = dust;
        StoneType.init();
    }

    @AfterAll
    static void restoreMaterials() throws IllegalAccessException {
        if (prevMaterials != null) {
            Materials.Stone = prevMaterials[0]; Materials.Netherrack = prevMaterials[1];
            Materials.Endstone = prevMaterials[2]; Materials.SiliconDioxide = prevMaterials[3];
            Materials.Granite = prevMaterials[4]; Materials.Diorite = prevMaterials[5];
            Materials.Andesite = prevMaterials[6]; Materials.GraniteBlack = prevMaterials[7];
            Materials.GraniteRed = prevMaterials[8]; Materials.Marble = prevMaterials[9];
            Materials.Basalt = prevMaterials[10];
        }
        GregTechAPI.markerMaterialRegistry = prevMarker;
        if (namedModsField != null) namedModsField.set(Loader.instance(), prevNamedMods);
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    @Test
    void predicateConfigUtilsMatchesAnyOrStoneTypes() {
        assertTrue(PredicateConfigUtils.any().test(Blocks.DIRT.getDefaultState(), null, BlockPos.ORIGIN));
        assertTrue(PredicateConfigUtils.stoneType().test(Blocks.STONE.getDefaultState(), null, BlockPos.ORIGIN));
        assertFalse(PredicateConfigUtils.stoneType().test(Blocks.DIRT.getDefaultState(), null, BlockPos.ORIGIN));
    }

    @Test
    void oreFilterEntrySelectsMatchingStoneAndFallsBackToStoneOrFirstKey() {
        IBlockState ironOre = Blocks.IRON_ORE.getDefaultState();
        IBlockState goldOre = Blocks.GOLD_ORE.getDefaultState();
        Map<StoneType, IBlockState> withStone = new LinkedHashMap<>();
        withStone.put(StoneTypes.STONE, ironOre);
        withStone.put(StoneTypes.NETHERRACK, goldOre);
        OreFilterEntry entry = new OreFilterEntry(withStone);
        assertEquals(goldOre, entry.apply(Blocks.NETHERRACK.getDefaultState(), null, BlockPos.ORIGIN));
        assertEquals(ironOre, entry.apply(Blocks.DIRT.getDefaultState(), null, BlockPos.ORIGIN));
        assertEquals(2, entry.getPossibleResults().size());

        OreFilterEntry noStone = new OreFilterEntry(Collections.singletonMap(StoneTypes.NETHERRACK, goldOre));
        assertEquals(goldOre, noStone.apply(Blocks.DIRT.getDefaultState(), null, BlockPos.ORIGIN));
    }

    @Test
    void blockStateMatcherAndWeightRandomEntriesRouteCorrectly() {
        IBlockState iron = Blocks.IRON_ORE.getDefaultState();
        IBlockState gold = Blocks.GOLD_ORE.getDefaultState();
        WorldBlockPredicate isStone = (s, w, p) -> s.getBlock() == Blocks.STONE;
        WorldBlockPredicate isDirt = (s, w, p) -> s.getBlock() == Blocks.DIRT;
        BlockStateMatcherEntry matcher = new BlockStateMatcherEntry(Arrays.asList(
                Pair.of(isStone, FillerEntry.createSimpleFiller(iron)),
                Pair.of(isDirt, FillerEntry.createSimpleFiller(gold))));
        assertEquals(iron, matcher.apply(Blocks.STONE.getDefaultState(), null, BlockPos.ORIGIN));
        assertEquals(gold, matcher.apply(Blocks.DIRT.getDefaultState(), null, BlockPos.ORIGIN));
        assertEquals(Blocks.AIR.getDefaultState(), matcher.apply(Blocks.SAND.getDefaultState(), null, BlockPos.ORIGIN));
        assertEquals(Arrays.asList(iron, gold), matcher.getPossibleResults());

        List<Pair<Integer, FillerEntry>> weighted = Collections.singletonList(
                Pair.of(10, FillerEntry.createSimpleFiller(iron)));
        WeightRandomMatcherEntry randomEntry = new WeightRandomMatcherEntry(weighted);
        assertEquals(iron, randomEntry.apply(Blocks.STONE.getDefaultState(), null, BlockPos.ORIGIN));
        assertEquals(Collections.singletonList(iron), randomEntry.getPossibleResults());
        assertSame(weighted, randomEntry.getEntries());
    }
}
