package gregtech.common.wireless;

import gregtech.api.capability.IDataAccessHatch;
import gregtech.api.recipes.Recipe;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class WirelessOpticalDataChannelTest {

    private static final Recipe RECIPE = mock(Recipe.class);

    @Test
    void dataNodesRegisterHeartbeatReplaceAndUnregister() {
        WirelessComputationChannel channel = new WirelessComputationChannel(0, "Main");
        Hatch provider = new Hatch(true);
        Hatch replacement = new Hatch(true);

        assertTrue(channel.registerDataNode("k", 0, 10L, provider, 0L));
        assertFalse(channel.registerDataNode("k", 0, 10L, provider, 5L));
        assertEquals(1, channel.getDataNodeCount());

        assertFalse(channel.registerDataNode("k", 0, 10L, replacement, 6L));
        assertEquals(1, channel.getDataNodeCount());
        assertTrue(channel.isRecipeAvailable(RECIPE, new ArrayList<>()));
        assertEquals(0, provider.calls);
        assertEquals(1, replacement.calls);

        assertFalse(channel.unregisterDataNode("k", provider));
        assertTrue(channel.unregisterDataNode("k", replacement));
        assertEquals(0, channel.getDataNodeCount());
    }

    @Test
    void staleDataNodesAreRemovedByHeartbeatTime() {
        WirelessComputationChannel channel = new WirelessComputationChannel(0, "Main");
        channel.registerDataNode("old", 0, 1L, new Hatch(true), 0L);
        channel.registerDataNode("fresh", 0, 2L, new Hatch(true), 10L);

        assertEquals(1, channel.removeStaleDataNodes(5L));
        assertEquals(1, channel.getDataNodeCount());
        assertTrue(channel.isRecipeAvailable(RECIPE, new ArrayList<>()));
    }

    @Test
    void dataLookupSkipsSeenProvidersAndStopsAtFirstMatch() {
        WirelessComputationChannel channel = new WirelessComputationChannel(0, "Main");
        Hatch skipped = new Hatch(true);
        Hatch first = new Hatch(false);
        Hatch second = new Hatch(true);
        channel.registerDataNode("skipped", 0, 1L, skipped, 0L);
        channel.registerDataNode("first", 0, 2L, first, 0L);
        channel.registerDataNode("second", 0, 3L, second, 0L);

        Collection<IDataAccessHatch> seen = new ArrayList<>();
        seen.add(skipped);

        assertTrue(channel.isRecipeAvailable(RECIPE, seen));
        assertEquals(0, skipped.calls);
        assertEquals(1, first.calls);
        assertEquals(1, second.calls);

        Hatch noMatch = new Hatch(false);
        channel.unregisterDataNode("second");
        channel.unregisterDataNode("skipped");
        channel.registerDataNode("first", 0, 2L, noMatch, 1L);
        assertFalse(channel.isRecipeAvailable(RECIPE, new ArrayList<>()));
    }

    private static final class Hatch implements IDataAccessHatch {

        private final boolean matches;
        private int calls;

        private Hatch(boolean matches) {
            this.matches = matches;
        }

        @Override
        public boolean isRecipeAvailable(Recipe recipe, Collection<IDataAccessHatch> seen) {
            calls++;
            return matches;
        }

        @Override
        public boolean isCreative() {
            return false;
        }
    }
}
