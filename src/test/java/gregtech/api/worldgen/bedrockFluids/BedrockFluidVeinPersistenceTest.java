package gregtech.api.worldgen.bedrockFluids;

import gregtech.api.modules.IModuleManager;
import gregtech.api.worldgen.bedrockFluids.BedrockFluidVeinHandler.FluidVeinWorldEntry;
import gregtech.api.worldgen.config.BedrockFluidDepositBuilder;
import gregtech.api.worldgen.config.BedrockFluidDepositDefinition;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Biomes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.WorldProviderSurface;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.relauncher.Side;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BedrockFluidVeinPersistenceTest {

    private static IModuleManager prevModuleManager;
    private static Fluid testFluid;
    private Map<BedrockFluidDepositDefinition, Integer> prevVeins;
    private Map<ChunkPosDimension, FluidVeinWorldEntry> prevCache;
    private int prevVersion;

    @BeforeAll
    static void initRegistries() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        testFluid = RecipeUnitTestFixtures.testFluid("ut_bedrock_fluid_persist");
    }

    @AfterAll
    static void restoreModuleManager() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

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
    void unresolvedVeinNameSurvivesRoundTripBlocksDepletionAndReResolves() {
        NBTTagCompound raw = new NBTTagCompound();
        raw.setString("vein", "overworld" + File.separator + "missing_oil");
        raw.setInteger("fluidYield", 42);
        raw.setInteger("operationsRemaining", 1234);

        FluidVeinWorldEntry unresolved = FluidVeinWorldEntry.readFromNBT(raw);
        assertNull(unresolved.getDefinition());
        unresolved.decreaseOperations(500);
        unresolved.decreaseOperations(-10);
        assertEquals(1234, unresolved.getOperationsRemaining());
        NBTTagCompound rewritten = unresolved.writeToNBT();
        assertEquals(raw.getString("vein"), rewritten.getString("vein"));
        assertEquals(42, rewritten.getInteger("fluidYield"));
        assertEquals(1234, rewritten.getInteger("operationsRemaining"));

        BedrockFluidDepositDefinition restoredDef = BedrockFluidDepositBuilder
                .definitionBuilder("OVERWORLD/MISSING_OIL").fluid(testFluid).weight(10).build();
        FluidVeinWorldEntry resolved = FluidVeinWorldEntry.readFromNBT(rewritten);
        assertSame(restoredDef, resolved.getDefinition());
        resolved.decreaseOperations(34);
        assertEquals(1200, resolved.getOperationsRemaining());
        assertEquals("OVERWORLD/MISSING_OIL", resolved.writeToNBT().getString("vein"));
    }

    @Test
    void emptyOrMissingVeinTagStaysOmittedAndDecreaseGuardsNonPositiveAmounts() {
        NBTTagCompound noVein = new NBTTagCompound();
        noVein.setInteger("fluidYield", 7);
        noVein.setInteger("operationsRemaining", 20);
        assertFalse(FluidVeinWorldEntry.readFromNBT(noVein).writeToNBT().hasKey("vein"));

        NBTTagCompound emptyVein = noVein.copy();
        emptyVein.setString("vein", "");
        FluidVeinWorldEntry entry = FluidVeinWorldEntry.readFromNBT(emptyVein);
        assertFalse(entry.writeToNBT().hasKey("vein"));
        entry.decreaseOperations(0);
        entry.decreaseOperations(-5);
        assertEquals(20, entry.getOperationsRemaining());
        entry.decreaseOperations(25);
        assertEquals(0, entry.getOperationsRemaining());
        entry.setOperationsRemaining(99);
        assertEquals(99, entry.getOperationsRemaining());
    }

    @Test
    void saveDataReadHandlesVersionBranchesAndClearsStaleCache() {
        BedrockFluidVeinSaveData data = new BedrockFluidVeinSaveData(BedrockFluidVeinSaveData.DATA_NAME);
        ChunkPosDimension staleKey = new ChunkPosDimension(9, 9, 9);
        BedrockFluidVeinHandler.veinCache.put(staleKey, new FluidVeinWorldEntry(null, 1, 1));
        NBTTagCompound emptyNoVer = new NBTTagCompound();
        emptyNoVer.setTag("veinInfo", new NBTTagList());
        data.readFromNBT(emptyNoVer);
        assertTrue(BedrockFluidVeinHandler.veinCache.isEmpty());
        assertEquals(BedrockFluidVeinHandler.MAX_FLUID_SAVE_DATA_VERSION, BedrockFluidVeinHandler.saveDataVersion);

        NBTTagList list = sampleVeinListTag();
        NBTTagCompound nonEmptyNoVer = new NBTTagCompound();
        nonEmptyNoVer.setTag("veinInfo", list);
        data.readFromNBT(nonEmptyNoVer);
        assertEquals(1, BedrockFluidVeinHandler.saveDataVersion);
        assertEquals(1, BedrockFluidVeinHandler.veinCache.size());
        assertEquals("nether/missing_lava",
                BedrockFluidVeinHandler.veinCache.get(new ChunkPosDimension(-1, 2, -3)).writeToNBT().getString("vein"));

        NBTTagCompound explicitVer = new NBTTagCompound();
        explicitVer.setInteger("version", 2);
        explicitVer.setTag("veinInfo", list);
        data.readFromNBT(explicitVer);
        assertEquals(2, BedrockFluidVeinHandler.saveDataVersion);
    }

    private static NBTTagList sampleVeinListTag() {
        NBTTagList list = new NBTTagList();
        NBTTagCompound bad = new NBTTagCompound();
        bad.setInteger("dimension", 0);
        list.appendTag(bad);
        NBTTagCompound valid = new ChunkPosDimension(-1, 2, -3).writeToNBT();
        NBTTagCompound info = new NBTTagCompound();
        info.setString("vein", "nether/missing_lava");
        info.setInteger("fluidYield", 88);
        info.setInteger("operationsRemaining", 777);
        valid.setTag("info", info);
        list.appendTag(valid);
        return list;
    }

    @Test
    void saveDataWriteSkipsNullEntriesAndRespectsSetInstanceAndDirty() {
        BedrockFluidVeinSaveData data = new BedrockFluidVeinSaveData(BedrockFluidVeinSaveData.DATA_NAME);
        BedrockFluidDepositDefinition def = BedrockFluidDepositBuilder
                .definitionBuilder("ut/oil").fluid(testFluid).weight(10).build();
        ChunkPosDimension key = new ChunkPosDimension(0, -1, 4);
        BedrockFluidVeinHandler.veinCache.put(key, new FluidVeinWorldEntry(def, 55, 444));
        BedrockFluidVeinHandler.veinCache.put(null, new FluidVeinWorldEntry(def, 1, 1));
        BedrockFluidVeinHandler.veinCache.put(new ChunkPosDimension(0, 9, 9), null);
        BedrockFluidVeinHandler.saveDataVersion = 2;

        NBTTagCompound saved = data.writeToNBT(new NBTTagCompound());
        assertEquals(2, saved.getInteger("version"));
        assertEquals(1, saved.getTagList("veinInfo", 10).tagCount());
        assertTrue(saved.getTagList("veinInfo", 10).getCompoundTagAt(0).getCompoundTag("info").hasKey("vein"));

        BedrockFluidVeinSaveData.setInstance(data);
        BedrockFluidVeinSaveData.setDirty();
        assertEquals(FMLCommonHandler.instance().getEffectiveSide() == Side.SERVER, data.isDirty());
        BedrockFluidVeinSaveData.clearWorld();
        assertTrue(BedrockFluidVeinHandler.veinCache.isEmpty());
    }

    @Test
    void clearWorldInvalidatesCachedTotalWeight() {
        WorldProviderSurface provider = new WorldProviderSurface();
        provider.setDimension(0);
        BedrockFluidDepositDefinition a = BedrockFluidDepositBuilder
                .definitionBuilder("ut/cw_a").fluid(testFluid).weight(10).build();
        assertEquals(10, BedrockFluidVeinHandler.getTotalWeight(provider, Biomes.PLAINS));
        BedrockFluidDepositDefinition b = new BedrockFluidDepositDefinition("ut/cw_b");
        BedrockFluidVeinHandler.veinList.put(a, 10);
        BedrockFluidVeinHandler.veinList.put(b, 25);
        BedrockFluidVeinSaveData.clearWorld();
        assertEquals(35, BedrockFluidVeinHandler.getTotalWeight(provider, Biomes.PLAINS));
    }
}
