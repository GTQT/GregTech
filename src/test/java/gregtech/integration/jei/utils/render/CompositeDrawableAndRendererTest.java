package gregtech.integration.jei.utils.render;

import net.minecraft.client.util.ITooltipFlag;

import mezz.jei.api.ingredients.IIngredientRenderer;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CompositeDrawableAndRendererTest {

    @Test
    void compositeDrawableStoresDimensionsAndRunsRenderStepsInOrder() {
        List<String> trace = new ArrayList<>();
        CompositeDrawable drawable = CompositeDrawable.startBuilder(48, 96)
                .then(() -> trace.add("runnable"))
                .then((mc, x, y) -> trace.add("node:" + x + "," + y))
                .build();

        assertEquals(96, drawable.getWidth());
        assertEquals(48, drawable.getHeight());

        drawable.draw(null, 12, 34);
        assertEquals(Arrays.asList("runnable", "node:12,34"), trace);
    }

    @Test
    void compositeRendererRunsStepsInOrderAndDelegatesSuppliers() {
        List<String> trace = new ArrayList<>();
        CompositeRenderer<String> renderer = CompositeRenderer.<String>startBuilder(
                (mc, ing, flag) -> Collections.singletonList("tip:" + ing),
                (mc, ing) -> null)
                .then(() -> trace.add("first"))
                .then((mc, x, y, ing) -> trace.add(ing + "@" + x + "," + y))
                .build();

        renderer.render(null, 5, 9, "iron");
        assertEquals(Arrays.asList("first", "iron@5,9"), trace);
        assertEquals(Collections.singletonList("tip:iron"),
                renderer.getTooltip(null, "iron", ITooltipFlag.TooltipFlags.NORMAL));
        assertNull(renderer.getFontRenderer(null, "iron"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void compositeRendererStartBuilderFromIngredientRendererDelegatesTooltipAndFont() {
        IIngredientRenderer<String> delegate = Mockito.mock(IIngredientRenderer.class);
        List<String> expectedTooltip = Arrays.asList("Line 1", "Line 2");
        Mockito.when(delegate.getTooltip(null, "copper", ITooltipFlag.TooltipFlags.ADVANCED))
                .thenReturn(expectedTooltip);
        Mockito.when(delegate.getFontRenderer(null, "copper")).thenReturn(null);

        CompositeRenderer<String> renderer = CompositeRenderer.startBuilder(delegate).build();
        assertEquals(expectedTooltip, renderer.getTooltip(null, "copper", ITooltipFlag.TooltipFlags.ADVANCED));
        assertNull(renderer.getFontRenderer(null, "copper"));
        Mockito.verify(delegate).getTooltip(null, "copper", ITooltipFlag.TooltipFlags.ADVANCED);
        Mockito.verify(delegate).getFontRenderer(null, "copper");
    }
}
