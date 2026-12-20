package gregtech.api.pattern.casing;

import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StructureChannelValuesTest {

    @Test
    void knownChannelsRoundTripAndUnknownChannelsAreSkipped() {
        Map<String, Integer> requested = new LinkedHashMap<>();
        requested.put("structure_width", 19);
        requested.put("no_hatch", 1);
        requested.put("unknown_channel", 5);
        StructureChannelValues channels = StructureChannelValues.fromMap(requested);
        NBTTagCompound nbt = channels.toNBT();
        nbt.setInteger("unknown_channel", 47);
        StructureChannelValues restored = StructureChannelValues.fromNBT(nbt);
        assertEquals(channels, restored);
        assertEquals(channels.hashCode(), restored.hashCode());
        assertEquals(2, restored.size());
        assertTrue(restored.isNoHatch());
        assertEquals(19, restored.getValue(GTStructureChannels.STRUCTURE_WIDTH));
    }

    @Test
    void readOnlyViewTracksWritesAndCopyStaysIndependent() {
        StructureChannelValues channels = new StructureChannelValues();
        StructureChannelValues view = channels.unmodifiableView();
        StructureChannelValues copy = channels.copy();
        channels.setValue(GTStructureChannels.NO_HATCH, 2);
        assertFalse(view.isNoHatch());
        assertNotEquals(copy, view);
        assertThrows(UnsupportedOperationException.class, view::clear);
        assertThrows(UnsupportedOperationException.class,
                () -> view.getEntries().put(GTStructureChannels.NO_HATCH, 1));
        channels.setValue(GTStructureChannels.NO_HATCH, 1);
        assertTrue(view.isNoHatch());
        assertFalse(copy.isNoHatch());
    }

    @Test
    void customChannelKeepsItsRegisteredNameAndDerivesTheTooltipKey() {
        StructureChannel custom = new SimpleStructureChannel("testmod.heating_coil");

        assertEquals("testmod.heating_coil", custom.getName());
        assertEquals("gregtech.structure_channel.testmod.heating_coil", custom.getDefaultTooltip());
    }

    @Test
    void fromMapAndFromNbtSkipNullZeroAndCorruptValues() {
        Map<String, Integer> requested = new LinkedHashMap<>();
        requested.put("structure_width", null);
        requested.put("structure_height", 0);
        requested.put("no_hatch", 1);
        StructureChannelValues fromMap = StructureChannelValues.fromMap(requested);
        assertEquals(1, fromMap.size());
        assertFalse(fromMap.hasValue(GTStructureChannels.STRUCTURE_HEIGHT));

        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setString("structure_width", "corrupt");
        nbt.setInteger("structure_height", 0);
        nbt.setByte("no_hatch", (byte) 1);
        StructureChannelValues fromNbt = StructureChannelValues.fromNBT(nbt);
        assertEquals(fromMap, fromNbt);
        assertEquals(1, fromNbt.toMap().size());
        fromNbt.clear();
        assertEquals(0, fromNbt.size());
    }

    @Test
    void simpleStructureChannelEqualityIsSymmetricAndRejectsBlankNames() {
        StructureChannel a = new SimpleStructureChannel("structure_width");
        StructureChannel b = new SimpleStructureChannel("structure_width");
        StructureChannel c = new SimpleStructureChannel("structure_height");
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotEquals(a, c);
        assertNotEquals(a, GTStructureChannels.STRUCTURE_WIDTH);
        assertNotEquals(GTStructureChannels.STRUCTURE_WIDTH, a);
        assertThrows(IllegalArgumentException.class, () -> new SimpleStructureChannel(""));
        assertThrows(IllegalArgumentException.class, () -> new SimpleStructureChannel(null));
    }

    @Test
    void emptyAndNullInputsToStringAndEqualityBranches() {
        assertTrue(StructureChannelValues.fromMap(null).isEmpty());
        assertTrue(StructureChannelValues.fromMap(Collections.emptyMap()).isEmpty());
        assertTrue(StructureChannelValues.fromMap(Collections.singletonMap((String) null, 1)).isEmpty());
        assertTrue(StructureChannelValues.fromNBT(null).isEmpty());
        assertTrue(StructureChannelValues.fromNBT(new NBTTagCompound()).isEmpty());

        StructureChannelValues vals = new StructureChannelValues();
        assertEquals("StructureChannelValues{}", vals.toString());
        vals.setValue(GTStructureChannels.NO_HATCH, 1);
        vals.setValue(GTStructureChannels.STRUCTURE_WIDTH, 5);
        assertFalse(vals.isEmpty());
        assertEquals("StructureChannelValues{no_hatch=1, structure_width=5}", vals.toString());
        assertEquals(vals, vals);
        assertNotEquals(vals, "other");
        vals.setValue(GTStructureChannels.NO_HATCH, 0);
        assertFalse(vals.hasValue(GTStructureChannels.NO_HATCH));
        assertEquals(0, vals.getValue(GTStructureChannels.NO_HATCH));
    }
}
