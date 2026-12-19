package gregtech.api.metatileentity;

import gregtech.api.metatileentity.MachineBlockHighlighter.PacketMachineHighlight;

import net.minecraft.network.PacketBuffer;
import net.minecraft.util.math.BlockPos;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MachineBlockHighlighterPacketTest {

    @Test
    void encodeDecodeRoundTripsPositiveAndNegativeBlockPos() {
        BlockPos[] positions = {
                new BlockPos(0, 0, 0),
                new BlockPos(123, 64, -456),
                new BlockPos(-100000, 255, 100000)
        };

        for (BlockPos expected : positions) {
            PacketBuffer first = new PacketBuffer(Unpooled.buffer());
            new PacketMachineHighlight(expected).encode(first);
            PacketMachineHighlight decoded = new PacketMachineHighlight();
            decoded.decode(first);
            assertEquals(0, first.readableBytes());

            PacketBuffer second = new PacketBuffer(Unpooled.buffer());
            decoded.encode(second);
            assertEquals(expected, second.readBlockPos());
            assertEquals(0, second.readableBytes());
        }
    }
}
