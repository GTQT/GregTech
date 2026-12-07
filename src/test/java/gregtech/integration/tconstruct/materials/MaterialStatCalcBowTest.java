package gregtech.integration.tconstruct.materials;

import gregtech.api.unification.material.properties.ToolProperty;

import org.junit.jupiter.api.Test;
import slimeknights.tconstruct.library.materials.BowMaterialStats;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MaterialStatCalcBowTest {

    @Test
    void calcBowStatsIncreasesDrawspeedMonotonicallyWithToolSpeed() {
        ToolProperty slow = new ToolProperty(2.0f, 3.0f, 100, 1);
        ToolProperty iron = new ToolProperty(6.0f, 4.0f, 256, 2);
        ToolProperty highTier = new ToolProperty(14.0f, 8.0f, 2048, 4);

        BowMaterialStats slowStats = MaterialStatCalc.calcBowStats(slow);
        BowMaterialStats ironStats = MaterialStatCalc.calcBowStats(iron);
        BowMaterialStats highStats = MaterialStatCalc.calcBowStats(highTier);

        assertTrue(ironStats.drawspeed > slowStats.drawspeed);
        assertTrue(highStats.drawspeed > ironStats.drawspeed);
        assertEquals(0.25f + 6.0f * 0.08f, ironStats.drawspeed, 1e-5f);
    }

    @Test
    void calcBowStatsClampsDrawspeedWithinConfiguredBounds() {
        ToolProperty negativeSpeed = new ToolProperty(-10.0f, 1.0f, 64, 1);
        ToolProperty extremeSpeed = new ToolProperty(180.0f, 20.0f, 65536, 6);

        BowMaterialStats minStats = MaterialStatCalc.calcBowStats(negativeSpeed);
        BowMaterialStats maxStats = MaterialStatCalc.calcBowStats(extremeSpeed);

        assertEquals(0.2f, minStats.drawspeed, 1e-5f);
        assertEquals(2.0f, maxStats.drawspeed, 1e-5f);
    }
}
