package gregtech.api.worldgen.bedrockFluids;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.ChunkPos;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ChunkPosDimensionTest {

    @Test
    void equalsAndHashCodeCompareDimensionXAndZ() {
        ChunkPosDimension base = new ChunkPosDimension(0, 3, -5);
        ChunkPosDimension equal = new ChunkPosDimension(0, 3, -5);
        ChunkPosDimension diffDim = new ChunkPosDimension(1, 3, -5);
        ChunkPosDimension diffX = new ChunkPosDimension(0, 4, -5);
        ChunkPosDimension diffZ = new ChunkPosDimension(0, 3, -4);

        assertEquals(base, base);
        assertEquals(base, equal);
        assertEquals(base.hashCode(), equal.hashCode());
        assertNotEquals(base, null);
        assertNotEquals(base, new ChunkPos(3, -5));
        assertNotEquals(base, diffDim);
        assertNotEquals(base, diffX);
        assertNotEquals(base, diffZ);
        assertNotEquals(base.hashCode(), diffDim.hashCode());
    }

    @Test
    void toStringFormatsDimensionAndChunkCoordinates() {
        assertEquals("[dim:-1; 12, -34]", new ChunkPosDimension(-1, 12, -34).toString());
        assertEquals("[dim:0; 0, 0]", new ChunkPosDimension(0, 0, 0).toString());
    }

    @Test
    void writeAndReadNbtRoundTripNegativeAndExtremeCoordinates() {
        ChunkPosDimension original = new ChunkPosDimension(-41, Integer.MIN_VALUE, Integer.MAX_VALUE);
        NBTTagCompound tag = original.writeToNBT();
        assertEquals(-41, tag.getInteger("dimension"));
        assertEquals(Integer.MIN_VALUE, tag.getInteger("x"));
        assertEquals(Integer.MAX_VALUE, tag.getInteger("z"));

        ChunkPosDimension restored = ChunkPosDimension.readFromNBT(tag);
        assertEquals(original, restored);
        assertEquals(original.dimension, restored.dimension);
    }

    @Test
    void readFromNbtReturnsNullWhenAnyKeyMissingOrWrongTagType() {
        NBTTagCompound complete = new ChunkPosDimension(0, 1, 2).writeToNBT();
        String[] keys = { "dimension", "x", "z" };
        for (String key : keys) {
            NBTTagCompound missing = complete.copy();
            missing.removeTag(key);
            assertNull(ChunkPosDimension.readFromNBT(missing));

            NBTTagCompound wrongType = complete.copy();
            wrongType.setString(key, "1");
            assertNull(ChunkPosDimension.readFromNBT(wrongType));
        }
    }
}
