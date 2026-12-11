package gregtech.api.worldgen;

import gregtech.api.worldgen.bedrockFluids.BedrockFluidVeinHandler;
import gregtech.api.worldgen.bedrockFluids.BedrockFluidVeinSaveData;
import gregtech.api.worldgen.bedrockFluids.ChunkPosDimension;
import gregtech.api.worldgen.bedrockOres.BedrockOreVeinSaveData;
import gregtech.api.worldgen.bedrockOres.OreEntry;
import gregtech.api.worldgen.bedrockOres.OreVeinHandler;
import gregtech.api.worldgen.bedrockOres.OreVeinHandler.OreVeinWorldEntry;
import gregtech.api.worldgen.bedrockOres.VeinType;

import net.minecraft.nbt.NBTTagCompound;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VeinSelectionTest {

    @Test
    void preserveVanillaChunkSeedForNegativeAndOverflowingCoordinates() {
        long worldSeed = 12345L;
        assertEquals(2130594483, VeinSelection.query(worldSeed, 0, 0));
        assertEquals(1113048013, VeinSelection.query(worldSeed, -1, 1));
        assertEquals(-2000281534, VeinSelection.query(worldSeed, -30000000, 30000000));
        assertEquals(-642489718, VeinSelection.query(worldSeed, Integer.MAX_VALUE, Integer.MIN_VALUE));
        assertEquals(0, VeinSelection.effectiveWeight(1, -2));
        assertEquals(10, VeinSelection.effectiveWeight(15, -5));
        assertThrows(ArithmeticException.class, () -> VeinSelection.effectiveWeight(Integer.MAX_VALUE, 1));
    }

    @Property
    void partitionCoordinatesConsistentlyOnEitherSideOfZero(@ForAll int chunk) {
        int previous = BedrockFluidVeinHandler.saveDataVersion;
        try {
            BedrockFluidVeinHandler.saveDataVersion = 1;
            assertEquals(chunk / 8, BedrockFluidVeinHandler.getVeinCoord(chunk));
            BedrockFluidVeinHandler.saveDataVersion = 2;
            assertEquals(chunk >> 3, BedrockFluidVeinHandler.getVeinCoord(chunk));
            assertEquals(chunk >> 3, OreVeinHandler.getVeinCoord(chunk));
        } finally {
            BedrockFluidVeinHandler.saveDataVersion = previous;
        }
    }

    @Test
    void retainRolledOresAndTheirExactSelectionBoundariesAcrossSaveAndReload() {
        OreVeinWorldEntry first = new OreVeinWorldEntry(null,
                Arrays.asList(new OreEntry("iron", 3), new OreEntry("gold", 2)), 9, 40);
        first.decreaseOperations(7);
        NBTTagCompound saved = first.writeToNBT();
        OreVeinWorldEntry restored = OreVeinWorldEntry.readFromNBT(saved);
        assertEquals(33, restored.getOperationsRemaining());
        assertEquals(9, restored.getOreYield());
        assertEquals(5, restored.getTotalWeight());
        assertEquals("iron", restored.pickOre(2).oreName);
        assertEquals("gold", restored.pickOre(3).oreName);
        assertEquals("gold", restored.pickOre(-1).oreName);
        assertEquals("iron", restored.pickOre(5).oreName);
        assertEquals(saved, restored.writeToNBT());
    }

    @Test
    void unavailableRollsStayInertAndRetainOriginalNbtAcrossRepeatedSaves() {
        NBTTagCompound saved = new OreVeinWorldEntry(null,
                Arrays.asList(new OreEntry("iron", 3), new OreEntry("gold", 2)), 9, 40).writeToNBT();
        saved.setInteger("totalWeight", 7);
        OreVeinWorldEntry invalid = OreVeinWorldEntry.readFromNBT(saved);
        assertNull(invalid.pickOre(3));
        assertEquals(saved, invalid.writeToNBT());
        saved.removeTag("ores");
        OreVeinWorldEntry legacy = OreVeinWorldEntry.readFromNBT(saved);
        assertNull(legacy.pickOre(0));
        assertEquals(9, legacy.getOreYield());
        assertEquals(7, legacy.getTotalWeight());
        legacy.decreaseOperations(5);
        assertEquals(40, legacy.getOperationsRemaining());
        assertEquals(saved, legacy.writeToNBT());
        assertEquals(3, invalid.writeToNBT().getTagList("ores", 10).getCompoundTagAt(0).getInteger("weight"));
    }

    @Test
    void worldShutdownDropsDepositsBeforeTheNextIntegratedServerStarts() {
        ChunkPosDimension key = new ChunkPosDimension(3, -2, 7);
        BedrockFluidVeinHandler.saveDataVersion = 1;
        BedrockFluidVeinHandler.veinCache.put(key, new BedrockFluidVeinHandler.FluidVeinWorldEntry(null, 5, 2));
        OreVeinHandler.veinCache.put(key, new OreVeinWorldEntry(null, Arrays.asList(new OreEntry("iron", 1)), 4, 9));
        BedrockFluidVeinSaveData.clearWorld();
        BedrockOreVeinSaveData.clearWorld();
        assertTrue(BedrockFluidVeinHandler.veinCache.isEmpty());
        assertTrue(OreVeinHandler.veinCache.isEmpty());
        assertEquals(BedrockFluidVeinHandler.MAX_FLUID_SAVE_DATA_VERSION, BedrockFluidVeinHandler.saveDataVersion);
    }

    @Test
    void depletedDepositsKeepTheConfiguredFractionAndNeverGainOperationsFromInvalidAmounts() {
        VeinType type = new VeinType("test").setDepletedYield(0.25);
        OreVeinWorldEntry entry = new OreVeinWorldEntry(type, Arrays.asList(new OreEntry("iron", 3)), 16, 1);
        assertFalse(entry.isDepleted());
        entry.decreaseOperations(-5);
        assertEquals(1, entry.getOperationsRemaining());
        assertEquals(16, entry.getOreYield());
        entry.decreaseOperations(1);
        assertTrue(entry.isDepleted());
        assertEquals(4, entry.getOreYield());
        entry.decreaseOperations(Integer.MAX_VALUE);
        assertEquals(0, entry.getOperationsRemaining());
        type.setDepletedYield(0);
        assertEquals(1, entry.getOreYield());
    }

    @Test
    void invalidIndividualWeightsNeverExposeAPartiallyParsedDeposit() {
        NBTTagCompound saved = new OreVeinWorldEntry(null,
                Arrays.asList(new OreEntry("iron", 3), new OreEntry("gold", 2)), 9, 40).writeToNBT();
        for (int weight : new int[] { -1, 0, Integer.MAX_VALUE }) {
            saved.getTagList("ores", 10).getCompoundTagAt(1).setInteger("weight", weight);
            OreVeinWorldEntry invalid = OreVeinWorldEntry.readFromNBT(saved);
            assertTrue(invalid.getOres().isEmpty());
            assertNull(invalid.pickOre(0));
            assertEquals(saved, invalid.writeToNBT());
        }
        saved.removeTag("ores");
        saved.setInteger("totalWeight", -1);
        assertEquals(saved, OreVeinWorldEntry.readFromNBT(saved).writeToNBT());
    }
}
