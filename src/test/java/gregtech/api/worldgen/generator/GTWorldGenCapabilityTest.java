package gregtech.api.worldgen.generator;

import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.INBTSerializable;
import net.minecraftforge.event.AttachCapabilitiesEvent;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class GTWorldGenCapabilityTest {

    @Test
    void nbtRoundTripPreservesDistinctBottomHeight() {
        GTWorldGenCapability cap = new GTWorldGenCapability();
        cap.setMaxHeight(72, 48);
        NBTTagCompound tag = cap.writeToNBT();
        assertEquals(72, tag.getInteger("H"));
        assertEquals(48, tag.getInteger("BH"));

        GTWorldGenCapability loaded = new GTWorldGenCapability();
        loaded.readFromNBT(tag);
        assertEquals(72, loaded.getMaxHeight());
        assertEquals(48, loaded.getMaxBottomHeight());
    }

    @Test
    void nbtOmitsZeroHeightAndEqualBottomHeightAndFallsBackOnRead() {
        GTWorldGenCapability zero = new GTWorldGenCapability();
        NBTTagCompound zeroTag = zero.writeToNBT();
        assertFalse(zeroTag.hasKey("H"));
        assertFalse(zeroTag.hasKey("BH"));

        GTWorldGenCapability equal = new GTWorldGenCapability();
        equal.setMaxHeight(64, 64);
        NBTTagCompound equalTag = equal.writeToNBT();
        assertEquals(64, equalTag.getInteger("H"));
        assertFalse(equalTag.hasKey("BH"));

        GTWorldGenCapability loaded = new GTWorldGenCapability();
        loaded.readFromNBT(equalTag);
        assertEquals(64, loaded.getMaxHeight());
        assertEquals(64, loaded.getMaxBottomHeight());
    }

    @Test
    void setFromFactoryAndStorageDelegateToCapabilityState() throws Exception {
        GTWorldGenCapability source = GTWorldGenCapability.FACTORY.call();
        source.setMaxHeight(90, 55);
        GTWorldGenCapability copy = new GTWorldGenCapability();
        copy.setFrom(source);
        assertEquals(90, copy.getMaxHeight());
        assertEquals(55, copy.getMaxBottomHeight());

        NBTTagCompound stored = (NBTTagCompound) GTWorldGenCapability.STORAGE.writeNBT(null, source, EnumFacing.UP);
        GTWorldGenCapability restored = new GTWorldGenCapability();
        GTWorldGenCapability.STORAGE.readNBT(null, restored, EnumFacing.DOWN, stored);
        assertEquals(90, restored.getMaxHeight());
        assertEquals(55, restored.getMaxBottomHeight());
    }

    @Test
    @SuppressWarnings("unchecked")
    void attachChunkCapabilitiesProvidesMatchingCapabilityAndSerializesNbt() {
        Capability<GTWorldGenCapability> previous = GTWorldGenCapability.CAPABILITY;
        try {
            GTWorldGenCapability.CAPABILITY = mock(Capability.class, org.mockito.Mockito.CALLS_REAL_METHODS);
            Chunk chunk = new Chunk(new LongDistanceTestWorld(false), 0, 0);
            AttachCapabilitiesEvent<Chunk> event = new AttachCapabilitiesEvent<>(Chunk.class, chunk);
            GTWorldGenCapability.attachChunkCapabilities(event);

            assertEquals(1, event.getCapabilities().size());
            ICapabilityProvider provider = event.getCapabilities().values().iterator().next();
            assertTrue(provider.hasCapability(GTWorldGenCapability.CAPABILITY, null));
            assertFalse(provider.hasCapability(null, null));
            assertNull(provider.getCapability(null, EnumFacing.NORTH));

            GTWorldGenCapability cap = provider.getCapability(GTWorldGenCapability.CAPABILITY, null);
            cap.setMaxHeight(80, 35);
            INBTSerializable<NBTTagCompound> serializable = (INBTSerializable<NBTTagCompound>) provider;
            NBTTagCompound tag = serializable.serializeNBT();
            cap.setMaxHeight(1, 2);
            serializable.deserializeNBT(tag);
            assertSame(cap, provider.getCapability(GTWorldGenCapability.CAPABILITY, EnumFacing.UP));
            assertEquals(80, cap.getMaxHeight());
            assertEquals(35, cap.getMaxBottomHeight());
        } finally {
            GTWorldGenCapability.CAPABILITY = previous;
        }
    }
}
