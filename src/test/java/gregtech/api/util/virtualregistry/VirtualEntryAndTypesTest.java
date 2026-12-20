package gregtech.api.util.virtualregistry;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VirtualEntryAndTypesTest {

    private static final AtomicInteger SEQ = new AtomicInteger();

    @Test
    void virtualEntryValidatesColorsChannelNamesAndDescriptions() {
        assertTrue(VirtualEntry.isDisabledColor(0xFFFFFFFF));
        assertFalse(VirtualEntry.isDisabledColor((String) null));
        assertFalse(VirtualEntry.isValidHexColor(null));
        assertFalse(VirtualEntry.isValidHexColor("1234567"));
        assertFalse(VirtualEntry.isValidHexColor("GGGGGGGG"));
        assertFalse(VirtualEntry.isValidHexColor("0000000/"));
        assertTrue(VirtualEntry.isValidHexColor("00aaFF12"));
        assertFalse(VirtualEntry.isCanonicalHexColor(null));
        assertFalse(VirtualEntry.isCanonicalHexColor("123"));
        assertFalse(VirtualEntry.isCanonicalHexColor("00aaFF12"));
        assertTrue(VirtualEntry.isCanonicalHexColor("00AAFF12"));
        assertEquals(0x00AAFF12, VirtualEntry.parseColorStrict("00aaFF12"));
        assertThrows(IllegalArgumentException.class, () -> VirtualEntry.parseColorStrict("bad"));
    }

    @Test
    void virtualEntryValidatesChannelNamesAndDescriptions() {
        assertTrue(VirtualEntry.isDisabledChannelName(null));
        assertTrue(VirtualEntry.isDisabledChannelName(""));
        assertFalse(VirtualEntry.isDisabledChannelName("plain"));
        assertTrue(VirtualEntry.isDisabledChannelName("FFFFFFFF"));
        assertTrue(VirtualEntry.isDisabledChannelName("pipe#ffffffff"));
        assertNull(VirtualEntry.canonicalizeChannelName(null));
        assertNull(VirtualEntry.canonicalizeChannelName(""));
        assertNull(VirtualEntry.canonicalizeChannelName("FFFFFFFF"));
        assertEquals("pipe#00AAFF12", VirtualEntry.canonicalizeChannelName("pipe#00aaFF12"));
        assertEquals("plain", VirtualEntry.canonicalizeChannelName("plain"));
        assertNull(VirtualEntry.canonicalizeChannelName("pipe#bad"));
        assertNull(VirtualEntry.canonicalizeChannelName("pipe#FFFFFFFF"));
        assertFalse(VirtualEntry.isValidDescription(null));
        assertTrue(VirtualEntry.isValidDescription("ok"));
    }

    @Test
    void virtualEntryGuardsDescriptionsAndFlexibleColorParsing() {
        VirtualChest chest = new VirtualChest();
        assertThrows(IllegalArgumentException.class, () -> chest.setColor((String) null));
        assertThrows(IllegalArgumentException.class, () -> chest.setColor(""));
        assertThrows(IllegalArgumentException.class, () -> chest.setColor("123456789"));
        assertThrows(IllegalArgumentException.class, () -> chest.setColor("0000GG00"));
        chest.setDescription(null);
        assertEquals("", chest.getDescription());
        StringBuilder tooLong = new StringBuilder();
        for (int i = 0; i < 129; i++) tooLong.append('a');
        assertThrows(IllegalArgumentException.class, () -> chest.setDescription(tooLong.toString()));
        chest.setColor(0x00112233);
        chest.deserializeNBT(new NBTTagCompound());
        assertEquals(VirtualEntry.DEFAULT_COLOR_INT, chest.getColor());
        assertEquals("", chest.getDescription());
        assertNotNull(new VirtualChest().getType());
        assertFalse(VirtualEntry.isValidDescription(tooLong.toString()));
    }

    @Test
    void virtualEntryMutatorsMetadataListenerAndNbtWork() {
        VirtualChest chest = new VirtualChest();
        int[] metaHits = { 0 };
        chest.setMetadataChangeListener(() -> metaHits[0]++);
        chest.setColor("00ff00");
        assertEquals("0000FF00", chest.getColorStr());
        assertThrows(IllegalArgumentException.class, () -> chest.setColor("zzzz"));
        chest.setDescription("alpha");
        chest.setDescription("alpha");
        assertEquals(1, metaHits[0]);
        assertEquals(1, chest.getDescriptionRevision());
        chest.assignEntryId(7L);
        assertEquals(7L, chest.getEntryId());
        NBTTagCompound tag = chest.serializeNBT();
        VirtualChest copy = new VirtualChest();
        copy.deserializeNBT(tag);
        assertEquals(chest, copy);
        assertEquals(chest.hashCode(), copy.hashCode());
        assertEquals("alpha", copy.getDescription());
        copy.invalidate();
        assertTrue(copy.isInvalidated());
        copy.setColor(0x12345678);
        assertEquals(chest.getColor(), copy.getColor());
        copy.setDescription("ignored");
        assertEquals("alpha", copy.getDescription());
        assertNotEquals(chest, null);
        assertNotEquals(chest, "x");
    }

    @Test
    void entryTypesAndDisabledItemHandlerRespectContracts() {
        ResourceLocation rl = new ResourceLocation("gregtech", "test_entry_" + SEQ.incrementAndGet());
        EntryTypes<VirtualChest> added = EntryTypes.addEntryType(rl, VirtualChest::new);
        assertSame(added, EntryTypes.fromLocation(rl.toString()));
        assertSame(added, EntryTypes.fromString(rl.getPath()));
        assertEquals(rl.toString(), added.toString());
        assertNotNull(added.createInstance(new VirtualChest().serializeNBT()));
        EntryTypes.addEntryType(rl, VirtualChest::new);
        assertEquals(VirtualChest.DEFAULT_SIZE, DisabledItemHandler.INSTANCE.getSlots());
        assertTrue(DisabledItemHandler.INSTANCE.getStackInSlot(0).isEmpty());
        assertEquals(0, DisabledItemHandler.INSTANCE.getSlotLimit(0));
        assertFalse(DisabledItemHandler.INSTANCE.isItemValid(0, net.minecraft.item.ItemStack.EMPTY));
        assertTrue(DisabledItemHandler.INSTANCE.extractItem(0, 1, false).isEmpty());
    }

    @Property
    void formatAndParseColorRoundTripAllInts(@ForAll int color) {
        String hex = VirtualEntry.formatColor(color);
        assertTrue(VirtualEntry.isCanonicalHexColor(hex));
        assertEquals(color, VirtualEntry.parseColorStrict(hex));
    }
}
