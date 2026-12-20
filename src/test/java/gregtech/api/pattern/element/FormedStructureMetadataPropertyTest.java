package gregtech.api.pattern.element;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FormedStructureMetadataPropertyTest {

    @Property(tries = 100)
    void packedBlockPosRepeatsAndChannelsRoundTripThroughNbt(
            @ForAll @IntRange(min = -30_000_000, max = 30_000_000) int x,
            @ForAll @IntRange(min = -2048, max = 2047) int y,
            @ForAll @IntRange(min = -30_000_000, max = 30_000_000) int z,
            @ForAll @Size(max = 5) List<@IntRange(min = 0, max = 100) Integer> reps,
            @ForAll @IntRange(min = -100, max = 100) int channelValue) {
        int[] repArr = reps.stream().mapToInt(Integer::intValue).toArray();
        BlockPos center = new BlockPos(x, y, z);
        FormedStructureMetadata original = new FormedStructureMetadata(
                Collections.singletonMap("piece", repArr),
                Collections.singletonMap("channel", channelValue),
                Collections.singletonMap("piece", center));

        NBTTagCompound tag = original.writeToNBT();
        FormedStructureMetadata restored = FormedStructureMetadata.readFromNBT(tag);

        assertEquals(original, restored);
        assertEquals(original.hashCode(), restored.hashCode());
        assertEquals(center, restored.getPieceCenter("piece"));
        assertEquals(channelValue, restored.getChannelValue("channel"));
    }
}
