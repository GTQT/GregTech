package gregtech.integration.jei.multiblock;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChannelSliderDragTest {

    @Test
    void dragTracksPendingIndexAndPublishesOnlyOnRelease() {
        ChannelSliderDrag drag = new ChannelSliderDrag();
        assertFalse(drag.isActive());
        assertEquals(3, drag.indexFor(0, 3));

        List<String> commits = new ArrayList<>();
        drag.update(50, false, (ch, idx) -> commits.add(ch + ":" + idx));
        assertTrue(commits.isEmpty());

        drag.begin(1, 10, 100, 4, 35);
        assertTrue(drag.isActive());
        assertEquals(1, drag.indexFor(1, 0));
        assertEquals(7, drag.indexFor(0, 7));

        drag.update(85, true, (ch, idx) -> commits.add(ch + ":" + idx));
        assertTrue(drag.isActive());
        assertEquals(3, drag.indexFor(1, 0));
        assertTrue(commits.isEmpty());

        drag.update(110, false, (ch, idx) -> commits.add(ch + ":" + idx));
        assertFalse(drag.isActive());
        assertEquals(1, commits.size());
        assertEquals("1:4", commits.get(0));
        assertEquals(0, drag.indexFor(1, 0));
    }

    @Test
    void clampsTrackEndpointsNonPositiveTrackWidthAndCancel() {
        ChannelSliderDrag drag = new ChannelSliderDrag();
        drag.begin(2, 20, 0, -5, -100);
        assertTrue(drag.isActive());
        assertEquals(0, drag.indexFor(2, 9));

        drag.begin(0, 20, 50, 10, 0);
        assertEquals(0, drag.indexFor(0, 5));
        drag.update(500, true, (ch, idx) -> {
            throw new AssertionError("Should not commit while held");
        });
        assertEquals(10, drag.indexFor(0, 5));

        drag.cancel();
        assertFalse(drag.isActive());
        assertEquals(5, drag.indexFor(0, 5));
    }

    @Property
    void dragIndexAlwaysStaysWithinZeroToSteps(
            @ForAll @IntRange(min = -500, max = 500) int trackX,
            @ForAll @IntRange(min = -10, max = 500) int trackWidth,
            @ForAll @IntRange(min = -5, max = 50) int steps,
            @ForAll @IntRange(min = -1000, max = 1000) int mouseX) {
        ChannelSliderDrag drag = new ChannelSliderDrag();
        drag.begin(0, trackX, trackWidth, steps, mouseX);
        int idx = drag.indexFor(0, -1);
        int expectedMax = Math.max(0, steps);
        assertTrue(idx >= 0 && idx <= expectedMax);
    }
}
