package gregtech.common.items.behaviors.spray;

import net.minecraft.network.PacketBuffer;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CreativeSprayPayloadTest {

    @ParameterizedTest
    @CsvSource({ "0,0,0,true", "0,1,0,false", "1,3,0,false", "1,4,255,true", "1,5,0,false",
            "2,0,0,false", "2,1,0,true", "2,1,15,true", "2,1,16,false", "2,1,255,false", "2,2,0,false",
            "-1,0,0,false", "3,1,1,false" })
    void validateActionWithoutConsumingPayload(int action, int length, int first, boolean expected) {
        PacketBuffer buffer = new PacketBuffer(Unpooled.buffer());
        try {
            buffer.writeByte(99);
            if (length > 0) buffer.writeByte(first).writeZero(length - 1);
            buffer.readByte();
            assertEquals(expected, CreativeSprayBehavior.validPayload(action, buffer));
            assertEquals(length, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }
}
