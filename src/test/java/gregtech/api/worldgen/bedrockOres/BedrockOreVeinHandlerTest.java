package gregtech.api.worldgen.bedrockOres;

import gregtech.api.modules.IModuleManager;
import gregtech.api.worldgen.bedrockFluids.ChunkPosDimension;
import gregtech.testutil.HeadlessServerWorld;
import gregtech.testutil.QueuedUnloadTestWorld;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BedrockOreVeinHandlerTest {

    private static final String REGISTERED_VEIN_ID = "ut_ore_handler_registered";
    private static IModuleManager prevModuleManager;
    private static VeinType registeredType;

    private Map<VeinType, Integer> prevVeins;
    private Map<ChunkPosDimension, OreVeinHandler.OreVeinWorldEntry> prevCache;

    @BeforeAll
    static void registerUniqueType() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        registeredType = VeinRegistry.get(REGISTERED_VEIN_ID);
        if (registeredType == null) {
            registeredType = new VeinType(REGISTERED_VEIN_ID)
                    .addDimension(77003)
                    .addOre("minecraft:iron_ore", 10)
                    .setYield(2, 2);
            VeinRegistry.register(registeredType);
        }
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
    void remoteWorldReturnsNullZeroOrEmptyAndDepleteIsNoOp() {
        QueuedUnloadTestWorld remote = new QueuedUnloadTestWorld(true);
        assertNull(OreVeinHandler.getOreVeinWorldEntry(remote, 0, 0));
        assertNull(OreVeinHandler.getVeinInChunk(remote, 0, 0));
        assertEquals(0, OreVeinHandler.getOreYield(remote, 0, 0));
        assertEquals(0, OreVeinHandler.getOperationsRemaining(remote, 0, 0));
        assertTrue(OreVeinHandler.getOresInChunk(remote, 0, 0).isEmpty());
        OreVeinHandler.depleteVein(remote, 0, 0, 5, true);
    }

    @Test
    void emptyVeinListAndEmptyPoolProduceValidZeroYieldEntries() {
        HeadlessServerWorld world = serverWorld();
        OreVeinHandler.OreVeinWorldEntry empty = OreVeinHandler.getOreVeinWorldEntry(world, 0, 0);
        assertNull(empty.getType());
        assertEquals(0, empty.getOreYield());
        assertEquals(0, empty.getOperationsRemaining());
        assertTrue(empty.getOres().isEmpty());
        OreVeinHandler.depleteVein(world, 0, 0, 10, false);

        OreVeinHandler.veinCache.clear();
        VeinType noOres = new VeinType("ut_empty_pool").setWeight(10).setYield(0, 0).setMaxOperations(50);
        OreVeinHandler.addOreDeposit(noOres);
        OreVeinHandler.OreVeinWorldEntry pooled = OreVeinHandler.getOreVeinWorldEntry(world, 0, 0);
        assertSame(noOres, pooled.getType());
        assertTrue(pooled.getOres().isEmpty());
        assertEquals(1, pooled.getOreYield());
        assertEquals(50, pooled.getOperationsRemaining());
    }

    @Test
    void weightedSelectionPoolsOresCachesChunkAndSkipsFilteredEntries() {
        VeinType filtered = new VeinType("ut_dim_other").setWeight(100).addDimension(99);
        VeinType disabled = new VeinType("ut_zero").setWeight(0);
        VeinType active = new VeinType("ut_active").setWeight(10).setOreTypeRange(2, 3)
                .setYield(4, 8).setMaxOperations(200)
                .addOre("minecraft:iron_ore", 60).addOre("minecraft:gold_ore", 20);
        OreVeinHandler.addOreDeposit(filtered);
        OreVeinHandler.addOreDeposit(disabled);
        OreVeinHandler.addOreDeposit(active);
        HeadlessServerWorld world = serverWorld();

        OreVeinHandler.OreVeinWorldEntry entry = OreVeinHandler.getOreVeinWorldEntry(world, 0, 0);
        assertSame(entry, OreVeinHandler.getOreVeinWorldEntry(world, 7, 7));
        assertSame(active, OreVeinHandler.getVeinInChunk(world, 0, 0));
        assertEquals(2, OreVeinHandler.getOresInChunk(world, 0, 0).size());
        int yield = OreVeinHandler.getOreYield(world, 0, 0);
        assertTrue(yield >= 4 && yield < 8);
        assertEquals(200, OreVeinHandler.getOperationsRemaining(world, 0, 0));
        assertThrows(UnsupportedOperationException.class, () -> entry.getOres().add(new OreEntry("x", 1)));
    }

    @Test
    void depleteVeinHandlesIgnoreFlagZeroHundredAndRandomChance() {
        VeinType always = new VeinType("ut_always").setWeight(10).setYield(5, 5)
                .setMaxOperations(100).setDepletionChance(100).setDepletionAmount(4);
        OreVeinHandler.addOreDeposit(always);
        HeadlessServerWorld world = serverWorld();
        OreVeinHandler.depleteVein(world, 0, 0, 10, true);
        assertEquals(90, OreVeinHandler.getOperationsRemaining(world, 0, 0));
        OreVeinHandler.depleteVein(world, 0, 0, 99, false);
        assertEquals(86, OreVeinHandler.getOperationsRemaining(world, 0, 0));

        VeinType never = new VeinType("ut_never").setDepletionChance(0).setDepletionAmount(5);
        OreVeinHandler.veinCache.put(new ChunkPosDimension(0, 1, 0),
                new OreVeinHandler.OreVeinWorldEntry(never, Collections.emptyList(), 5, 100));
        OreVeinHandler.depleteVein(world, 8, 0, 50, false);
        assertEquals(100, OreVeinHandler.getOperationsRemaining(world, 8, 0));

        VeinType half = new VeinType("ut_half").setDepletionChance(50).setDepletionAmount(1);
        OreVeinHandler.veinCache.put(new ChunkPosDimension(0, 2, 0),
                new OreVeinHandler.OreVeinWorldEntry(half, Collections.emptyList(), 5, 100));
        for (int i = 0; i < 60; i++) {
            OreVeinHandler.depleteVein(world, 16, 0, 0, false);
        }
        int remaining = OreVeinHandler.getOperationsRemaining(world, 16, 0);
        assertTrue(remaining > 40 && remaining < 100);
    }

    @Test
    void worldEntryNbtResolvesRegisteredTypeAndPreservesCorruptEntries() {
        OreVeinHandler.OreVeinWorldEntry valid = new OreVeinHandler.OreVeinWorldEntry(
                registeredType, Collections.singletonList(new OreEntry("minecraft:iron_ore", 10)), 5, 40);
        NBTTagCompound saved = valid.writeToNBT();
        assertEquals(REGISTERED_VEIN_ID, saved.getString("veinTypeId"));
        OreVeinHandler.OreVeinWorldEntry restored = OreVeinHandler.OreVeinWorldEntry.readFromNBT(saved);
        assertSame(registeredType, restored.getType());

        NBTTagCompound unknownId = saved.copy();
        unknownId.setString("veinTypeId", "ut_does_not_exist");
        assertEquals(unknownId, OreVeinHandler.OreVeinWorldEntry.readFromNBT(unknownId).writeToNBT());

        NBTTagCompound emptyOres = saved.copy();
        emptyOres.setTag("ores", new NBTTagList());
        assertEquals(emptyOres, OreVeinHandler.OreVeinWorldEntry.readFromNBT(emptyOres).writeToNBT());

        NBTTagCompound badName = saved.copy();
        badName.getTagList("ores", 10).getCompoundTagAt(0).setString("name", "");
        assertEquals(badName, OreVeinHandler.OreVeinWorldEntry.readFromNBT(badName).writeToNBT());

        NBTTagCompound badType = saved.copy();
        badType.setInteger("ores", 5);
        assertEquals(badType, OreVeinHandler.OreVeinWorldEntry.readFromNBT(badType).writeToNBT());
    }

    private static HeadlessServerWorld serverWorld() {
        HeadlessServerWorld world = new HeadlessServerWorld();
        world.provider.setWorld(world);
        return world;
    }
}
