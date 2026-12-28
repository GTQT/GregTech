package gregtech.api.worldgen.generator;

import gregtech.api.unification.material.Material;
import gregtech.api.unification.ore.StoneType;
import gregtech.api.util.IBlockOre;
import gregtech.common.blocks.properties.PropertyStoneType;

import net.minecraft.block.state.IBlockState;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class SmallOreGeneratorTest {

    private static final class StubLeanBucket implements IBlockOre {

        final Material material;
        final PropertyStoneType property;
        final Map<StoneType, IBlockState> states = new HashMap<>();

        StubLeanBucket(Material material, StoneType... allowed) {
            this.material = material;
            this.property = PropertyStoneType.create("stone_type", allowed);
            for (StoneType stone : allowed) {
                states.put(stone, mock(IBlockState.class));
            }
        }

        @Override
        public IBlockState getOreBlock(StoneType stoneType) {
            IBlockState state = states.get(stoneType);
            if (state == null) {
                throw new IllegalArgumentException("Disallowed stoneType for bucket");
            }
            return state;
        }
    }

    @Test
    void resolvesStoneTypesAcrossPrimaryAndOverflowBuckets() {
        Material silver = mock(Material.class);
        StoneType[] firstSixteen = new StoneType[16];
        for (int i = 0; i < 16; i++) firstSixteen[i] = mock(StoneType.class);
        StoneType deepslate = mock(StoneType.class);
        StoneType tuff = mock(StoneType.class);

        StubLeanBucket bucket0 = new StubLeanBucket(silver, firstSixteen);
        StubLeanBucket bucket1 = new StubLeanBucket(silver, deepslate, tuff);
        List<StubLeanBucket> candidates = Arrays.asList(bucket0, bucket1);

        assertSame(bucket0.states.get(firstSixteen[0]), resolve(candidates, firstSixteen[0]));
        assertSame(bucket0.states.get(firstSixteen[15]), resolve(candidates, firstSixteen[15]));
        assertSame(bucket1.states.get(deepslate), resolve(candidates, deepslate));
        assertSame(bucket1.states.get(tuff), resolve(candidates, tuff));
    }

    @Test
    void resolvesSparseBucketPartitionsWithoutModuloAssumptions() {
        Material gold = mock(Material.class);
        StoneType id0 = mock(StoneType.class);
        StoneType id15 = mock(StoneType.class);
        StoneType id17 = mock(StoneType.class);
        StoneType id19 = mock(StoneType.class);

        StubLeanBucket bucket0 = new StubLeanBucket(gold, id0, id15);
        StubLeanBucket bucket1 = new StubLeanBucket(gold, id17, id19);
        List<StubLeanBucket> candidates = Arrays.asList(bucket0, bucket1);

        assertEquals(0, bucket1.property.getAllowedValues().indexOf(id17));
        assertSame(bucket1.states.get(id17), resolve(candidates, id17));
        assertSame(bucket1.states.get(id19), resolve(candidates, id19));
    }

    @Test
    void returnsNullForNullOrUnsupportedStoneTypeWithoutThrowing() {
        Material copper = mock(Material.class);
        StoneType stone = mock(StoneType.class);
        StoneType unsupported = mock(StoneType.class);
        List<StubLeanBucket> candidates = Collections.singletonList(new StubLeanBucket(copper, stone));

        assertNull(resolve(candidates, null));
        assertNull(resolve(candidates, unsupported));
        assertNull(resolve(Collections.emptyList(), stone));
    }

    @Test
    void collectsOnlyTargetMaterialBucketsAndClearsReusedList() {
        Material silver = mock(Material.class);
        Material gold = mock(Material.class);
        StoneType stone = mock(StoneType.class);
        StoneType deepslate = mock(StoneType.class);

        StubLeanBucket silver0 = new StubLeanBucket(silver, stone);
        StubLeanBucket gold0 = new StubLeanBucket(gold, stone);
        StubLeanBucket silver1 = new StubLeanBucket(silver, deepslate);
        StubLeanBucket gold1 = new StubLeanBucket(gold, deepslate);
        List<StubLeanBucket> all = Arrays.asList(silver0, gold0, silver1, gold1);

        List<StubLeanBucket> out = new ArrayList<>();
        SmallOreGenerator.collectForMaterial(all, b -> b.material, silver, out);
        assertEquals(Arrays.asList(silver0, silver1), out);
        assertSame(silver1.states.get(deepslate), resolve(out, deepslate));

        SmallOreGenerator.collectForMaterial(all, b -> b.material, gold, out);
        assertEquals(Arrays.asList(gold0, gold1), out);
        assertSame(gold1.states.get(deepslate), resolve(out, deepslate));

        SmallOreGenerator.collectForMaterial(all, b -> b.material, mock(Material.class), out);
        assertTrue(out.isEmpty());
    }

    @Test
    void preservesFillerLayerPriorityAndSkipsMaterialsWithoutLeanOres() {
        Material missing = mock(Material.class);
        Material primary = mock(Material.class);
        Material fallback = mock(Material.class);
        StoneType stone = mock(StoneType.class);
        StoneType deepslate = mock(StoneType.class);

        StubLeanBucket primary0 = new StubLeanBucket(primary, stone);
        StubLeanBucket primary1 = new StubLeanBucket(primary, deepslate);
        StubLeanBucket fallback0 = new StubLeanBucket(fallback, stone, deepslate);
        List<StubLeanBucket> all = Arrays.asList(primary0, primary1, fallback0);

        List<StubLeanBucket> resolved = SmallOreGenerator.findForLayerEntries(
                Arrays.asList(null, missing, primary, fallback), m -> m, all, b -> b.material);
        assertEquals(Arrays.asList(primary0, primary1), resolved);

        List<StubLeanBucket> none = SmallOreGenerator.findForLayerEntries(
                Arrays.asList(null, missing), m -> m, all, b -> b.material);
        assertTrue(none.isEmpty());
        assertTrue(SmallOreGenerator.findForLayerEntries(
                Collections.<Material>emptyList(), m -> m, all, b -> b.material).isEmpty());
    }

    private static IBlockState resolve(List<StubLeanBucket> candidates, StoneType stoneType) {
        return SmallOreGenerator.resolveOreState(
                candidates, b -> b.property.getAllowedValues(), StubLeanBucket::getOreBlock, stoneType);
    }
}
