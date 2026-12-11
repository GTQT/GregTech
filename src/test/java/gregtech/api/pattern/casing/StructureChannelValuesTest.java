package gregtech.api.pattern.casing;

import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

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
}
