package gregtech.api.worldgen.bedrockFluids;

import gregtech.api.worldgen.bedrockFluids.BedrockFluidVeinHandler.FluidVeinWorldEntry;
import gregtech.api.worldgen.config.BedrockFluidDepositDefinition;

import net.minecraft.nbt.NBTTagCompound;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BedrockFluidVeinPersistencePropertyTest {

    @Property(tries = 120)
    void decreaseOperationsIsOverflowSafeAndHonorsUnresolvedGuard(
            @ForAll int current, @ForAll int amount, @ForAll boolean unresolved) {
        int actual = BedrockFluidVeinPersistence.decreaseOperations(current, amount, unresolved);
        if (unresolved || amount <= 0) {
            assertEquals(current, actual);
        } else {
            long expected = Math.max(0L, (long) current - (long) amount);
            assertEquals((int) expected, actual);
        }
    }

    @Property(tries = 100)
    void normalizeAndMatchDepositNamesIgnoreCaseAndSeparatorDirection(
            @ForAll("segment") String dir, @ForAll("segment") String leaf) {
        String slash = dir + "/" + leaf;
        String backslash = dir + "\\" + leaf;
        assertEquals(slash, BedrockFluidVeinPersistence.normalizeVeinName(backslash));
        assertEquals(slash, BedrockFluidVeinPersistence.normalizeVeinName(slash));
        assertTrue(BedrockFluidVeinPersistence.matchesDepositName(backslash, slash.toUpperCase(Locale.ROOT)));
        assertTrue(BedrockFluidVeinPersistence.matchesDepositName(slash, backslash.toLowerCase(Locale.ROOT)));
        assertFalse(BedrockFluidVeinPersistence.matchesDepositName(slash, dir + "/" + leaf + "_diff"));
    }

    @Property(tries = 80)
    void resolveSaveDataVersionSelectsStoredOrFallbackBranch(
            @ForAll boolean hasVersion, @ForAll int stored,
            @ForAll boolean empty, @ForAll @IntRange(min = 1, max = 10) int maxVer) {
        int actual = BedrockFluidVeinPersistence.resolveSaveDataVersion(hasVersion, stored, empty, maxVer);
        int expected = hasVersion ? stored : (empty ? maxVer : 1);
        assertEquals(expected, actual);
    }

    @Property(tries = 80)
    void unresolvedEntryRoundTripsArbitraryNameYieldOpsAndExtraAndRestores(
            @ForAll("segment") String dir, @ForAll("segment") String leaf,
            @ForAll int yield, @ForAll int ops, @ForAll int extra) {
        String rawName = dir + "\\" + leaf;
        NBTTagCompound raw = new NBTTagCompound();
        raw.setString("vein", rawName);
        raw.setInteger("fluidYield", yield);
        raw.setInteger("operationsRemaining", ops);
        raw.setInteger("extraTag", extra);

        FluidVeinWorldEntry first = FluidVeinWorldEntry.readFromNBT(raw, Collections.emptyList());
        first.decreaseOperations(25);
        first.setOperationsRemaining(0);
        NBTTagCompound saved = first.writeToNBT();
        assertEquals(rawName, saved.getString("vein"));
        assertEquals(extra, saved.getInteger("extraTag"));

        BedrockFluidDepositDefinition restoredDef =
                new BedrockFluidDepositDefinition((dir + "/" + leaf).toUpperCase(Locale.ROOT));
        FluidVeinWorldEntry restored = FluidVeinWorldEntry.readFromNBT(saved, Collections.singletonList(restoredDef));
        assertSame(restoredDef, restored.getDefinition());
        assertFalse(restored.isUnresolved());
        assertEquals(yield, restored.getFluidYield());
        assertEquals(ops, restored.getOperationsRemaining());
    }

    @Property(tries = 40)
    void multiChunkSaveDataRoundTripPreservesUnresolvedEntriesVerbatim(
            @ForAll @Size(min = 1, max = 6) List<@IntRange(min = -8, max = 8) Integer> coords,
            @ForAll("segment") String name, @ForAll int yield, @ForAll int ops) {
        Map<BedrockFluidDepositDefinition, Integer> prevVeins = new LinkedHashMap<>(BedrockFluidVeinHandler.veinList);
        Map<ChunkPosDimension, FluidVeinWorldEntry> prevCache = new HashMap<>(BedrockFluidVeinHandler.veinCache);
        int prevVer = BedrockFluidVeinHandler.saveDataVersion;
        try {
            BedrockFluidVeinHandler.veinList.clear();
            BedrockFluidVeinHandler.veinCache.clear();
            for (int i = 0; i < coords.size(); i++) {
                ChunkPosDimension pos = new ChunkPosDimension(i - 1, coords.get(i), i);
                BedrockFluidVeinHandler.veinCache.put(pos, unresolvedEntry("mod\\" + name + "_" + i, yield + i, ops));
            }
            BedrockFluidVeinSaveData saveData = new BedrockFluidVeinSaveData(BedrockFluidVeinSaveData.DATA_NAME);
            NBTTagCompound persisted = saveData.writeToNBT(new NBTTagCompound());
            BedrockFluidVeinHandler.veinCache.clear();
            saveData.readFromNBT(persisted);
            assertEquals(coords.size(), BedrockFluidVeinHandler.veinCache.size());
            for (int i = 0; i < coords.size(); i++) {
                FluidVeinWorldEntry entry = BedrockFluidVeinHandler.veinCache.get(new ChunkPosDimension(i - 1, coords.get(i), i));
                assertEquals("mod\\" + name + "_" + i, entry.getUnresolvedVeinName());
                assertEquals(yield + i, entry.getFluidYield());
                assertEquals(ops, entry.getOperationsRemaining());
            }
        } finally {
            restoreHandlerState(prevVeins, prevCache, prevVer);
        }
    }

    @Test
    void persistenceHelpersHandleNullEmptyBoundariesAndResolveCounts() {
        assertNull(BedrockFluidVeinPersistence.normalizeVeinName(null));
        assertFalse(BedrockFluidVeinPersistence.matchesDepositName(null, "a"));
        assertFalse(BedrockFluidVeinPersistence.matchesDepositName("", "a"));
        assertFalse(BedrockFluidVeinPersistence.matchesDepositName("a", null));
        assertFalse(BedrockFluidVeinPersistence.matchesDepositName("a", ""));
        assertEquals(-5, BedrockFluidVeinPersistence.decreaseOperations(-5, 0, false));
        assertEquals(0, BedrockFluidVeinPersistence.decreaseOperations(10, 10, false));
        assertEquals(0, BedrockFluidVeinPersistence.decreaseOperations(-10, Integer.MAX_VALUE, false));

        BedrockFluidDepositDefinition first = new BedrockFluidDepositDefinition("pack/oil");
        BedrockFluidDepositDefinition second = new BedrockFluidDepositDefinition("PACK/OIL");
        List<BedrockFluidDepositDefinition> defs = Arrays.asList(
                null, new BedrockFluidDepositDefinition(null), first, second);
        assertSame(second, BedrockFluidVeinPersistence.findMatchingDefinition("pack\\oil", defs));
        assertNull(BedrockFluidVeinPersistence.findMatchingDefinition("pack/other", defs));

        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("vein", "pack/oil");
        FluidVeinWorldEntry unresolved = FluidVeinWorldEntry.readFromNBT(tag, Collections.emptyList());
        FluidVeinWorldEntry resolved = new FluidVeinWorldEntry(first, 10, 100);
        assertEquals(1, BedrockFluidVeinPersistence.resolveUnresolvedEntries(
                Arrays.asList(null, unresolved, resolved), defs));
        assertEquals(0, BedrockFluidVeinPersistence.resolveUnresolvedEntries(
                Collections.singletonList(unresolved), defs));
        assertSame(second, unresolved.getDefinition());
    }

    @Test
    void getVeinCoordHonorsSaveDataVersionOneAndTwo() {
        int prevVer = BedrockFluidVeinHandler.saveDataVersion;
        try {
            BedrockFluidVeinHandler.saveDataVersion = 1;
            assertEquals(0, BedrockFluidVeinHandler.getVeinCoord(-1));
            assertEquals(-1, BedrockFluidVeinHandler.getVeinCoord(-8));
            BedrockFluidVeinHandler.saveDataVersion = 2;
            assertEquals(-1, BedrockFluidVeinHandler.getVeinCoord(-1));
            assertEquals(-2, BedrockFluidVeinHandler.getVeinCoord(-9));
        } finally {
            BedrockFluidVeinHandler.saveDataVersion = prevVer;
        }
    }

    @Provide
    Arbitrary<String> segment() {
        return Arbitraries.strings().alpha().numeric().ofMinLength(1).ofMaxLength(12);
    }

    private static FluidVeinWorldEntry unresolvedEntry(String name, int yield, int ops) {
        NBTTagCompound raw = new NBTTagCompound();
        raw.setString("vein", name);
        raw.setInteger("fluidYield", yield);
        raw.setInteger("operationsRemaining", ops);
        return FluidVeinWorldEntry.readFromNBT(raw);
    }

    private static void restoreHandlerState(Map<BedrockFluidDepositDefinition, Integer> prevVeins,
                                            Map<ChunkPosDimension, FluidVeinWorldEntry> prevCache, int prevVer) {
        BedrockFluidVeinSaveData.clearWorld();
        BedrockFluidVeinHandler.veinList.clear();
        BedrockFluidVeinHandler.veinList.putAll(prevVeins);
        BedrockFluidVeinHandler.veinCache.clear();
        BedrockFluidVeinHandler.veinCache.putAll(prevCache);
        BedrockFluidVeinHandler.saveDataVersion = prevVer;
        BedrockFluidVeinHandler.recalculateChances(true);
    }
}
