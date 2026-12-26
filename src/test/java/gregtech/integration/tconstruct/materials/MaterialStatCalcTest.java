package gregtech.integration.tconstruct.materials;

import gregtech.api.unification.material.properties.ToolProperty;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.FloatRange;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;
import slimeknights.tconstruct.library.materials.ArrowShaftMaterialStats;
import slimeknights.tconstruct.library.materials.BowMaterialStats;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MaterialStatCalcTest {

    @Test
    void harvestLevelAndDurabilityConversionsMatchFormulas() {
        assertEquals(0, MaterialStatCalc.mapHarvestLevel(0));
        assertEquals(5, MaterialStatCalc.mapHarvestLevel(5));

        ToolProperty low = new ToolProperty(4.0f, 3.0f, 100, 1);
        ToolProperty high = new ToolProperty(10.0f, 8.0f, 5000, 4);

        assertEquals(0.55f, MaterialStatCalc.calcHandleModifier(low), 1e-5f);
        assertEquals(2.0f, MaterialStatCalc.calcHandleModifier(high), 1e-5f);
        assertEquals(0.1f, MaterialStatCalc.calcHandleModifier(new ToolProperty(1f, 1f, -2000, 0)), 1e-5f);

        assertEquals(10, MaterialStatCalc.calcHandleDurability(low));
        assertEquals(500, MaterialStatCalc.calcHandleDurability(high));
        assertEquals(15, MaterialStatCalc.calcExtraDurability(100));
        assertEquals(750, MaterialStatCalc.calcExtraDurability(5000));
    }

    @Test
    void durabilityMultiplierFeedsHeadAndHandleCalculations() {
        ToolProperty plain = new ToolProperty(6f, 3f, 1000, 2);
        ToolProperty boosted = new ToolProperty(6f, 3f, 1000, 2).setDurabilityMultiplier(2);

        assertEquals(1000, MaterialStatCalc.effectiveDurability(plain));
        assertEquals(2000, MaterialStatCalc.effectiveDurability(boosted));
        assertEquals(1.0f, MaterialStatCalc.calcHandleModifier(plain), 1e-5f);
        assertEquals(1.5f, MaterialStatCalc.calcHandleModifier(boosted), 1e-5f);
        assertEquals(100, MaterialStatCalc.calcHandleDurability(plain));
        assertEquals(200, MaterialStatCalc.calcHandleDurability(boosted));
    }

    @Test
    void shaftAndBowStatsClampModifierAmmoRangeAndBonusDamage() {
        ArrowShaftMaterialStats lowShaft = MaterialStatCalc.calcShaftStats(new ToolProperty(1f, -50f, 100, 1));
        ArrowShaftMaterialStats midShaft = MaterialStatCalc.calcShaftStats(new ToolProperty(6f, 10f, 500, 2));
        ArrowShaftMaterialStats highShaft = MaterialStatCalc.calcShaftStats(new ToolProperty(12f, 200f, 5000, 5));

        assertEquals(0.5f, lowShaft.modifier, 1e-5f);
        assertEquals(0, lowShaft.bonusAmmo);
        assertEquals(1.2f, midShaft.modifier, 1e-5f);
        assertEquals(2, midShaft.bonusAmmo);
        assertEquals(3.0f, highShaft.modifier, 1e-5f);
        assertEquals(10, highShaft.bonusAmmo);

        BowMaterialStats bow = MaterialStatCalc.calcBowStats(new ToolProperty(10f, 10f, 500, 3));
        assertEquals(1.05f, bow.drawspeed, 1e-5f);
        assertEquals(2.0f, bow.range, 1e-5f);
        assertEquals(12.0f, bow.bonusDamage, 1e-5f);
    }

    @Property
    void bowAndShaftStatsAlwaysStayWithinConfiguredBounds(
                                                          @ForAll @FloatRange(min = -20f, max = 100f) float speed,
                                                          @ForAll @FloatRange(min = -20f, max = 100f) float attack,
                                                          @ForAll @IntRange(min = 0, max = 10000) int durability) {
        ToolProperty prop = new ToolProperty(speed, attack, durability, 2);
        float handleMod = MaterialStatCalc.calcHandleModifier(prop);
        ArrowShaftMaterialStats shaft = MaterialStatCalc.calcShaftStats(prop);
        BowMaterialStats bow = MaterialStatCalc.calcBowStats(prop);

        assertTrue(handleMod >= 0.1f && handleMod <= 2.0f);
        assertTrue(shaft.modifier >= 0.5f && shaft.modifier <= 3.0f);
        assertTrue(shaft.bonusAmmo >= 0 && shaft.bonusAmmo <= 10);
        assertTrue(bow.drawspeed >= 0.2f && bow.drawspeed <= 2.0f);
        assertTrue(bow.range >= 0.4f && bow.range <= 3.0f);
        assertTrue(bow.bonusDamage >= 0.0f && bow.bonusDamage <= 15.0f);
    }
}
