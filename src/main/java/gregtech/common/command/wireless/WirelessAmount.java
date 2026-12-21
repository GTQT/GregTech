package gregtech.common.command.wireless;

import net.minecraft.command.CommandException;

import java.math.BigInteger;

final class WirelessAmount {

    private WirelessAmount() {}

    static BigInteger parse(String input, boolean allowZero) throws CommandException {
        if (input == null) {
            throw new CommandException("Invalid amount: null");
        }
        BigInteger amount;
        try {
            amount = new BigInteger(input);
        } catch (NumberFormatException e) {
            throw new CommandException("Invalid amount: " + input);
        }
        if (amount.signum() < 0 || (!allowZero && amount.signum() == 0)) {
            throw new CommandException(allowZero ? "Amount cannot be negative." : "Amount must be positive.");
        }
        return amount;
    }
}
