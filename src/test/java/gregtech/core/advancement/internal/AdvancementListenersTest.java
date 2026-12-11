package gregtech.core.advancement.internal;

import gregtech.core.advancement.criterion.BasicCriterion;

import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementRewards;
import net.minecraft.advancements.ICriterionTrigger.Listener;
import net.minecraft.advancements.PlayerAdvancements;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdvancementListenersTest {

    @Test
    void onlyMatchingListenersAreGrantedAndMayUnsubscribeDuringDispatch() {
        AdvancementListeners<BasicCriterion> listeners = new AdvancementListeners<>(null);
        List<String> granted = new ArrayList<>();
        Listener<BasicCriterion> matching = listener("match", true, listeners, granted);
        Listener<BasicCriterion> blocked = listener("blocked", false, listeners, granted);
        assertTrue(listeners.isEmpty());
        listeners.add(matching);
        listeners.add(matching);
        listeners.add(blocked);
        listeners.trigger(null);
        listeners.trigger(null);
        assertEquals(Collections.singletonList("match"), granted);
        assertFalse(listeners.isEmpty());
        listeners.remove(blocked);
        assertTrue(listeners.isEmpty());
    }

    private static Listener<BasicCriterion> listener(String name, boolean matches,
                                                     AdvancementListeners<BasicCriterion> listeners,
                                                     List<String> granted) {
        BasicCriterion criterion = new BasicCriterion() {

            @Override
            public boolean test(EntityPlayerMP player) {
                return matches;
            }
        };
        criterion.setId(new ResourceLocation("gregtech", name));
        Advancement advancement = new Advancement(criterion.getId(), null, null, AdvancementRewards.EMPTY,
                Collections.emptyMap(), new String[0][]);
        return new Listener<BasicCriterion>(criterion, advancement, name) {

            @Override
            public void grantCriterion(PlayerAdvancements player) {
                granted.add(name);
                listeners.remove(this);
            }
        };
    }
}
