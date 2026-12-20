package gregtech.api.pattern.casing;

import gregtech.api.util.BlockInfo;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class CasingDefinitionTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        Bootstrap.register();
    }

    @Test
    void simpleAndTieredCasingsRespectFallbackKeysAndValueEquality() {
        IBlockState stone = Blocks.STONE.getDefaultState();
        ICasing a = CasingDefinition.simple(stone, null);
        ICasing b = CasingDefinition.simple(stone);
        ICasing c = CasingDefinition.simple(Blocks.IRON_BLOCK.getDefaultState(), "custom.iron");

        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotEquals(a, c);
        assertEquals("custom.iron", c.getTranslationKey());

        ICasing t1 = CasingDefinition.tiered(stone, "t.one", 1, "payload");
        ICasing t2 = CasingDefinition.tiered(stone, "t.one", 1, "payload");
        ICasing t3 = CasingDefinition.tiered(stone, "t.one", 2, "payload");
        assertEquals(t1, t2);
        assertEquals(t1.hashCode(), t2.hashCode());
        assertNotEquals(t1, t3);
        assertEquals("payload", t1.getPayloadAs(String.class));
        assertNull(t1.getPayloadAs(Integer.class));
    }

    @Test
    void tieredGroupAndFromMapSortByTierAscendingAndRegisterIndicators() {
        ICasing high = CasingDefinition.tiered(Blocks.GOLD_BLOCK.getDefaultState(), "t.high", 3);
        ICasing low = CasingDefinition.tiered(Blocks.IRON_BLOCK.getDefaultState(), "t.low", 1);
        ICasingGroup group = CasingDefinition.tieredGroup("test:p18:grp_sort", true, high, low);
        assertEquals(1, group.getCasings().get(0).getTier());
        assertEquals(3, group.getCasings().get(1).getTier());
        assertEquals(Blocks.IRON_BLOCK.getDefaultState(), group.getCasings().get(0).getBlockState());
        assertEquals(Blocks.GOLD_BLOCK.getDefaultState(), group.getCasings().get(1).getBlockState());

        Map<IBlockState, Integer> map = new LinkedHashMap<>();
        map.put(Blocks.GOLD_BLOCK.getDefaultState(), 4);
        map.put(Blocks.IRON_BLOCK.getDefaultState(), 2);
        CasingRegistration reg = CasingDefinition.fromMap(
                "test:p18:from_map", true, map, v -> v, v -> null);
        assertEquals(2, reg.group().getCasings().get(0).getTier());
        assertEquals(4, reg.group().getCasings().get(1).getTier());
        assertTrue(StructureChannelRegistry.hasIndicator(reg.channel(), 2));
    }

    @Test
    void fromIterableExtractsStatesTiersAndFallbackTranslationKeys() {
        StructureChannel channel = new SimpleStructureChannel("test:p18:from_iter");
        CasingRegistration reg = CasingDefinition.fromIterable(
                "test:p18:from_iter", false, channel,
                Arrays.asList(3, 1),
                tier -> tier == 1 ? Blocks.STONE.getDefaultState() : Blocks.BRICK_BLOCK.getDefaultState(),
                tier -> tier,
                tier -> null);
        assertEquals(1, reg.group().getCasings().get(0).getTier());
        assertEquals(3, reg.group().getCasings().get(1).getTier());
        assertEquals("test:p18:from_iter", reg.group().getGroupId());
        assertTrue(StructureChannelRegistry.hasIndicator(channel, 1));
        assertTrue(StructureChannelRegistry.hasIndicator(channel, 3));
    }

    @Test
    void tieredGroupOverloadsLookupAndPreviewBlocksWorkCleanly() {
        ICasing iron = CasingDefinition.tiered(Blocks.IRON_BLOCK.getDefaultState(), "t.iron", 2);
        ICasing gold = CasingDefinition.tiered(Blocks.GOLD_BLOCK.getDefaultState(), "t.gold", 1);
        List<ICasing> list = Arrays.asList(iron, gold);
        ICasingGroup g1 = CasingDefinition.tieredGroup("test:p18:ov1", true, "ch.ov1", iron, gold);
        ICasingGroup g2 = CasingDefinition.tieredGroup("test:p18:ov2", false, "ch.ov2", list);
        ICasingGroup g3 = CasingDefinition.tieredGroup("test:p18:ov3", "custom.key", true, "ch.ov3", list);
        assertEquals("ch.ov1", g1.getTierChannel());
        assertEquals("gregtech.casing_group.test:p18:ov2", g2.getTranslationKey());
        assertEquals("custom.key", g3.getTranslationKey());
        assertSame(g3, CasingDefinition.getGroup("test:p18:ov3"));
        assertEquals("test:p18:ov3", CasingDefinition.getAllGroups().get("test:p18:ov3").getGroupId());
        assertThrows(UnsupportedOperationException.class, () -> CasingDefinition.getAllGroups().clear());
        BlockInfo[] preview = CasingDefinition.getPreviewBlocks(g1);
        assertEquals(2, preview.length);
        assertEquals(Blocks.GOLD_BLOCK.getDefaultState(), preview[0].getBlockState());
        assertEquals("t.gold", g1.getCasings().get(0).getTranslationKey());
    }

    @Test
    void fromIterableAndFromEntriesAutoCreateAndReuseChannels() {
        List<Integer> tiers = Arrays.asList(2, 1);
        CasingRegistration iterPayload = CasingDefinition.fromIterable(
                "test:p18:iter_p", true, tiers,
                t -> t == 1 ? Blocks.STONE.getDefaultState() : Blocks.IRON_BLOCK.getDefaultState(),
                t -> t, t -> "k." + t, t -> "p." + t);
        assertEquals("p.1", iterPayload.group().getCasings().get(0).getPayload());

        CasingRegistration iterNoPayload = CasingDefinition.fromIterable(
                "test:p18:iter_np", false, tiers,
                t -> t == 1 ? Blocks.STONE.getDefaultState() : Blocks.GOLD_BLOCK.getDefaultState(),
                t -> t, t -> "");
        assertNull(iterNoPayload.group().getCasings().get(0).getPayload());

        List<ICasing> entries = Collections.singletonList(
                CasingDefinition.tiered(Blocks.STONE.getDefaultState(), "e.stone", 1));
        CasingRegistration first = CasingDefinition.fromEntries("test:p18:entries_reuse", true, entries);
        CasingRegistration second = CasingDefinition.fromEntries("test:p18:entries_reuse", false, entries);
        assertSame(first.channel(), second.channel());
        assertFalse(second.group().requiresUniformTier());
        assertTrue(StructureChannelRegistry.hasIndicator(first.channel(), 1));
        CasingRegistration freshMap = CasingDefinition.fromMap("test:p18:map_fresh", true,
                Collections.singletonMap(Blocks.STONE.getDefaultState(), 7), v -> v, v -> null);
        assertTrue(StructureChannelRegistry.hasIndicator(freshMap.channel(), 7));
    }

    @Test
    void equalityAndFallbackKeysCoverAllSimpleAndTieredBranches() {
        IBlockState stone = Blocks.STONE.getDefaultState();
        IBlockState iron = Blocks.IRON_BLOCK.getDefaultState();
        IBlockState nullBlockState = Mockito.mock(IBlockState.class);
        when(nullBlockState.getBlock()).thenReturn(null);
        ICasing emptyKey = CasingDefinition.simple(nullBlockState, "");
        assertEquals("", emptyKey.getTranslationKey());
        assertFalse(emptyKey.isTiered());
        assertEquals(0, emptyKey.getTier());

        ICasing s1 = CasingDefinition.simple(stone, "k1");
        assertEquals(s1, s1);
        assertNotEquals(s1, "other");
        assertNotEquals(s1, CasingDefinition.simple(stone, "k2"));
        assertNotEquals(s1, CasingDefinition.simple(iron, "k1"));

        ICasing t1 = CasingDefinition.tiered(stone, "tk", 1, "p1");
        assertEquals(t1, t1);
        assertNotEquals(t1, s1);
        assertNotEquals(t1, CasingDefinition.tiered(iron, "tk", 1, "p1"));
        assertNotEquals(t1, CasingDefinition.tiered(stone, "tk2", 1, "p1"));
        assertNotEquals(t1, CasingDefinition.tiered(stone, "tk", 1, "p2"));
    }
}
