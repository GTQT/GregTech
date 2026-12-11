package gregtech.common.command.wireless;

import net.minecraft.command.CommandException;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WirelessAmountTest {

    @Test
    void addNeedsAPositiveIntegerButSetCanResetTheNetwork() throws CommandException {
        BigInteger large = BigInteger.ONE.shiftLeft(256);
        assertEquals(large, WirelessAmount.parse(large.toString(), true));
        assertEquals(large, WirelessAmount.parse("+" + large, false));
        assertEquals(BigInteger.ONE, WirelessAmount.parse("001", false));
        assertEquals(BigInteger.ZERO, WirelessAmount.parse("0", true));
        assertEquals("Amount must be positive.",
                assertThrows(CommandException.class, () -> WirelessAmount.parse("0", false)).getMessage());
        assertEquals("Amount cannot be negative.",
                assertThrows(CommandException.class, () -> WirelessAmount.parse("-1", true)).getMessage());
        for (String invalid : new String[] { "", "-1", "1.1", "1e9", " 2", "0xff" }) {
            assertThrows(CommandException.class, () -> WirelessAmount.parse(invalid, true));
            assertThrows(CommandException.class, () -> WirelessAmount.parse(invalid, false));
        }
    }
}
