package gregtech.api.worldgen.bedrockFluids;

import gregtech.api.modules.IModuleManager;
import gregtech.api.worldgen.bedrockFluids.BedrockFluidVeinHandler.FluidVeinWorldEntry;
import gregtech.api.worldgen.config.BedrockFluidDepositBuilder;
import gregtech.api.worldgen.config.BedrockFluidDepositDefinition;
import gregtech.testutil.QueuedUnloadTestWorld;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BedrockFluidVeinUnresolvedTest {

    private static IModuleManager prevModuleManager;
    private static Fluid testFluid;
    private Map<BedrockFluidDepositDefinition, Integer> prevVeins;
    private Map<ChunkPosDimension, FluidVeinWorldEntry> prevCache;
    private int prevVersion;

    @BeforeAll
    static void initRegistries() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        testFluid = RecipeUnitTestFixtures.testFluid("ut_bedrock_fluid_unresolved");
    }

    @AfterAll
    static void restoreModuleManager() { RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager); }

    @BeforeEach
    void snapshotState() {
        prevVeins = new LinkedHashMap<>(BedrockFluidVeinHandler.veinList);
        prevCache = new HashMap<>(BedrockFluidVeinHandler.veinCache);
        prevVersion = BedrockFluidVeinHandler.saveDataVersion;
        BedrockFluidVeinHandler.veinList.clear();
        BedrockFluidVeinHandler.veinCache.clear();
        BedrockFluidVeinHandler.saveDataVersion = BedrockFluidVeinHandler.MAX_FLUID_SAVE_DATA_VERSION;
        BedrockFluidVeinHandler.recalculateChances(true);
    }

    @AfterEach
    void restoreState() {
        BedrockFluidVeinSaveData.clearWorld();
        BedrockFluidVeinHandler.veinList.clear();
        BedrockFluidVeinHandler.veinList.putAll(prevVeins);
        BedrockFluidVeinHandler.veinCache.clear();
        BedrockFluidVeinHandler.veinCache.putAll(prevCache);
        BedrockFluidVeinHandler.saveDataVersion = prevVersion;
        BedrockFluidVeinHandler.recalculateChances(true);
    }

    @Test
    void unresolvedEntryPreservesExtraNbtAndIsolatesDefensiveCopies() {
        NBTTagCompound raw = veinTag("pack\\missing_oil", 42, 1234);
        raw.setInteger("customExtra", 99);
        FluidVeinWorldEntry entry = FluidVeinWorldEntry.readFromNBT(raw);
        assertTrue(entry.isUnresolved());
        assertEquals("pack\\missing_oil", entry.getUnresolvedVeinName());
        raw.setString("vein", "mutated");
        NBTTagCompound saved = entry.writeToNBT();
        saved.setInteger("customExtra", 0);
        NBTTagCompound savedAgain = entry.writeToNBT();
        assertEquals("pack\\missing_oil", savedAgain.getString("vein"));
        assertEquals(99, savedAgain.getInteger("customExtra"));
    }

    @Test
    void corruptNonStringVeinTagSurvivesRoundTripAndBlocksDepletion() {
        NBTTagCompound raw = new NBTTagCompound();
        raw.setInteger("vein", 12345);
        raw.setInteger("fluidYield", 30);
        raw.setInteger("operationsRemaining", 500);
        FluidVeinWorldEntry entry = FluidVeinWorldEntry.readFromNBT(raw);
        assertNull(entry.getDefinition());
        assertTrue(entry.isUnresolved());
        assertNull(entry.getUnresolvedVeinName());
        assertFalse(entry.tryResolve(Collections.singletonList(new BedrockFluidDepositDefinition("12345"))));
        entry.decreaseOperations(100);
        entry.setOperationsRemaining(10);
        assertEquals(500, entry.getOperationsRemaining());
        NBTTagCompound saved = entry.writeToNBT();
        assertTrue(saved.hasKey("vein"));
        assertEquals(12345, saved.getInteger("vein"));
    }

    @Test
    void setDefinitionClearsStaleUnresolvedStateAndReEnablesMutation() {
        FluidVeinWorldEntry entry = FluidVeinWorldEntry.readFromNBT(veinTag("custom/missing_gas", 15, 800));
        BedrockFluidDepositDefinition replacement = new BedrockFluidDepositDefinition("overworld/oil");
        assertFalse(entry.tryResolve(Collections.singletonList(replacement)));
        entry.setOperationsRemaining(12);
        assertEquals(800, entry.getOperationsRemaining());

        entry.setDefinition(replacement);
        entry.decreaseOperations(50);
        NBTTagCompound saved = entry.writeToNBT();
        assertSame(replacement, entry.getDefinition());
        assertFalse(entry.isUnresolved());
        assertNull(entry.getUnresolvedVeinName());
        assertEquals("overworld/oil", saved.getString("vein"));
        assertEquals(15, saved.getInteger("fluidYield"));
        assertEquals(750, saved.getInteger("operationsRemaining"));

        FluidVeinWorldEntry cleared = FluidVeinWorldEntry.readFromNBT(veinTag("custom/other", 10, 20));
        cleared.setDefinition(null);
        assertFalse(cleared.isUnresolved());
        assertFalse(cleared.writeToNBT().hasKey("vein"));
    }

    @Test
    void lookupSkipsNullDefinitionsAndResolvesCrossOsSeparators() {
        BedrockFluidVeinHandler.veinList.put(null, 5);
        BedrockFluidVeinHandler.veinList.put(new BedrockFluidDepositDefinition(null), 5);
        BedrockFluidDepositDefinition def = new BedrockFluidDepositDefinition("OVERWORLD/CROSS_OS");
        BedrockFluidVeinHandler.veinList.put(def, 10);
        FluidVeinWorldEntry entry = FluidVeinWorldEntry.readFromNBT(veinTag("overworld\\cross_os", 25, 600));
        assertSame(def, entry.getDefinition());
        assertFalse(entry.isUnresolved());
        assertNull(entry.getUnresolvedVeinName());
    }

    @Test
    void cachedUnresolvedEntryIsNotOverwrittenAndResolvesOnAddOrRecalculate() {
        FluidVeinWorldEntry unresolved = FluidVeinWorldEntry.readFromNBT(veinTag("custom/late_oil", 64, 0));
        FluidVeinWorldEntry second = FluidVeinWorldEntry.readFromNBT(veinTag("custom/recalc_gas", 32, 4000));
        BedrockFluidVeinHandler.veinCache.put(new ChunkPosDimension(0, 0, 0), unresolved);
        BedrockFluidVeinHandler.veinCache.put(new ChunkPosDimension(0, 1, 0), second);
        BedrockFluidVeinHandler.recalculateChances(true);

        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld(false);
        world.provider.setDimension(0);
        assertSame(unresolved, BedrockFluidVeinHandler.getFluidVeinWorldEntry(world, 0, 0));
        assertNull(BedrockFluidVeinHandler.getFluidInChunk(world, 0, 0));
        assertEquals(0, BedrockFluidVeinHandler.getDepletedFluidYield(world, 0, 0));
        BedrockFluidVeinHandler.depleteVein(world, 0, 0, 50, true);
        BedrockFluidVeinHandler.depleteVein(world, 0, 0, 50, false);

        BedrockFluidDepositDefinition restored = BedrockFluidDepositBuilder
                .definitionBuilder("CUSTOM/LATE_OIL").fluid(testFluid).weight(10).depletion(1, 100, 0).build();
        assertSame(restored, unresolved.getDefinition());
        assertSame(testFluid, BedrockFluidVeinHandler.getFluidInChunk(world, 0, 0));
        BedrockFluidVeinHandler.depleteVein(world, 0, 0, 0, false);
        BedrockFluidDepositDefinition recalcDef = new BedrockFluidDepositDefinition("CUSTOM/RECALC_GAS");
        BedrockFluidVeinHandler.veinList.put(recalcDef, 5);
        BedrockFluidVeinHandler.recalculateChances(true);
        assertSame(recalcDef, second.getDefinition());
    }

    @Test
    void saveDataMultiChunkRoundTripPreservesAndRestoresMixedEntries() {
        BedrockFluidDepositDefinition known = BedrockFluidDepositBuilder.definitionBuilder("overworld/known")
                .fluid(testFluid).weight(10).build();
        ChunkPosDimension cMissing = new ChunkPosDimension(-1, 2, -3);
        ChunkPosDimension cEmpty = new ChunkPosDimension(1, 4, 5);
        BedrockFluidVeinHandler.veinCache.put(new ChunkPosDimension(0, 0, 0), new FluidVeinWorldEntry(known, 50, 1000));
        BedrockFluidVeinHandler.veinCache.put(cMissing, FluidVeinWorldEntry.readFromNBT(veinTag("nether\\missing", 75, 2500)));
        BedrockFluidVeinHandler.veinCache.put(cEmpty, new FluidVeinWorldEntry(null, 0, 0));
        BedrockFluidVeinSaveData saveData = new BedrockFluidVeinSaveData(BedrockFluidVeinSaveData.DATA_NAME);
        NBTTagCompound persisted = saveData.writeToNBT(new NBTTagCompound());
        BedrockFluidVeinHandler.veinCache.clear();
        saveData.readFromNBT(persisted);
        assertTrue(BedrockFluidVeinHandler.veinCache.get(cMissing).isUnresolved());
        BedrockFluidDepositDefinition restored = BedrockFluidDepositBuilder.definitionBuilder("NETHER/MISSING")
                .fluid(testFluid).weight(10).build();
        BedrockFluidVeinHandler.veinCache.clear();
        saveData.readFromNBT(persisted);
        FluidVeinWorldEntry recovered = BedrockFluidVeinHandler.veinCache.get(cMissing);
        assertSame(restored, recovered.getDefinition());
        assertEquals(75, recovered.getFluidYield());
        assertEquals(2500, recovered.getOperationsRemaining());
        assertFalse(BedrockFluidVeinHandler.veinCache.get(cEmpty).writeToNBT().hasKey("vein"));
    }

    private static NBTTagCompound veinTag(String vein, int yield, int ops) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("vein", vein);
        tag.setInteger("fluidYield", yield);
        tag.setInteger("operationsRemaining", ops);
        return tag;
    }
}
