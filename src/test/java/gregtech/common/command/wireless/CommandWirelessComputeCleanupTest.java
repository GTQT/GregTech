package gregtech.common.command.wireless;

import gregtech.api.GTValues;
import gregtech.api.capability.IOpticalComputationProvider;
import gregtech.common.wireless.WirelessComputationChannel;
import gregtech.common.wireless.WirelessComputationNetwork;
import gregtech.common.wireless.WirelessComputationSavedData;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextFormatting;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

class CommandWirelessComputeCleanupTest {

    private TestComputeSavedData data;
    private CommandWirelessComputeCleanup command;

    @BeforeEach
    void setUp() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        data = new TestComputeSavedData();
        world.setData(WirelessComputationSavedData.DATA_NAME, data);
        WirelessComputationSavedData.loadOrCreate(world);
        data.setDirty(false);
        command = new CommandWirelessComputeCleanup();
    }

    @AfterEach
    void tearDown() {
        WirelessComputationSavedData.clearInstance();
    }

    @Test
    void deletesTwoEmptyNetworksWithoutCmeMarksDirtyAndSecondRunRemovesZero() throws CommandException {
        UUID ownerA = new UUID(0L, 201L);
        UUID ownerB = new UUID(0L, 202L);
        data.getOrCreateNetwork(ownerA, "ComputeA");
        data.getOrCreateNetwork(ownerB, "ComputeB");

        List<String> messages = new ArrayList<>();
        command.execute(null, sender(messages), new String[0]);

        assertNull(data.getNetwork(ownerA));
        assertNull(data.getNetwork(ownerB));
        assertTrue(data.isDirty());
        assertEquals("Removed 2 empty wireless computation network(s).", messages.get(0));

        data.setDirty(false);
        command.execute(null, sender(messages), new String[0]);

        assertFalse(data.isDirty());
        assertEquals("Removed 0 empty wireless computation network(s).", messages.get(1));
    }

    @Test
    void retainsNetworkWithRegisteredNodeOnDefaultChannel() throws CommandException {
        UUID owner = new UUID(0L, 203L);
        WirelessComputationNetwork network = data.getOrCreateNetwork(owner, "Active");
        WirelessComputationChannel channel = network.getChannel(WirelessComputationNetwork.DEFAULT_CHANNEL_ID);
        channel.registerNode("uplink:0:1", GTValues.UV, 0, 1L, mock(IOpticalComputationProvider.class), 100L);

        List<String> messages = new ArrayList<>();
        command.execute(null, sender(messages), new String[0]);

        assertNotNull(data.getNetwork(owner));
        assertEquals(1, data.getNetwork(owner).getChannel(WirelessComputationNetwork.DEFAULT_CHANNEL_ID).getNodeCount());
        assertFalse(data.isDirty());
        assertEquals("Removed 0 empty wireless computation network(s).", messages.get(0));
    }

    @Test
    void retainsNetworkWithExtraChannel() throws CommandException {
        UUID owner = new UUID(0L, 204L);
        WirelessComputationNetwork network = data.getOrCreateNetwork(owner, "Multi");
        network.createChannel("Aux");

        List<String> messages = new ArrayList<>();
        command.execute(null, sender(messages), new String[0]);

        assertNotNull(data.getNetwork(owner));
        assertEquals(2, data.getNetwork(owner).getChannels().size());
        assertFalse(data.isDirty());
        assertEquals("Removed 0 empty wireless computation network(s).", messages.get(0));
    }

    @Test
    void retainsNetworkWithOnlyNonDefaultChannel() throws CommandException {
        UUID owner = new UUID(0L, 205L);
        WirelessComputationNetwork network = data.getOrCreateNetwork(owner, "NonDefault");
        WirelessComputationChannel aux = network.createChannel("Aux");
        assertTrue(network.deleteChannel(WirelessComputationNetwork.DEFAULT_CHANNEL_ID));

        List<String> messages = new ArrayList<>();
        command.execute(null, sender(messages), new String[0]);

        assertNotNull(data.getNetwork(owner));
        assertNull(data.getNetwork(owner).getChannel(WirelessComputationNetwork.DEFAULT_CHANNEL_ID));
        assertNotNull(data.getNetwork(owner).getChannel(aux.getChannelId()));
        assertFalse(data.isDirty());
        assertEquals("Removed 0 empty wireless computation network(s).", messages.get(0));
    }

    @Test
    void preservesMetadataAndThrowsWhenComputeDataIsUnloaded() {
        ICommandSender sender = sender(new ArrayList<>());
        assertEquals("cleanup", command.getName());
        assertEquals("/gt wireless compute cleanup", command.getUsage(sender));
        assertEquals(2, command.getRequiredPermissionLevel());

        WirelessComputationSavedData.clearInstance();
        CommandException ex = assertThrows(CommandException.class, () -> command.execute(null, sender, new String[0]));
        assertEquals("Wireless computation service is not available.", ex.getMessage());
    }

    private static ICommandSender sender(List<String> messages) {
        ICommandSender sender = mock(ICommandSender.class);
        doAnswer(call -> messages.add(TextFormatting.getTextWithoutFormattingCodes(
                call.<ITextComponent>getArgument(0).getUnformattedText())))
                .when(sender).sendMessage(any());
        return sender;
    }

    private static final class TestComputeSavedData extends WirelessComputationSavedData {

        @Override
        public void markDirty() {
            setDirty(true);
        }
    }
}
