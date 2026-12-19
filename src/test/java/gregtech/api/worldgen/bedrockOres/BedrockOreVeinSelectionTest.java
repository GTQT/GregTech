package gregtech.api.worldgen.bedrockOres;

import gregtech.api.modules.IModuleManager;
import gregtech.api.worldgen.VeinSelection;
import gregtech.api.worldgen.bedrockFluids.ChunkPosDimension;
import gregtech.testutil.HeadlessServerWorld;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BedrockOreVeinSelectionTest {

    private static IModuleManager prevModuleManager;
    private Map<VeinType, Integer> prevVeins;
    private Map<ChunkPosDimension, OreVeinHandler.OreVeinWorldEntry> prevCache;

    @BeforeAll
    static void init() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restoreModuleManager() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    @BeforeEach
    void snapshot() {
        prevVeins = new LinkedHashMap<>(OreVeinHandler.veinList);
        prevCache = new HashMap<>(OreVeinHandler.veinCache);
        OreVeinHandler.veinList.clear();
        OreVeinHandler.veinCache.clear();
        OreVeinHandler.recalculateChances();
    }

    @AfterEach
    void restore() {
        OreVeinHandler.veinList.clear();
        OreVeinHandler.veinList.putAll(prevVeins);
        OreVeinHandler.veinCache.clear();
        OreVeinHandler.veinCache.putAll(prevCache);
        OreVeinHandler.recalculateChances();
    }

    @Test
    void recalculateChancesInvalidatesCachedTotalWeightAfterDirectMutation() {
        VeinType a = new VeinType("ut_ore_recalc_a").setWeight(10);
        VeinType b = new VeinType("ut_ore_recalc_b").setWeight(25);
        OreVeinHandler.veinList.put(a, 10);
        assertEquals(10, OreVeinHandler.getTotalWeight(0));
        OreVeinHandler.veinList.put(b, 25);
        OreVeinHandler.recalculateChances();
        assertEquals(35, OreVeinHandler.getTotalWeight(0));
    }

    @Test
    void weightedSelectionSkipsZeroWeightMatchesBoundaryAndShufflesSubsets() {
        VeinType zero = new VeinType("ut_sel_zero").setWeight(0);
        VeinType first = multiOreVein("ut_sel_first");
        VeinType second = multiOreVein("ut_sel_second");
        OreVeinHandler.addOreDeposit(zero);
        OreVeinHandler.addOreDeposit(first);
        OreVeinHandler.addOreDeposit(second);
        HeadlessServerWorld world = serverWorld();
        Set<String> firstOres = new HashSet<>();
        for (int vx = 0; vx < 16; vx++) {
            OreVeinHandler.OreVeinWorldEntry entry = OreVeinHandler.getOreVeinWorldEntry(world, vx * 8, 0);
            VeinType expected = Math.abs(VeinSelection.query(0L, vx, 0) % 2) == 0 ? first : second;
            assertSame(expected, entry.getType());
            assertTrue(entry.getOres().size() >= 2 && entry.getOres().size() <= 3);
            firstOres.add(entry.getOres().get(0).oreName);
            for (OreEntry ore : entry.getOres()) {
                assertTrue(ore.weight >= 70 && ore.weight <= 130);
            }
        }
        assertTrue(firstOres.size() > 1);
    }

    @Test
    void depleteVeinChanceBoundariesOneAndNinetyNineBehaveProbabilistically() {
        HeadlessServerWorld world = serverWorld();
        VeinType low = new VeinType("ut_ore_chance_1").setDepletionChance(1).setDepletionAmount(1);
        OreVeinHandler.veinCache.put(new ChunkPosDimension(0, 0, 0),
                new OreVeinHandler.OreVeinWorldEntry(low, Collections.emptyList(), 5, 100));
        for (int i = 0; i < 20; i++) {
            OreVeinHandler.depleteVein(world, 0, 0, 0, false);
        }
        assertTrue(OreVeinHandler.getOperationsRemaining(world, 0, 0) > 80);

        VeinType high = new VeinType("ut_ore_chance_99").setDepletionChance(99).setDepletionAmount(1);
        OreVeinHandler.veinCache.put(new ChunkPosDimension(0, 1, 0),
                new OreVeinHandler.OreVeinWorldEntry(high, Collections.emptyList(), 5, 5000));
        for (int i = 0; i < 2000; i++) {
            OreVeinHandler.depleteVein(world, 8, 0, 0, false);
        }
        assertTrue(OreVeinHandler.getOperationsRemaining(world, 8, 0) > 3000);
    }

    @Test
    void worldEntryNbtPreservesNegativeWeightWithoutOresAndAcceptsZero() {
        NBTTagCompound negWeight = new NBTTagCompound();
        negWeight.setInteger("totalWeight", -1);
        negWeight.setInteger("extraMarker", 123);
        assertTrue(OreVeinHandler.OreVeinWorldEntry.readFromNBT(negWeight).writeToNBT().hasKey("extraMarker"));

        NBTTagCompound zeroWeight = new NBTTagCompound();
        zeroWeight.setInteger("totalWeight", 0);
        zeroWeight.setInteger("extraMarker", 123);
        assertFalse(OreVeinHandler.OreVeinWorldEntry.readFromNBT(zeroWeight).writeToNBT().hasKey("extraMarker"));
    }

    private static VeinType multiOreVein(String id) {
        return new VeinType(id).setWeight(1).setOreTypeRange(2, 3).setYield(4, 6).setMaxOperations(100)
                .addOre("minecraft:iron_ore", 100).addOre("minecraft:gold_ore", 100)
                .addOre("minecraft:coal_ore", 100).addOre("minecraft:lapis_ore", 100)
                .addOre("minecraft:redstone_ore", 100);
    }

    private static HeadlessServerWorld serverWorld() {
        HeadlessServerWorld world = new HeadlessServerWorld();
        world.provider.setWorld(world);
        return world;
    }
}
