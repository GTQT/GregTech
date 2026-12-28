package gregtech.common.mui;

import gregtech.api.wireless.TransferContext;
import gregtech.common.wireless.WirelessComputationServiceImpl;
import gregtech.common.wireless.WirelessEnergyServiceImpl;
import gregtech.common.wireless.WirelessTeamResolver;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraftforge.event.world.WorldEvent;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WirelessChannelSessionTest {

    private final UUID actor = new UUID(0, 921);
    private final UUID team = new UUID(0, 922);
    private final WirelessEnergyServiceImpl energy = new WirelessEnergyServiceImpl();
    private final WirelessComputationServiceImpl compute = new WirelessComputationServiceImpl();
    private int selected;

    private void withNetwork(boolean computation, Consumer<WirelessChannelSession> test) {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        Map<UUID, UUID> overrides = new HashMap<>(WirelessTeamResolver.getOverrides());
        assertNull(WirelessEnergyServiceImpl.getService());
        assertNull(WirelessComputationServiceImpl.getService());
        try {
            energy.onWorldLoad(new WorldEvent.Load(world));
            compute.onWorldLoad(new WorldEvent.Load(world));
            WirelessTeamResolver.setOverride(actor, team);
            test.accept(new WirelessChannelSession(actor, computation, () -> selected, id -> selected = id));
        } finally {
            compute.onWorldUnload(new WorldEvent.Unload(world));
            energy.onWorldUnload(new WorldEvent.Unload(world));
            WirelessTeamResolver.loadOverrides(overrides);
        }
    }

    @Test
    void deletingMainSelectsFirstSurvivorAndProtectsFinalChannel() {
        withNetwork(false, session -> {
            assertTrue(session.create("One"));
            int one = selected;
            assertFalse(session.select(999));
            assertEquals(one, selected);
            assertTrue(session.select(0));
            assertTrue(session.delete(0));
            assertEquals(one, selected);
            assertFalse(session.select(0));
            assertFalse(session.delete(one));
            assertEquals(1, session.channels().size());
        });
    }

    @Test
    void transferWrapsInServiceOrderAndPreservesEnergy() {
        withNetwork(false, session -> {
            assertTrue(session.create("Alpha"));
            int source = selected;
            assertTrue(session.create("Zulu"));
            int target = selected;
            energy.insert(actor, source, 1_000_000L, TransferContext.ADMIN);
            assertTrue(session.select(source));
            assertTrue(session.transfer(source));
            assertFalse(session.transfer(source));
            assertEquals(BigInteger.valueOf(1_000_000), energy.getView(actor, target).getStored());
            assertTrue(session.select(target));
            assertTrue(session.transfer(target));
            assertEquals(BigInteger.valueOf(1_000_000), energy.getView(actor, 0).getStored());
            assertEquals(BigInteger.ZERO, energy.getView(actor, target).getStored());
        });
    }

    @Test
    void staleDraftCannotApplyToAnotherChannelOrTeam() {
        withNetwork(false, session -> {
            assertTrue(session.create("Original"));
            int original = selected;
            assertEquals(team, energy.getView(actor, original).getNetworkId());
            WirelessChannelSession other = new WirelessChannelSession(actor, false, () -> selected,
                    id -> selected = id);
            assertTrue(other.select(0));
            assertFalse(session.rename(original, "Stale"));
            assertFalse(session.delete(original));
            assertFalse(session.charge(original, true, 2));
            assertFalse(session.transfer(original));
            assertEquals("Original", energy.getView(actor, original).getNetworkName());
            WirelessTeamResolver.setOverride(actor, actor);
            energy.createChannel(actor, "Other");
            assertFalse(session.rename(0, "Stale"));
            assertFalse(session.create("Stale"));
            assertFalse(session.select(0));
            assertEquals("Main", energy.getView(actor, 0).getNetworkName());
        });
    }

    @Test
    void chargingCommitsOnlyCumulativeInventoryRanges() {
        withNetwork(false, session -> {
            assertTrue(session.create("Charging"));
            for (int range = 0; range <= 2; range++) {
                assertTrue(session.charge(selected, true, range));
                assertEquals(range, energy.getView(actor, selected).getWirelessChargingSlots());
            }
            assertFalse(session.charge(selected, false, -1));
            assertFalse(session.charge(selected, false, 3));
            assertTrue(energy.getView(actor, selected).isWirelessChargingEnabled());
            assertEquals(2, energy.getView(actor, selected).getWirelessChargingSlots());
        });
    }

    @Test
    void computationValidatesNamesAndRejectsEnergyActions() {
        withNetwork(true, session -> {
            String limit = "01234567890123456789012345678901";
            assertFalse(session.create("   "));
            assertFalse(session.create("\u3000"));
            assertFalse(session.create(limit + "x"));
            assertTrue(session.create(limit));
            assertFalse(session.rename(selected, ""));
            assertFalse(session.rename(selected, limit + "x"));
            assertTrue(session.rename(selected, "  Renamed  "));
            assertEquals("Renamed", compute.getView(actor, selected).getNetworkName());
            assertFalse(session.charge(selected, true, 1));
            assertFalse(session.transfer(selected));
            assertTrue(energy.getChannels(actor).isEmpty());
            assertTrue(session.delete(selected));
            assertEquals(0, selected);
        });
    }
}
