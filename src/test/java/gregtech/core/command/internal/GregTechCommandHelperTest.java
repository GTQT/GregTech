package gregtech.core.command.internal;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.server.MinecraftServer;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GregTechCommandHelperTest {

    @Test
    void classifyRootSubcommandDistinguishesCopyUtilAndDelegate() {
        assertEquals(GregTechCommandHelper.ACTION_DELEGATE, GregTechCommandHelper.classifyRootSubcommand(null));
        assertEquals(GregTechCommandHelper.ACTION_DELEGATE, GregTechCommandHelper.classifyRootSubcommand(new String[0]));
        assertEquals(GregTechCommandHelper.ACTION_DELEGATE,
                GregTechCommandHelper.classifyRootSubcommand(new String[] { null }));
        assertEquals(GregTechCommandHelper.ACTION_COPY,
                GregTechCommandHelper.classifyRootSubcommand(new String[] { "copy", "hello" }));
        assertEquals(GregTechCommandHelper.ACTION_UTIL,
                GregTechCommandHelper.classifyRootSubcommand(new String[] { "util", "hand" }));
        assertEquals(GregTechCommandHelper.ACTION_DELEGATE,
                GregTechCommandHelper.classifyRootSubcommand(new String[] { "hand" }));
        assertEquals(GregTechCommandHelper.ACTION_DELEGATE,
                GregTechCommandHelper.classifyRootSubcommand(new String[] { "COPY" }));
    }

    @Test
    void joinCopyArgsPreservesSpacesAndHandlesEdgeInputs() {
        assertEquals("", GregTechCommandHelper.joinCopyArgs(null));
        assertEquals("", GregTechCommandHelper.joinCopyArgs(new String[0]));
        assertEquals("", GregTechCommandHelper.joinCopyArgs(new String[] { "copy" }));
        assertEquals("iron", GregTechCommandHelper.joinCopyArgs(new String[] { "copy", "iron" }));
        assertEquals("<ore:ingotIron> extra",
                GregTechCommandHelper.joinCopyArgs(new String[] { "copy", "<ore:ingotIron>", "extra" }));
        assertEquals("a  b", GregTechCommandHelper.joinCopyArgs(new String[] { "copy", "a", null, "b" }));
    }

    @Test
    void gregTechCommandMetadataCopyUtilAndSubcommandDelegationWork() throws CommandException {
        ICommandSender sender = mock(ICommandSender.class);
        when(sender.getCommandSenderEntity()).thenReturn(null);
        when(sender.canUseCommand(4, "ping")).thenReturn(true);

        GregTechCommand root = new GregTechCommand();
        assertEquals("gregtech", root.getName());
        assertEquals(Collections.singletonList("gt"), root.getAliases());
        assertEquals("gregtech.command.usage", root.getUsage(sender));

        root.execute(null, sender, new String[] { "copy", "abc" });
        root.execute(null, sender, new String[] { "util" });

        String[][] captured = new String[1][];
        root.addSubcommand(recordingCommand("ping", captured));
        root.execute(null, sender, new String[] { "ping", "x", "y" });
        assertArrayEquals(new String[] { "x", "y" }, captured[0]);
    }

    private static CommandBase recordingCommand(String name, String[][] captured) {
        return new CommandBase() {
            @Override
            public @NotNull String getName() {
                return name;
            }

            @Override
            public @NotNull String getUsage(@NotNull ICommandSender s) {
                return name;
            }

            @Override
            public void execute(@NotNull MinecraftServer srv, @NotNull ICommandSender s, @NotNull String[] a) {
                captured[0] = a;
            }
        };
    }

    @Test
    void commandManagerProvidesSingletonInstance() {
        CommandManager first = CommandManager.getInstance();
        assertNotNull(first);
        assertSame(first, CommandManager.getInstance());
    }
}
