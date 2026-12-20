package gregtech.api.pattern.casing;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.minecraft.nbt.NBTTagCompound;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class StructureChannelValuesPropertyTest {

    @Provide
    Arbitrary<Map<String, Integer>> channelMaps() {
        Arbitrary<String> keys = Arbitraries.of(
                GTStructureChannels.STRUCTURE_WIDTH.getName(),
                GTStructureChannels.STRUCTURE_HEIGHT.getName(),
                GTStructureChannels.STRUCTURE_LENGTH.getName(),
                GTStructureChannels.NO_HATCH.getName(),
                GTStructureChannels.BATTERY.getName(),
                "unknown_ignored");
        Arbitrary<Integer> vals = Arbitraries.integers().between(-5, 20).injectNull(0.15);
        return Arbitraries.maps(keys, vals).ofMaxSize(8);
    }

    @Property(tries = 100)
    void canonicalRoundTripDropsZeroNullAndUnknownChannels(
            @ForAll("channelMaps") Map<String, Integer> raw) {
        StructureChannelValues fromMap = StructureChannelValues.fromMap(raw);
        NBTTagCompound nbt = fromMap.toNBT();
        StructureChannelValues fromNbt = StructureChannelValues.fromNBT(nbt);

        assertEquals(fromMap, fromNbt);
        assertEquals(fromMap.hashCode(), fromNbt.hashCode());
        assertEquals(fromMap.toMap(), fromNbt.toMap());
        for (Map.Entry<StructureChannel, Integer> entry : fromMap.getEntries().entrySet()) {
            assertFalse(entry.getValue() == null || entry.getValue() == 0);
        }
        Map<String, Integer> filtered = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : raw.entrySet()) {
            if (entry.getValue() != null && entry.getValue() != 0
                    && !"unknown_ignored".equals(entry.getKey())) {
                filtered.put(entry.getKey(), entry.getValue());
            }
        }
        assertEquals(filtered.size(), fromNbt.size());
    }
}
