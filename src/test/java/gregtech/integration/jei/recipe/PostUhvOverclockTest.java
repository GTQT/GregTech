package gregtech.integration.jei.recipe;

import gregtech.api.GTValues;
import gregtech.common.ConfigHolder;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static gregtech.integration.jei.recipe.JeiOverclockHelper.buildVisibleOverclockTierTable;
import static gregtech.integration.jei.recipe.JeiOverclockHelper.cycleTier;
import static gregtech.integration.jei.recipe.JeiOverclockHelper.resolveVisibleMaxOverclockTier;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PostUhvOverclockTest {

    private final boolean previous = ConfigHolder.client.showPostUhvContent;

    @AfterEach
    void restoreConfig() {
        ConfigHolder.client.showPostUhvContent = previous;
    }

    @Test
    void bothDirectionsWrapAtUhvWithoutLoweringTheBaseTier() {
        ConfigHolder.client.showPostUhvContent = false;
        int max = resolveVisibleMaxOverclockTier(GTValues.UV, true);
        assertEquals(GTValues.UHV, max);
        assertEquals(GTValues.UV, cycleTier(GTValues.UHV, GTValues.UV, max, 0));
        assertEquals(GTValues.UHV, cycleTier(GTValues.UV, GTValues.UV, max, 1));
        assertEquals(GTValues.UHV, resolveVisibleMaxOverclockTier(GTValues.LV, false));
        assertEquals(GTValues.UEV, resolveVisibleMaxOverclockTier(GTValues.UEV, true));

        ConfigHolder.client.showPostUhvContent = true;
        assertEquals(GTValues.MAX_TRUE, resolveVisibleMaxOverclockTier(GTValues.UV, true));
        assertEquals(GTValues.UIV, resolveVisibleMaxOverclockTier(GTValues.UV, false));
    }

    @Test
    void tooltipScrollCountsOnlyVisibleRows() {
        ConfigHolder.client.showPostUhvContent = false;
        long voltage = GTValues.V[GTValues.UV];
        List<long[]> rows = buildVisibleOverclockTierTable(voltage, 64);
        assertEquals(2, rows.size());
        assertEquals(GTValues.UV, rows.get(0)[0]);
        int last = JeiOverclockHelper.computeScrollStartIndex(-1, rows.size());
        assertEquals(GTValues.UHV, rows.get(last)[0]);
        assertTrue(buildVisibleOverclockTierTable(GTValues.V[GTValues.UEV], 64).isEmpty());

        ConfigHolder.client.showPostUhvContent = true;
        List<long[]> all = buildVisibleOverclockTierTable(voltage, 64);
        assertEquals(GTValues.MAX, all.get(all.size() - 1)[0]);
    }
}
