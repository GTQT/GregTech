package gregtech.integration.jei.utils;

import gregtech.api.gui.impl.ModularUIContainer;
import gregtech.api.gui.impl.ModularUIGui;
import gregtech.api.gui.resources.IGuiTexture;
import gregtech.integration.jei.recipe.IntCircuitRecipeWrapper;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import mezz.jei.api.ISubtypeRegistry.ISubtypeInterpreter;
import mezz.jei.api.gui.IRecipeLayout;
import mezz.jei.api.recipe.IRecipeCategory;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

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
        IGuiTexture tex1 = Mockito.mock(IGuiTexture.class);
        IGuiTexture tex2 = Mockito.mock(IGuiTexture.class);
        boolean[] active = { true };
        JeiButton button = new JeiButton(10.0f, 20.0f, 16, 12)
                .setTextures(tex1, tex2)
                .setActiveSupplier(() -> active[0]);

        button.render(null, 100, 100, 15, 25);
        Mockito.verify(tex1).draw(10.0f, 20.0f, 16, 12);
        Mockito.verify(tex2).draw(10.0f, 20.0f, 16, 12);

        active[0] = false;
        button.render(null, 100, 100, 15, 25);
        Mockito.verifyNoMoreInteractions(tex1, tex2);
    }

    @Test
    void modularUiGuiHandlerExposesTypesAndRejectsBlacklistedCategories() {
        IRecipeTransferHandlerHelper helper = Mockito.mock(IRecipeTransferHandlerHelper.class);
        IRecipeTransferError internalError = Mockito.mock(IRecipeTransferError.class);
        IRecipeLayout layout = Mockito.mock(IRecipeLayout.class);
        IRecipeCategory<?> category = Mockito.mock(IRecipeCategory.class);
        Mockito.when(helper.createInternalError()).thenReturn(internalError);
        Mockito.doReturn(category).when(layout).getRecipeCategory();
        Mockito.when(category.getUid()).thenReturn("gregtech:blacklisted");

        ModularUIGuiHandler handler = new ModularUIGuiHandler(helper);
        handler.blacklistCategory("gregtech:blacklisted");
        handler.setValidHandlers(widget -> false);
        handler.onComplete();

        assertEquals(ModularUIGui.class, handler.getGuiContainerClass());
        assertEquals(ModularUIContainer.class, handler.getContainerClass());
        assertTrue(handler.getGuiExtraAreas(null).isEmpty());
        assertSame(internalError, handler.transferRecipe(null, layout, null, false, false));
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
