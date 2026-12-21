package gregtech.common.command.wireless;

import gregtech.common.wireless.WirelessComputationSavedData;
import gregtech.common.wireless.WirelessEnergySavedData;

import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.text.TextFormatting;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.BigRange;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class WirelessCommandHelperTest {

    @Test
    void formatBigIntegerUsesExactStringBelowBillionAndBigDecimalScientificAbove() {
        assertEquals("0", WirelessCommandHelper.formatBigInteger(null));
        assertEquals("0", WirelessCommandHelper.formatBigInteger(BigInteger.ZERO));
        assertEquals("999999999", WirelessCommandHelper.formatBigInteger(BigInteger.valueOf(999_999_999L)));
        assertEquals("-999999999", WirelessCommandHelper.formatBigInteger(BigInteger.valueOf(-999_999_999L)));
        assertEquals("1.000E+09", WirelessCommandHelper.formatBigInteger(BigInteger.valueOf(1_000_000_000L)));
        assertEquals("-1.500E+09", WirelessCommandHelper.formatBigInteger(BigInteger.valueOf(-1_500_000_000L)));
        assertEquals("1.000E+500", WirelessCommandHelper.formatBigInteger(BigInteger.TEN.pow(500)));
    }

    @Test
    void validArgCountAndChannelFormattingWorkAtBoundaries() {
        assertFalse(WirelessCommandHelper.isValidArgCount(0, 1, 2));
        assertTrue(WirelessCommandHelper.isValidArgCount(1, 1, 2));
        assertTrue(WirelessCommandHelper.isValidArgCount(2, 1, 2));
        assertFalse(WirelessCommandHelper.isValidArgCount(3, 1, 2));

        String line = TextFormatting.getTextWithoutFormattingCodes(
                WirelessCommandHelper.formatComputeChannelLine(2, "Main", 4, 512, 128, 2560));
        assertEquals("Channel 2 (Main) | Nodes: 4 | Capacity: 512 CWU/t | Allocated: 128 CWU/t | Rate: 2560 CWU/s",
                line);
    }

    @Property(tries = 60)
    void wirelessAmountAcceptsArbitraryNonNegativeIntegersWhenZeroAllowed(
            @ForAll @BigRange(min = "0", max = "1000000000000000000000000") BigInteger value) throws CommandException {
        assertEquals(value, WirelessAmount.parse(value.toString(), true));
        if (value.signum() > 0) {
            assertEquals(value, WirelessAmount.parse(value.toString(), false));
        }
    }

    @Test
    void wirelessAmountRejectsNullWithCommandException() {
        CommandException ex = assertThrows(CommandException.class, () -> WirelessAmount.parse(null, true));
        assertEquals("Invalid amount: null", ex.getMessage());
    }

    @Test
    void wirelessTreeCommandsExposeExpectedMetadataAndSubcommands() {
        ICommandSender sender = mock(ICommandSender.class);
        CommandWireless root = new CommandWireless();
        assertEquals("wireless", root.getName());
        assertEquals("/gt wireless <info|add|set|join|leave|cleanup>", root.getUsage(sender));
        assertEquals(0, root.getRequiredPermissionLevel());
        for (String sub : new String[] { "info", "add", "set", "join", "leave", "cleanup", "compute" }) {
            assertNotNull(root.getSubCommand(sub));
        }

        CommandWirelessCompute compute = new CommandWirelessCompute();
        assertEquals("compute", compute.getName());
        assertEquals("/gt wireless compute <info|cleanup>", compute.getUsage(sender));
        assertEquals(0, compute.getRequiredPermissionLevel());
        assertNotNull(compute.getSubCommand("info"));
        assertNotNull(compute.getSubCommand("cleanup"));
    }

    @Test
    void addAndSetSubcommandsValidateArgCountsUsageAndUnavailableServices() {
        ICommandSender sender = mock(ICommandSender.class);
        WirelessEnergySavedData.clearInstance();

        CommandWirelessAdd add = new CommandWirelessAdd();
        assertEquals("add", add.getName());
        assertEquals("/gt wireless add <amount> [player]", add.getUsage(sender));
        assertEquals(2, add.getRequiredPermissionLevel());
        assertThrows(CommandException.class, () -> add.execute(null, sender, new String[0]));
        assertEquals("Wireless energy service is not available.",
                assertThrows(CommandException.class, () -> add.execute(null, sender, new String[] { "10" })).getMessage());

        CommandWirelessSet set = new CommandWirelessSet();
        assertEquals("set", set.getName());
        assertEquals("/gt wireless set <amount> [player]", set.getUsage(sender));
        assertEquals(2, set.getRequiredPermissionLevel());
        assertThrows(CommandException.class, () -> set.execute(null, sender, new String[0]));
        assertEquals("Wireless energy service is not available.",
                assertThrows(CommandException.class, () -> set.execute(null, sender, new String[] { "0" })).getMessage());
    }

    @Test
    void joinAndLeaveSubcommandsValidateUsageAndArgCounts() {
        ICommandSender sender = mock(ICommandSender.class);
        WirelessComputationSavedData.clearInstance();

        CommandWirelessJoin join = new CommandWirelessJoin();
        assertEquals("join", join.getName());
        assertEquals("/gt wireless join <player> <target_network_owner>", join.getUsage(sender));
        assertEquals(2, join.getRequiredPermissionLevel());
        assertThrows(CommandException.class, () -> join.execute(null, sender, new String[] { "onlyOne" }));

        CommandWirelessLeave leave = new CommandWirelessLeave();
        assertEquals("leave", leave.getName());
        assertEquals("/gt wireless leave <player>", leave.getUsage(sender));
        assertEquals(2, leave.getRequiredPermissionLevel());
        assertThrows(CommandException.class, () -> leave.execute(null, sender, new String[0]));
    }

    @Test
    void infoSubcommandsExposeMetadataAndRejectWhenServiceMissing() {
        ICommandSender sender = mock(ICommandSender.class);
        CommandWirelessInfo info = new CommandWirelessInfo();
        assertEquals("info", info.getName());
        assertEquals("/gt wireless info [player]", info.getUsage(sender));
        assertEquals(0, info.getRequiredPermissionLevel());
        assertThrows(CommandException.class, () -> info.execute(null, sender, new String[0]));

        CommandWirelessComputeInfo compInfo = new CommandWirelessComputeInfo();
        assertEquals("info", compInfo.getName());
        assertEquals("/gt wireless compute info [player]", compInfo.getUsage(sender));
        assertEquals(0, compInfo.getRequiredPermissionLevel());
        assertThrows(CommandException.class, () -> compInfo.execute(null, sender, new String[0]));
    }
}
