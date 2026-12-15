package gregtech.common.command.wireless;

import gregtech.common.wireless.WirelessEnergyChannel;
import gregtech.common.wireless.WirelessEnergyNetwork;
import gregtech.common.wireless.WirelessEnergySavedData;
import gregtech.common.wireless.WirelessTeamResolver;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextFormatting;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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

class CommandWirelessCleanupTest {

    private TestEnergySavedData data;
    private CommandWirelessCleanup command;
    private Map<UUID, UUID> previousOverrides;

    @BeforeEach
    void setUp() {
        previousOverrides = new HashMap<>(WirelessTeamResolver.getOverrides());
        WirelessTeamResolver.clearOverrides();
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        data = new TestEnergySavedData();
        world.setData(WirelessEnergySavedData.DATA_NAME, data);
        WirelessEnergySavedData.loadOrCreate(world);
        data.setDirty(false);
        command = new CommandWirelessCleanup();
    }

    @AfterEach
    void tearDown() {
        WirelessEnergySavedData.clearInstance();
        WirelessTeamResolver.loadOverrides(previousOverrides);
    }

    @Test
    void retainsNetworkWithZeroDefaultAndPositiveSecondaryChannel() throws CommandException {
        UUID owner = new UUID(0L, 101L);
        WirelessEnergyNetwork network = data.getOrCreateNetwork(owner, "Alpha");
        WirelessEnergyChannel secondary = network.createChannel("Aux");
        secondary.insert(100L);

        List<String> messages = new ArrayList<>();
        command.execute(null, sender(messages), new String[0]);

        WirelessEnergyNetwork retained = data.getNetwork(owner);
        assertNotNull(retained);
        assertEquals(BigInteger.ZERO, retained.getStored());
        assertEquals(BigInteger.valueOf(100L), retained.getChannel(secondary.getChannelId()).getStored());
        assertFalse(data.isDirty());
        assertEquals("Cleanup complete. Removed 0 empty network(s).", messages.get(0));
    }

    @Test
    void retainsNetworkWithBigIntegerBalanceOnDefaultChannelOnly() throws CommandException {
        UUID owner = new UUID(0L, 106L);
        BigInteger large = BigInteger.valueOf(Long.MAX_VALUE).add(BigInteger.TEN);
        data.getOrCreateNetwork(owner, "DefaultOnly").setStored(large);

        List<String> messages = new ArrayList<>();
        command.execute(null, sender(messages), new String[0]);

        WirelessEnergyNetwork retained = data.getNetwork(owner);
        assertNotNull(retained);
        assertEquals(large, retained.getStored());
        assertFalse(data.isDirty());
        assertEquals("Cleanup complete. Removed 0 empty network(s).", messages.get(0));
    }

    @Test
    void retainsMigratedBalanceAfterDeletingDefaultChannelAcrossNbtReload() throws CommandException {
        UUID owner = new UUID(0L, 102L);
        WirelessEnergyNetwork network = data.getOrCreateNetwork(owner, "Beta");
        network.setStored(BigInteger.valueOf(37L));
        WirelessEnergyChannel second = network.createChannel("Channel 2");
        assertTrue(network.deleteChannel(WirelessEnergyNetwork.DEFAULT_CHANNEL_ID));

        List<String> messages = new ArrayList<>();
        command.execute(null, sender(messages), new String[0]);

        assertNotNull(data.getNetwork(owner));
        assertEquals(BigInteger.ZERO, data.getNetwork(owner).getStored());
        assertEquals(BigInteger.valueOf(37L), data.getNetwork(owner).getChannel(second.getChannelId()).getStored());
        assertFalse(data.isDirty());
        assertEquals("Cleanup complete. Removed 0 empty network(s).", messages.get(0));

        NBTTagCompound saved = data.writeToNBT(new NBTTagCompound());
        WirelessEnergySavedData reloaded = new WirelessEnergySavedData();
        reloaded.readFromNBT(saved);
        WirelessEnergyNetwork restored = reloaded.getNetwork(owner);
        assertNotNull(restored);
        assertNull(restored.getDefaultChannel());
        assertEquals(BigInteger.ZERO, restored.getStored());
        assertEquals(BigInteger.valueOf(37L), restored.getChannel(second.getChannelId()).getStored());
    }

    @Test
    void retainsCorruptedChannelInRejectedChannelsWhileDeletingEmptySibling() throws CommandException {
        UUID corruptOwner = new UUID(0L, 103L);
        UUID emptyOwner = new UUID(0L, 104L);
        NBTTagCompound corruptNetTag = new WirelessEnergyNetwork(corruptOwner, "Corrupt").writeToNBT();
        corruptNetTag.getTagList("channels", 10).getCompoundTagAt(0).setByteArray("stored", new byte[0]);
        NBTTagCompound expectedRejected = corruptNetTag.getTagList("channels", 10).getCompoundTagAt(0).copy();

        NBTTagList networkTags = new NBTTagList();
        networkTags.appendTag(corruptNetTag);
        networkTags.appendTag(new WirelessEnergyNetwork(emptyOwner, "Empty").writeToNBT());
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("networks", networkTags);
        data.readFromNBT(root);
        data.setDirty(false);

        List<String> messages = new ArrayList<>();
        command.execute(null, sender(messages), new String[0]);

        assertNull(data.getNetwork(emptyOwner));
        WirelessEnergyNetwork retained = data.getNetwork(corruptOwner);
        assertNotNull(retained);
        assertEquals(BigInteger.ZERO, retained.getStored());
        NBTTagList rejected = retained.writeToNBT().getTagList("rejectedChannels", 10);
        assertEquals(1, rejected.tagCount());
        assertEquals(expectedRejected, rejected.getCompoundTagAt(0));
        assertTrue(data.isDirty());
        assertEquals("Cleanup complete. Removed 1 empty network(s).", messages.get(0));
    }

    @Test
    void deletesEmptyNetworkMarksDirtyAndSecondCleanupRemovesZero() throws CommandException {
        UUID owner = new UUID(0L, 105L);
        data.getOrCreateNetwork(owner, "Empty");

        List<String> messages = new ArrayList<>();
        command.execute(null, sender(messages), new String[0]);

        assertNull(data.getNetwork(owner));
        assertTrue(data.isDirty());
        assertEquals("Cleanup complete. Removed 1 empty network(s).", messages.get(0));

        data.setDirty(false);
        command.execute(null, sender(messages), new String[0]);

        assertFalse(data.isDirty());
        assertEquals("Cleanup complete. Removed 0 empty network(s).", messages.get(1));
    }

    @Test
    void preservesMetadataAndThrowsWhenEnergyDataIsUnloaded() {
        ICommandSender sender = sender(new ArrayList<>());
        assertEquals("cleanup", command.getName());
        assertEquals("/gt wireless cleanup", command.getUsage(sender));
        assertEquals(2, command.getRequiredPermissionLevel());

        WirelessEnergySavedData.clearInstance();
        CommandException ex = assertThrows(CommandException.class, () -> command.execute(null, sender, new String[0]));
        assertEquals("Wireless energy data is not loaded.", ex.getMessage());
    }

    private static ICommandSender sender(List<String> messages) {
        ICommandSender sender = mock(ICommandSender.class);
        doAnswer(call -> messages.add(TextFormatting.getTextWithoutFormattingCodes(
                call.<ITextComponent>getArgument(0).getUnformattedText())))
                .when(sender).sendMessage(any());
        return sender;
    }

    private static final class TestEnergySavedData extends WirelessEnergySavedData {

        @Override
        public void markDirty() {
            setDirty(true);
        }
    }
}
