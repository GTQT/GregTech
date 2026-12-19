package gregtech.api.worldgen.bedrockOres;

import gregtech.api.worldgen.bedrockFluids.ChunkPosDimension;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.relauncher.Side;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BedrockOreRegistryAndSaveDataTest {

    private Map<VeinType, Integer> prevVeins;
    private Map<ChunkPosDimension, OreVeinHandler.OreVeinWorldEntry> prevCache;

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
        BedrockOreVeinSaveData.clearWorld();
        OreVeinHandler.veinList.clear();
        OreVeinHandler.veinList.putAll(prevVeins);
        OreVeinHandler.veinCache.clear();
        OreVeinHandler.veinCache.putAll(prevCache);
        OreVeinHandler.recalculateChances();
    }

    @Test
    void oreEntryValidatesWeightFormatsToStringAndRoundTripsNbt() {
        assertThrows(IllegalArgumentException.class, () -> new OreEntry("iron", 0));
        assertThrows(IllegalArgumentException.class, () -> new OreEntry("iron", -3));
        OreEntry entry = new OreEntry("minecraft:iron_ore", 12);
        assertEquals("minecraft:iron_ore×12", entry.toString());

        NBTTagCompound tag = entry.writeToNBT();
        OreEntry restored = OreEntry.readFromNBT(tag);
        assertEquals("minecraft:iron_ore", restored.oreName);
        assertEquals(12, restored.weight);
    }

    @Test
    void veinTypeConfiguresAllPropertiesAndDimensionWhitelist() {
        VeinType type = new VeinType("ut_type")
                .addOre("minecraft:iron_ore", 30)
                .setOreTypeRange(1, 3)
                .setWeight(25)
                .setYield(3, 9)
                .setMaxOperations(500)
                .setDepletionChance(15)
                .setDepletionAmount(4)
                .setDepletedYield(0.35);
        assertTrue(type.isAllowedInDimension(0));
        assertTrue(type.isAllowedInDimension(-1));
        type.addDimension(0).addDimension(42);
        assertTrue(type.isAllowedInDimension(0));
        assertTrue(type.isAllowedInDimension(42));
        assertFalse(type.isAllowedInDimension(-1));
        assertEquals(2, type.getAllowedDimensions().size());
        assertEquals(1, type.getOrePool().size());
        assertEquals(1, type.getMinOreTypes());
        assertEquals(3, type.getMaxOreTypes());
        assertEquals(25, type.getWeight());
        assertEquals(3, type.getMinYield());
        assertEquals(9, type.getMaxYield());
        assertEquals(500, type.getMaxOperations());
        assertEquals(15, type.getDepletionChance());
        assertEquals(4, type.getDepletionAmount());
        assertEquals(0.35, type.getDepletedYield());
    }

    @Test
    void veinRegistryRegistersQueriesRejectsDuplicatesAndCopiesList() {
        String id = "ut_registry_only_77001";
        VeinType existing = VeinRegistry.get(id);
        int before = VeinRegistry.size();
        if (existing == null) {
            existing = new VeinType(id).addDimension(77001);
            VeinRegistry.register(existing);
            assertEquals(before + 1, VeinRegistry.size());
        }
        VeinType target = existing;
        assertTrue(VeinRegistry.size() > 0);
        assertSame(target, VeinRegistry.get(id));
        assertNull(VeinRegistry.get("ut_registry_absent"));
        assertTrue(VeinRegistry.getAll().contains(target));
        assertThrows(UnsupportedOperationException.class, () -> VeinRegistry.getAll().add(new VeinType("x")));
        List<VeinType> copy = VeinRegistry.getList();
        assertTrue(copy.contains(target));
        copy.clear();
        assertTrue(VeinRegistry.getAll().contains(target));
        assertThrows(IllegalStateException.class, () -> VeinRegistry.register(new VeinType(id)));
    }

    @Test
    void saveDataReadWriteSkipsInvalidEntriesAndUpdatesDirtyState() {
        BedrockOreVeinSaveData data = new BedrockOreVeinSaveData(BedrockOreVeinSaveData.DATA_NAME);
        OreVeinHandler.OreVeinWorldEntry entry = new OreVeinHandler.OreVeinWorldEntry(
                null, Collections.singletonList(new OreEntry("minecraft:iron_ore", 5)), 8, 90);
        ChunkPosDimension key = new ChunkPosDimension(0, -2, 3);
        OreVeinHandler.veinCache.put(key, entry);
        OreVeinHandler.veinCache.put(null, entry);
        OreVeinHandler.veinCache.put(new ChunkPosDimension(0, 4, 4), null);

        NBTTagCompound saved = data.writeToNBT(new NBTTagCompound());
        NBTTagList list = saved.getTagList("veinInfo", 10);
        assertEquals(1, list.tagCount());
        NBTTagCompound bad = new NBTTagCompound();
        bad.setInteger("x", 1);
        list.appendTag(bad);

        OreVeinHandler.veinCache.put(new ChunkPosDimension(9, 9, 9), entry);
        data.readFromNBT(saved);
        assertEquals(1, OreVeinHandler.veinCache.size());
        assertEquals(90, OreVeinHandler.veinCache.get(key).getOperationsRemaining());

        BedrockOreVeinSaveData.setInstance(data);
        BedrockOreVeinSaveData.setDirty();
        assertEquals(FMLCommonHandler.instance().getEffectiveSide() == Side.SERVER, data.isDirty());
        BedrockOreVeinSaveData.clearWorld();
        assertTrue(OreVeinHandler.veinCache.isEmpty());
    }

    @Test
    void clearWorldInvalidatesCachedTotalWeight() {
        VeinType a = new VeinType("ut_ore_cw_a").addDimension(77005).setWeight(10);
        VeinType b = new VeinType("ut_ore_cw_b").addDimension(77005).setWeight(25);
        OreVeinHandler.veinList.put(a, 10);
        assertEquals(10, OreVeinHandler.getTotalWeight(77005));
        OreVeinHandler.veinList.put(b, 25);
        BedrockOreVeinSaveData.clearWorld();
        assertEquals(35, OreVeinHandler.getTotalWeight(77005));
    }
}
