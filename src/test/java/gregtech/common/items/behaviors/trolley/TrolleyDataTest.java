package gregtech.common.items.behaviors.trolley;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class TrolleyDataTest {

    @Test
    void parseRegistryName_acceptsValidNamespacedId() {
        NBTTagCompound stored = new NBTTagCompound();
        stored.setString(TrolleyData.REGISTRY_NAME, "gregtech:machine");

        assertEquals(new ResourceLocation("gregtech", "machine"), TrolleyData.parseRegistryName(stored));
    }

    @Test
    void parseRegistryName_rejectsMissingOrMalformedValues() {
        assertNull(TrolleyData.parseRegistryName(null));
        assertNull(TrolleyData.parseRegistryName(new NBTTagCompound()));

        NBTTagCompound wrongType = new NBTTagCompound();
        wrongType.setInteger(TrolleyData.REGISTRY_NAME, 123);
        assertNull(TrolleyData.parseRegistryName(wrongType));

        String[] invalid = { "", "machine", ":machine", "gregtech:" };
        for (String raw : invalid) {
            NBTTagCompound stored = new NBTTagCompound();
            stored.setString(TrolleyData.REGISTRY_NAME, raw);
            assertNull(TrolleyData.parseRegistryName(stored), "Should reject: " + raw);
        }
    }

    @Test
    void getBlockStateTag_supportsNestedAndLegacyFlatFormats() {
        NBTTagCompound nestedState = new NBTTagCompound();
        nestedState.setString("Name", "gregtech:machine");
        NBTTagCompound nestedStored = new NBTTagCompound();
        nestedStored.setTag(TrolleyData.BLOCK_STATE, nestedState);
        assertSame(nestedState, TrolleyData.getBlockStateTag(nestedStored));

        NBTTagCompound legacyStored = new NBTTagCompound();
        legacyStored.setString("Name", "gregtech:machine");
        assertSame(legacyStored, TrolleyData.getBlockStateTag(legacyStored));
    }

    @Test
    void getBlockStateTag_rejectsIncompleteStateTags() {
        assertNull(TrolleyData.getBlockStateTag(null));
        assertNull(TrolleyData.getBlockStateTag(new NBTTagCompound()));

        NBTTagCompound nestedMissingName = new NBTTagCompound();
        nestedMissingName.setTag(TrolleyData.BLOCK_STATE, new NBTTagCompound());
        assertNull(TrolleyData.getBlockStateTag(nestedMissingName));
    }
}
