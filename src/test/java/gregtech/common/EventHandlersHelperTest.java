package gregtech.common;

import net.minecraft.entity.ai.attributes.AttributeModifier;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventHandlersHelperTest {

    @Test
    void endermanTeleportZombieSaberAndFlintRulesEvaluateExactBoundaries() {
        assertTrue(EventHandlersHelper.shouldCancelEndermanTeleport(true, true));
        assertFalse(EventHandlersHelper.shouldCancelEndermanTeleport(true, false));
        assertFalse(EventHandlersHelper.shouldCancelEndermanTeleport(false, true));

        assertTrue(EventHandlersHelper.canSpawnZombieWithNanoSaber(true, true, true));
        assertFalse(EventHandlersHelper.canSpawnZombieWithNanoSaber(false, true, true));
        assertFalse(EventHandlersHelper.canSpawnZombieWithNanoSaber(true, false, true));
        assertFalse(EventHandlersHelper.canSpawnZombieWithNanoSaber(true, true, false));
        assertTrue(EventHandlersHelper.passesNanoSaberSpawnRoll(0.03f));
        assertFalse(EventHandlersHelper.passesNanoSaberSpawnRoll(0.031f));

        assertTrue(EventHandlersHelper.shouldRollFlintAndSteel(false, false));
        assertFalse(EventHandlersHelper.shouldRollFlintAndSteel(true, false));
        assertFalse(EventHandlersHelper.shouldRollFlintAndSteel(false, true));
        assertTrue(EventHandlersHelper.flintAndSteelFailed(50, 50));
        assertFalse(EventHandlersHelper.flintAndSteelFailed(49, 50));
    }

    @Test
    void harvestCheckBreakSpeedAndFallArmorDamageEnforceThresholds() {
        assertTrue(EventHandlersHelper.shouldDenyHarvestForGTToolsOnly(true));
        assertFalse(EventHandlersHelper.shouldDenyHarvestForGTToolsOnly(false));
        assertTrue(EventHandlersHelper.isHarvestLevelInsufficient(3, 2));
        assertFalse(EventHandlersHelper.isHarvestLevelInsufficient(2, 2));
        assertFalse(EventHandlersHelper.isHarvestLevelInsufficient(1, 2));

        assertEquals(7.5f, EventHandlersHelper.adjustBreakSpeed(10.0f, true, true, true, true), 1e-6f);
        assertEquals(10.0f, EventHandlersHelper.adjustBreakSpeed(10.0f, false, true, true, true), 1e-6f);
        assertEquals(10.0f, EventHandlersHelper.adjustBreakSpeed(10.0f, true, false, true, true), 1e-6f);
        assertEquals(10.0f, EventHandlersHelper.adjustBreakSpeed(10.0f, true, true, false, true), 1e-6f);
        assertEquals(10.0f, EventHandlersHelper.adjustBreakSpeed(10.0f, true, true, true, false), 1e-6f);

        assertEquals(-1, EventHandlersHelper.calculateFallArmorDamage(Float.NaN));
        assertEquals(-1, EventHandlersHelper.calculateFallArmorDamage(3.19f));
        assertEquals(2, EventHandlersHelper.calculateFallArmorDamage(3.2f));
        assertEquals(9, EventHandlersHelper.calculateFallArmorDamage(10.5f));
    }

    @Test
    void armorTypeChangeDetectsDifferentMetaVariantsOnSameArmorMetaItem() {
        assertTrue(EventHandlersHelper.shouldIgnoreEquipmentChange(true, false, false));
        assertTrue(EventHandlersHelper.shouldIgnoreEquipmentChange(false, true, false));
        assertTrue(EventHandlersHelper.shouldIgnoreEquipmentChange(false, false, true));
        assertFalse(EventHandlersHelper.shouldIgnoreEquipmentChange(false, false, false));

        assertFalse(EventHandlersHelper.isArmorTypeChanged(true, true, true, 0, 0));
        assertTrue(EventHandlersHelper.isArmorTypeChanged(true, false, false, 0, 1));
        assertTrue(EventHandlersHelper.isArmorTypeChanged(false, true, false, 1, 0));
        assertFalse(EventHandlersHelper.isArmorTypeChanged(false, false, true, 20, 20));
        assertTrue(EventHandlersHelper.isArmorTypeChanged(false, false, true, 20, 21));
        assertTrue(EventHandlersHelper.isArmorTypeChanged(false, false, false, 20, 20));
    }

    @Test
    void walkingSpeedBonusAndActionResolveAllFourTransitions() {
        assertEquals(0.25D, EventHandlersHelper.effectiveWalkingSpeedBonus(true, false, false, 0.25D));
        assertEquals(0.0D, EventHandlersHelper.effectiveWalkingSpeedBonus(false, false, false, 0.25D));
        assertEquals(0.0D, EventHandlersHelper.effectiveWalkingSpeedBonus(true, true, false, 0.25D));
        assertEquals(0.0D, EventHandlersHelper.effectiveWalkingSpeedBonus(true, false, true, 0.25D));

        assertEquals(EventHandlersHelper.WALK_ACTION_NONE,
                EventHandlersHelper.resolveWalkingSpeedAction(false, 0.0D, 0.0D));
        assertEquals(EventHandlersHelper.WALK_ACTION_APPLY,
                EventHandlersHelper.resolveWalkingSpeedAction(false, 0.0D, 0.3D));
        assertEquals(EventHandlersHelper.WALK_ACTION_NONE,
                EventHandlersHelper.resolveWalkingSpeedAction(true, 0.3D, 0.3D));
        assertEquals(EventHandlersHelper.WALK_ACTION_REMOVE,
                EventHandlersHelper.resolveWalkingSpeedAction(true, 0.3D, 0.0D));
        assertEquals(EventHandlersHelper.WALK_ACTION_REPLACE,
                EventHandlersHelper.resolveWalkingSpeedAction(true, 0.3D, 0.5D));
    }

    @Test
    void attributeExclusionUsesUuidValueEqualityRatherThanReferenceIdentity() {
        UUID walkingId = new UUID(100L, 200L);
        UUID deserializedWalkingId = new UUID(100L, 200L);
        UUID otherId = new UUID(300L, 400L);

        AttributeModifier add = new AttributeModifier(otherId, "add", 0.05D, 0);
        AttributeModifier pctBase = new AttributeModifier(otherId, "pct", 0.2D, 1);
        AttributeModifier walkBoost = new AttributeModifier(deserializedWalkingId, "walk", 0.5D, 2);
        AttributeModifier sprintBoost = new AttributeModifier(otherId, "sprint", 0.3D, 2);

        double withoutWalk = EventHandlersHelper.computeAttributeValueWithoutModifier(
                0.1D, Collections.singletonList(add), Collections.singletonList(pctBase),
                Arrays.asList(walkBoost, sprintBoost), walkingId);
        // base = 0.1 + 0.05 = 0.15; applied = 0.15 + 0.15 * 0.2 = 0.18; * (1 + 0.3) = 0.234
        assertEquals(0.234D, withoutWalk, 1e-9);

        double withAll = EventHandlersHelper.computeAttributeValueWithoutModifier(
                0.1D, Collections.singletonList(add), Collections.singletonList(pctBase),
                Arrays.asList(walkBoost, sprintBoost), null);
        assertEquals(0.234D * 1.5D, withAll, 1e-9);
    }

    @Test
    void adjustedFovCompensatesSpeedAndGuardsZeroOrNonFiniteInputs() {
        assertTrue(Float.isNaN(EventHandlersHelper.computeAdjustedFov(false, 0.15D, 0.1D, 0.0f, 1.0f)));
        assertTrue(Float.isNaN(EventHandlersHelper.computeAdjustedFov(false, 0.15D, 0.1D, Float.NaN, 1.0f)));
        assertTrue(Float.isNaN(EventHandlersHelper.computeAdjustedFov(false, 0.15D, 0.1D, Float.POSITIVE_INFINITY, 1.0f)));
        assertTrue(Float.isNaN(EventHandlersHelper.computeAdjustedFov(false, -0.5D, 0.5D, 0.5f, 1.0f)));
        assertTrue(Float.isNaN(EventHandlersHelper.computeAdjustedFov(false, Double.POSITIVE_INFINITY, 0.1D, 0.1f, 1.0f)));
        assertTrue(Float.isNaN(EventHandlersHelper.computeAdjustedFov(false, Double.NaN, 0.1D, 0.1f, 1.0f)));
        assertTrue(Float.isNaN(EventHandlersHelper.computeAdjustedFov(false, 0.15D, Double.NaN, 0.1f, 1.0f)));

        float walkFov = EventHandlersHelper.computeAdjustedFov(false, 0.2D, 0.1D, 0.1f, 1.5f);
        assertEquals(1.0f, walkFov, 1e-6f);
        float nonUnitFov = EventHandlersHelper.computeAdjustedFov(false, 0.2D, 0.15D, 0.1f, 1.5f);
        assertEquals(1.25f, nonUnitFov, 1e-5f);
        float flyFov = EventHandlersHelper.computeAdjustedFov(true, 0.2D, 0.15D, 0.1f, 1.65f);
        assertEquals(1.375f, flyFov, 1e-5f);
    }

    @Test
    void explosionFilterPreservesSingularityAndNonItems() {
        assertTrue(EventHandlersHelper.isSingularityEntityClass("appeng.entity.EntitySingularity"));
        assertFalse(EventHandlersHelper.isSingularityEntityClass("net.minecraft.entity.item.EntityItem"));
        assertFalse(EventHandlersHelper.isSingularityEntityClass(null));

        assertTrue(EventHandlersHelper.shouldRemoveExplosionEntity(true, true, "net.minecraft.entity.item.EntityItem"));
        assertFalse(EventHandlersHelper.shouldRemoveExplosionEntity(true, true, "appeng.entity.EntitySingularity"));
        assertFalse(EventHandlersHelper.shouldRemoveExplosionEntity(true, false, "net.minecraft.entity.item.EntityItem"));
        assertFalse(EventHandlersHelper.shouldRemoveExplosionEntity(false, true, "net.minecraft.entity.item.EntityItem"));
    }
}
