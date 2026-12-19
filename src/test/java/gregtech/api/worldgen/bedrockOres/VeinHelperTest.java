package gregtech.api.worldgen.bedrockOres;

import gregtech.api.modules.IModuleManager;
import gregtech.api.worldgen.bedrockFluids.ChunkPosDimension;
import gregtech.api.worldgen.bedrockOres.VeinHelper.OreWeightEntry;
import gregtech.testutil.HeadlessServerWorld;
import gregtech.testutil.QueuedUnloadTestWorld;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VeinHelperTest {

    private static IModuleManager prevModuleManager;
    private Map<ChunkPosDimension, OreVeinHandler.OreVeinWorldEntry> prevCache;

    @BeforeAll
    static void initRegistries() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        if (VeinRegistry.get("ut_helper_dim_a") == null) {
            VeinRegistry.register(new VeinType("ut_helper_dim_a").addDimension(77002)
                    .addOre("minecraft:iron_ore", 10).addOre("minecraft:missing_ore", 5));
            VeinRegistry.register(new VeinType("ut_helper_dim_b").addDimension(77002)
                    .addOre("minecraft:iron_ore", 15).addOre("minecraft:gold_ore", 7));
        }
    }

    @AfterAll
    static void restoreModuleManager() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    @BeforeEach
    void snapshot() {
        prevCache = new HashMap<>(OreVeinHandler.veinCache);
        OreVeinHandler.veinCache.clear();
    }

    @AfterEach
    void restore() {
        OreVeinHandler.veinCache.clear();
        OreVeinHandler.veinCache.putAll(prevCache);
    }

    @Test
    void hasVeinGetEntryAndScanVeinsAroundRespectWorldSideAndNonZeroCoords() {
        QueuedUnloadTestWorld remote = new QueuedUnloadTestWorld(true);
        BlockPos pos = new BlockPos(32, 64, 48);
        assertFalse(VeinHelper.hasVein(remote, pos));
        assertNull(VeinHelper.getVeinEntry(remote, pos));
        assertEquals(0, VeinHelper.scanVeinsAround(remote, pos, 1));

        HeadlessServerWorld server = new HeadlessServerWorld();
        server.provider.setWorld(server);
        VeinType type = new VeinType("ut_scan");
        OreVeinHandler.OreVeinWorldEntry cached = new OreVeinHandler.OreVeinWorldEntry(
                type, Collections.emptyList(), 2, 10);
        OreVeinHandler.veinCache.put(new ChunkPosDimension(0, 0, 0), cached);
        assertTrue(VeinHelper.hasVein(server, pos));
        assertSame(cached, VeinHelper.getVeinEntry(server, pos));
        assertEquals(9, VeinHelper.scanVeinsAround(server, pos, 1));
    }

    @Test
    void oreNameToItemStackHandlesNullBadFormatsMetaFallbackBlocksAndItems() {
        assertTrue(VeinHelper.oreNameToItemStack(null).isEmpty());
        assertTrue(VeinHelper.oreNameToItemStack("iron_ore").isEmpty());
        assertTrue(VeinHelper.oreNameToItemStack("a:b:c:d").isEmpty());
        assertTrue(VeinHelper.oreNameToItemStack("minecraft:air").isEmpty());
        assertTrue(VeinHelper.oreNameToItemStack("minecraft:no_such_thing").isEmpty());

        ItemStack ore = VeinHelper.oreNameToItemStack("minecraft:iron_ore");
        assertEquals(Item.getItemFromBlock(Blocks.IRON_ORE), ore.getItem());
        assertEquals(0, ore.getMetadata());
        ItemStack wool = VeinHelper.oreNameToItemStack("minecraft:wool:14");
        assertEquals(Item.getItemFromBlock(Blocks.WOOL), wool.getItem());
        assertEquals(14, wool.getMetadata());
        assertEquals(0, VeinHelper.oreNameToItemStack("minecraft:wool:bad").getMetadata());
        assertEquals(Items.DIAMOND, VeinHelper.oreNameToItemStack("minecraft:diamond").getItem());
        assertEquals(Items.CAULDRON, VeinHelper.oreNameToItemStack("minecraft:cauldron").getItem());
    }

    @Test
    void extractOresSplitsStacksExactlyAndSkipsInvalidEntries() {
        assertTrue(VeinHelper.extractOres(null, new Random(1L)).isEmpty());
        assertTrue(VeinHelper.extractOres(
                new OreVeinHandler.OreVeinWorldEntry(null, Collections.emptyList(), 5, 10), new Random(1L)).isEmpty());
        VeinType type = new VeinType("ut_extract");
        assertTrue(VeinHelper.extractOres(
                new OreVeinHandler.OreVeinWorldEntry(type, Collections.emptyList(), 5, 10), new Random(1L)).isEmpty());
        assertTrue(VeinHelper.extractOres(new OreVeinHandler.OreVeinWorldEntry(
                type, Collections.singletonList(new OreEntry("minecraft:iron_ore", 5)), 0, 10), new Random(1L)).isEmpty());

        OreVeinHandler.OreVeinWorldEntry exactEntry = new OreVeinHandler.OreVeinWorldEntry(
                type, Collections.singletonList(new OreEntry("minecraft:iron_ore", 10)), 130, 100);
        List<ItemStack> out = VeinHelper.extractOres(exactEntry, new Random(2L));
        assertEquals(3, out.size());
        assertEquals(130, out.stream().mapToInt(ItemStack::getCount).sum());
        for (ItemStack s : out) {
            assertEquals(Item.getItemFromBlock(Blocks.IRON_ORE), s.getItem());
            assertTrue(s.getCount() <= s.getMaxStackSize());
        }
    }

    @Test
    void extractOresSkipsUnresolvableOreNames() {
        VeinType type = new VeinType("ut_extract_missing");
        OreVeinHandler.OreVeinWorldEntry entry = new OreVeinHandler.OreVeinWorldEntry(
                type, Collections.singletonList(new OreEntry("minecraft:no_such", 1)), 10, 100);
        assertTrue(VeinHelper.extractOres(entry, new Random(2L)).isEmpty());
    }

    @Test
    void getOresWithWeightsInDimensionMergesDuplicatesAndSkipsMissing() {
        List<OreWeightEntry> weights = VeinHelper.getOresWithWeightsInDimension(77002);
        assertEquals(2, weights.size());
        assertEquals(25, weights.get(0).weight);
        assertEquals(Item.getItemFromBlock(Blocks.IRON_ORE), weights.get(0).stack.getItem());
        assertEquals(7, weights.get(1).weight);
        assertEquals(Item.getItemFromBlock(Blocks.GOLD_ORE), weights.get(1).stack.getItem());
    }
}
