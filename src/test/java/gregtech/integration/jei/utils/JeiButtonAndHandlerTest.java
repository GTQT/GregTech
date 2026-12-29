package gregtech.integration.jei.utils;

import gregtech.api.mui.GTGuiTextures;
import gregtech.integration.jei.recipe.IntCircuitRecipeWrapper;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import com.cleanroommc.modularui.drawable.UITexture;
import mezz.jei.api.ISubtypeRegistry.ISubtypeInterpreter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JeiButtonAndHandlerTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void jeiButtonHandlesHoverTooltipsAndClickAction() {
        JeiButton.ClickAction action = (mc, mx, my, btn) -> true;
        boolean[] active = { true };
        JeiButton button = new JeiButton(10.0f, 20.0f, 16, 12)
                .setClickAction(action)
                .setActiveSupplier(() -> active[0]);

        List<String> lines = new ArrayList<>();
        button.buildTooltip(lines);
        assertTrue(lines.isEmpty());

        assertSame(button, button.setTooltipBuilder(list -> list.add("Click me")));
        button.buildTooltip(lines);
        assertEquals(Collections.singletonList("Click me"), lines);
        assertSame(action, button.getClickAction());

        assertTrue(button.isHovering(10, 20));
        assertTrue(button.isHovering(26, 32));
        assertFalse(button.isHovering(27, 25));
        active[0] = false;
        assertFalse(button.isHovering(15, 25));
    }

    @Test
    void jeiButtonRenderDrawsTexturesOnlyWhenActive() {
        List<float[]> clearDraws = new ArrayList<>();
        List<float[]> infoDraws = new ArrayList<>();
        UITexture first = recordingTexture(GTGuiTextures.BUTTON_CLEAR_GRID, clearDraws);
        UITexture second = recordingTexture(GTGuiTextures.INFO_ICON, infoDraws);
        boolean[] active = { true };
        JeiButton button = new JeiButton(166, 2, 10, 10)
                .setTextures(first, second)
                .setActiveSupplier(() -> active[0]);

        button.render(null, 176, 100, 166, 2);
        float[] bounds = { 166, 2, 10, 10 };
        assertArrayEquals(bounds, clearDraws.get(0), 0.0f);
        assertArrayEquals(bounds, infoDraws.get(0), 0.0f);
        active[0] = false;
        button.render(null, 176, 100, 166, 2);
        assertEquals(1, clearDraws.size());
        assertEquals(1, infoDraws.size());
    }

    private static UITexture recordingTexture(UITexture icon, List<float[]> draws) {
        return new UITexture(icon.getLocation(), icon.u0, icon.v0, icon.u1, icon.v1, null) {
            @Override
            public void draw(float x, float y, float width, float height) {
                draws.add(new float[] { x, y, width, height });
            }
        };
    }

    @Test
    void metaItemSubtypeHandlerAndIntCircuitWrapperHandleNullEmptyAndNonMetaItems() {
        MetaItemSubtypeHandler subtypeHandler = new MetaItemSubtypeHandler();
        assertEquals(ISubtypeInterpreter.NONE, subtypeHandler.apply(null));
        assertEquals(ISubtypeInterpreter.NONE, subtypeHandler.apply(ItemStack.EMPTY));
        assertEquals(ISubtypeInterpreter.NONE, subtypeHandler.apply(new ItemStack(Items.IRON_INGOT)));

        Collection<IntCircuitRecipeWrapper> wrappers = IntCircuitRecipeWrapper.create();
        assertEquals(2, wrappers.size());
        List<IntCircuitRecipeWrapper> list = new ArrayList<>(wrappers);
        assertTrue(list.get(0).input);
        assertFalse(list.get(1).input);
    }
}
