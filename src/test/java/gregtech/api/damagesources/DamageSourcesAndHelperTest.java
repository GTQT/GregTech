package gregtech.api.damagesources;

import gregtech.api.items.toolitem.IGTTool;

import net.minecraft.entity.Entity;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSource;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DamageSourcesAndHelperTest {

    @BeforeAll
    static void init() {
        Bootstrap.register();
    }

    @Test
    void damageSourceHelperFormatsKeysAndCreatesAppropriateSources() {
        assertEquals("death.attack.wrench", DamageSourceHelper.formatToolDeathKey("wrench"));
        Item toolItem = mock(Item.class, withSettings().useConstructor().extraInterfaces(IGTTool.class));
        when(((IGTTool) toolItem).getToolId()).thenReturn("hammer");
        DamageSource toolSrc = DamageSourceHelper.createEntityDamageSource("player", null, new ItemStack(toolItem));
        assertTrue(toolSrc instanceof DamageSourceTool);
        assertEquals("player", toolSrc.getDamageType());
        DamageSource nonTool = DamageSourceHelper.createEntityDamageSource("mob", null, new ItemStack(Items.IRON_INGOT));
        assertFalse(nonTool instanceof DamageSourceTool);
        assertTrue(nonTool instanceof EntityDamageSource);
        DamageSource empty = DamageSourceHelper.createEntityDamageSource("mob", null, ItemStack.EMPTY);
        assertFalse(empty instanceof DamageSourceTool);
    }

    @Test
    void shouldUseCustomDeathMessageCoversAllBooleanCombinations() {
        Entity e = mock(Entity.class);
        assertTrue(DamageSourceHelper.shouldUseCustomDeathMessage("k", e, true));
        assertFalse(DamageSourceHelper.shouldUseCustomDeathMessage(null, e, true));
        assertFalse(DamageSourceHelper.shouldUseCustomDeathMessage("k", null, true));
        assertFalse(DamageSourceHelper.shouldUseCustomDeathMessage("k", e, false));
        assertFalse(DamageSourceHelper.shouldUseCustomDeathMessage(null, null, false));
        assertFalse(DamageSourceHelper.shouldUseCustomDeathMessage(null, e, false));
        assertFalse(DamageSourceHelper.shouldUseCustomDeathMessage("k", null, false));
        assertFalse(DamageSourceHelper.shouldUseCustomDeathMessage(null, null, true));
    }

    @Test
    void damageSourcesExposeStableSingletonsAndHandleNullEntities() {
        assertSame(DamageSources.getExplodingDamage(), DamageSources.getExplodingDamage());
        assertSame(DamageSources.getHeatDamage(), DamageSources.getHeatDamage());
        assertSame(DamageSources.getFrostDamage(), DamageSources.getFrostDamage());
        assertSame(DamageSources.getChemicalDamage(), DamageSources.getChemicalDamage());
        assertSame(DamageSources.getElectricDamage(), DamageSources.getElectricDamage());
        assertSame(DamageSources.getRadioactiveDamage(), DamageSources.getRadioactiveDamage());
        assertSame(DamageSources.getTurbineDamage(), DamageSources.getTurbineDamage());
        assertEquals("player", DamageSources.getPlayerDamage(null).getDamageType());
        assertEquals("mob", DamageSources.getMobDamage(null).getDamageType());
    }

    @Test
    void hotItemDamageSourceCarriesTheDamagingStack() {
        ItemStack stack = new ItemStack(Items.IRON_INGOT);
        DamageSource source = DamageSources.getHotItemDamage(stack);

        assertTrue(source instanceof DamageSources.DamageSourceHotItem);
        assertSame(stack, ((DamageSources.DamageSourceHotItem) source).getDamagingStack());
        assertEquals("heat", source.getDamageType());
    }

    @Test
    void coldItemDamageSourceCarriesTheDamagingStack() {
        ItemStack stack = new ItemStack(Items.IRON_INGOT);
        DamageSource source = DamageSources.getColdItemDamage(stack);

        assertTrue(source instanceof DamageSources.DamageSourceColdItem);
        assertSame(stack, ((DamageSources.DamageSourceColdItem) source).getDamagingStack());
        assertEquals("frost", source.getDamageType());
    }
}
