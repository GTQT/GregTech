package gregtech.core.advancement;

import gregtech.api.GregTechAPI;
import gregtech.api.advancement.IAdvancementCriterion;
import gregtech.api.advancement.IAdvancementManager;
import gregtech.api.advancement.IAdvancementTrigger;
import gregtech.api.modules.IModuleManager;
import gregtech.api.modules.ModuleStage;
import gregtech.core.advancement.criterion.BasicCriterion;
import gregtech.core.advancement.criterion.DeathCriterion;
import gregtech.core.advancement.internal.AdvancementListeners;
import gregtech.core.advancement.internal.AdvancementManager;
import gregtech.core.advancement.internal.AdvancementTrigger;
import gregtech.core.advancement.internal.AdvancementTriggerHelper;

import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementRewards;
import net.minecraft.advancements.ICriterionTrigger.Listener;
import net.minecraft.advancements.PlayerAdvancements;
import net.minecraft.util.ResourceLocation;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AdvancementSystemTest {

    @Test
    void criteriaExposeDefaultIdMutatorsAndNullSafeTests() {
        BasicCriterion basic = new BasicCriterion();
        assertEquals(new ResourceLocation("MISSING"), basic.getId());
        assertTrue(basic.test(null));
        ResourceLocation custom = new ResourceLocation("gregtech", "custom_trigger");
        basic.setId(custom);
        assertEquals(custom, basic.getId());
        assertEquals("AbstractCriterion{id=gregtech:custom_trigger}", basic.toString());

        DeathCriterion death = new DeathCriterion();
        assertFalse(death.test(null));
        assertTrue(AdvancementTriggerHelper.shouldTriggerDeath(true, false));
        assertFalse(AdvancementTriggerHelper.shouldTriggerDeath(true, true));
        assertFalse(AdvancementTriggerHelper.shouldTriggerDeath(false, false));
        assertFalse(AdvancementTriggerHelper.shouldTriggerDeath(false, true));
    }

    @Test
    void validateRegistrationChecksStageAndArguments() {
        BasicCriterion c = new BasicCriterion();
        assertEquals(AdvancementTriggerHelper.REGISTER_OK,
                AdvancementTriggerHelper.validateRegistration(false, "heat_death", c));
        assertEquals(AdvancementTriggerHelper.REGISTER_PAST_PRE_INIT,
                AdvancementTriggerHelper.validateRegistration(true, "heat_death", c));
        assertEquals(AdvancementTriggerHelper.REGISTER_INVALID_ARG,
                AdvancementTriggerHelper.validateRegistration(false, null, c));
        assertEquals(AdvancementTriggerHelper.REGISTER_INVALID_ARG,
                AdvancementTriggerHelper.validateRegistration(false, "", c));
        assertEquals(AdvancementTriggerHelper.REGISTER_INVALID_ARG,
                AdvancementTriggerHelper.validateRegistration(false, "heat_death", null));
    }

    @Test
    void helperManagesListenerBucketsAndDispatchesTriggers() {
        Map<String, AdvancementListeners<BasicCriterion>> map = new HashMap<>();
        List<String> granted = new ArrayList<>();
        Listener<BasicCriterion> l1 = makeListener("a", granted);
        Listener<BasicCriterion> l2 = makeListener("b", granted);

        AdvancementTriggerHelper.addListener(map, "p1", k -> new AdvancementListeners<>(null), l1);
        AdvancementTriggerHelper.addListener(map, "p1", k -> new AdvancementListeners<>(null), l2);
        assertEquals(1, map.size());
        assertTrue(AdvancementTriggerHelper.trigger(map, "p1", null));
        assertEquals(2, granted.size());
        assertFalse(AdvancementTriggerHelper.trigger(map, "missing", null));
        assertFalse(AdvancementTriggerHelper.trigger(map, null, null));

        AdvancementTriggerHelper.removeListener(map, "missing", l1);
        AdvancementTriggerHelper.removeListener(map, "p1", l1);
        assertEquals(1, map.size());
        AdvancementTriggerHelper.removeListener(map, "p1", l2);
        assertTrue(map.isEmpty());

        AdvancementTriggerHelper.addListener(map, "p2", k -> new AdvancementListeners<>(null), l1);
        AdvancementTriggerHelper.removeAllListeners(map, "p2");
        assertTrue(map.isEmpty());
    }

    @Test
    void advancementTriggerExposesIdCriterionAndHandlesNullPlayer() {
        BasicCriterion criterion = new BasicCriterion();
        AdvancementTrigger<BasicCriterion> trigger = new AdvancementTrigger<>("first_cover_place", criterion);
        assertEquals(new ResourceLocation("gregtech", "first_cover_place"), trigger.getId());
        assertSame(criterion, trigger.deserializeInstance(new JsonObject(), null));
        trigger.trigger(null);
    }

    @Test
    void advancementManagerGuardsStageAndInvalidArguments() {
        IModuleManager previous = GregTechAPI.moduleManager;
        try {
            IModuleManager pastPreInit = mock(IModuleManager.class);
            when(pastPreInit.hasPassedStage(ModuleStage.PRE_INIT)).thenReturn(true);
            GregTechAPI.moduleManager = pastPreInit;
            assertNull(AdvancementManager.getInstance().registerTrigger("late", new BasicCriterion()));

            IModuleManager preInit = mock(IModuleManager.class);
            when(preInit.hasPassedStage(ModuleStage.PRE_INIT)).thenReturn(false);
            GregTechAPI.moduleManager = preInit;
            assertThrows(IllegalArgumentException.class,
                    () -> AdvancementManager.getInstance().registerTrigger("", new BasicCriterion()));
            assertThrows(IllegalArgumentException.class,
                    () -> AdvancementManager.getInstance().registerTrigger("valid", null));
        } finally {
            GregTechAPI.moduleManager = previous;
        }
    }

    @Test
    void advancementTriggersRegistersAllTenExpectedTriggers() {
        IAdvancementManager previousManager = GregTechAPI.advancementManager;
        IAdvancementTrigger<?>[] saved = snapshotTriggers();
        Map<String, IAdvancementCriterion> registered = new LinkedHashMap<>();
        try {
            GregTechAPI.advancementManager = new IAdvancementManager() {
                @Override
                public <T extends IAdvancementCriterion> IAdvancementTrigger<T> registerTrigger(String id, T c) {
                    registered.put(id, c);
                    return new AdvancementTrigger<>(id, c);
                }
            };
            AdvancementTriggers.register();
            assertEquals(10, registered.size());
            for (String id : new String[] { "rotor_holder_death", "electrocution_death", "steam_vent_death",
                    "heat_death", "cold_death", "chemical_death" }) {
                assertTrue(registered.get(id) instanceof DeathCriterion, id);
            }
            for (String id : new String[] { "first_cover_place", "machine_explosion", "cable_burn",
                    "wash_dust_cauldron" }) {
                assertTrue(registered.get(id) instanceof BasicCriterion, id);
            }
        } finally {
            GregTechAPI.advancementManager = previousManager;
            restoreTriggers(saved);
        }
    }

    private static Listener<BasicCriterion> makeListener(String name, List<String> granted) {
        BasicCriterion c = new BasicCriterion();
        c.setId(new ResourceLocation("gregtech", name));
        Advancement adv = new Advancement(c.getId(), null, null, AdvancementRewards.EMPTY,
                Collections.emptyMap(), new String[0][]);
        return new Listener<BasicCriterion>(c, adv, name) {

            @Override
            public void grantCriterion(PlayerAdvancements player) {
                granted.add(name);
            }
        };
    }

    private static IAdvancementTrigger<?>[] snapshotTriggers() {
        return new IAdvancementTrigger<?>[] {
                AdvancementTriggers.ROTOR_HOLDER_DEATH, AdvancementTriggers.ELECTROCUTION_DEATH,
                AdvancementTriggers.STEAM_VENT_DEATH, AdvancementTriggers.HEAT_DEATH,
                AdvancementTriggers.COLD_DEATH, AdvancementTriggers.CHEMICAL_DEATH,
                AdvancementTriggers.FIRST_COVER_PLACE, AdvancementTriggers.MACHINE_EXPLOSION,
                AdvancementTriggers.CABLE_BURN, AdvancementTriggers.WASH_DUST_CAULDRON
        };
    }

    private static void restoreTriggers(IAdvancementTrigger<?>[] saved) {
        AdvancementTriggers.ROTOR_HOLDER_DEATH = saved[0];
        AdvancementTriggers.ELECTROCUTION_DEATH = saved[1];
        AdvancementTriggers.STEAM_VENT_DEATH = saved[2];
        AdvancementTriggers.HEAT_DEATH = saved[3];
        AdvancementTriggers.COLD_DEATH = saved[4];
        AdvancementTriggers.CHEMICAL_DEATH = saved[5];
        AdvancementTriggers.FIRST_COVER_PLACE = saved[6];
        AdvancementTriggers.MACHINE_EXPLOSION = saved[7];
        AdvancementTriggers.CABLE_BURN = saved[8];
        AdvancementTriggers.WASH_DUST_CAULDRON = saved[9];
    }
}
