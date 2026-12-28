package gregtech.api.recipes.ui;

import com.cleanroommc.modularui.widgets.ProgressWidget.Direction;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JeiRecipeLayoutTest {

    @Test
    void sparseSlotsRetainLocalIndicesAndSeparateOutputOffsets() {
        JeiRecipeLayout layout = JeiRecipeLayout.builder()
                .itemSlot(true, 0, 140, 10)
                .fluidSlot(true, 0, 140, 30)
                .itemSlot(false, 16, 4, 2)
                .fluidSlot(false, 1, 22, 2)
                .build();
        assertSame(layout, JeiRecipeLayout.resolve((JeiRecipeLayout.Provider) () -> layout, 16 + 1, 1, 2, 1));
        assertEquals(17, layout.slots.get(0).heiIndex(17, 2));
        assertEquals(2, layout.slots.get(1).heiIndex(17, 2));
        assertEquals(16, layout.slots.get(2).heiIndex(17, 2));
        assertEquals(1, layout.slots.get(3).heiIndex(17, 2));
        assertEquals(0, layout.slots.get(0).index);
        assertTrue(layout.slots.get(1).output);
        assertFalse(layout.slots.get(3).output);
    }

    @Test
    void capacityComesFromTheMapRatherThanVisibleSlotCount() {
        JeiRecipeLayout.Provider itemsIn = () -> JeiRecipeLayout.builder().itemSlot(false, 4, 1, 1).build();
        JeiRecipeLayout.Provider itemsOut = () -> JeiRecipeLayout.builder().itemSlot(true, 1, 1, 1).build();
        JeiRecipeLayout.Provider fluidsIn = () -> JeiRecipeLayout.builder().fluidSlot(false, 2, 1, 1).build();
        JeiRecipeLayout.Provider fluidsOut = () -> JeiRecipeLayout.builder().fluidSlot(true, 3, 1, 1).build();
        for (JeiRecipeLayout.Provider provider : new JeiRecipeLayout.Provider[] {
                itemsIn, itemsOut, fluidsIn, fluidsOut }) {
            assertThrows(IllegalArgumentException.class, () -> JeiRecipeLayout.resolve(provider, 4, 1, 2, 3));
        }
        assertThrows(IllegalArgumentException.class, () -> JeiRecipeLayout.builder().fluidSlot(false, -1, 0, 0));
    }

    @Test
    void duplicateIndicesAreRejectedOnlyWithinTheSameGroup() {
        JeiRecipeLayout.Builder builder = JeiRecipeLayout.builder()
                .itemSlot(false, 0, 10, -3)
                .itemSlot(true, 0, 95, 6)
                .fluidSlot(false, 0, 10, 45)
                .fluidSlot(true, 0, 95, 45);
        assertThrows(IllegalArgumentException.class, () -> builder.itemSlot(false, 0, 40, 6));
        assertThrows(IllegalArgumentException.class, () -> builder.fluidSlot(true, 0, 60, 6));
        assertEquals(4, builder.build().slots.size());
        assertEquals(-3, builder.build().slots.get(0).y);
    }

    @Test
    void layoutIsASnapshotAndPropertySpaceIsAddedAfterScaling() {
        JeiRecipeLayout.Builder builder = JeiRecipeLayout.builder().size(170, 164).itemSlot(false, 0, 28, 39);
        JeiRecipeLayout collider = builder.build();
        builder.size(170, 270).fluidSlot(true, 0, 154, 28);
        assertEquals(170, collider.width);
        assertEquals(136, collider.height(27));
        assertEquals(180, builder.build().height(0));
        assertEquals(1, collider.slots.size());
        assertThrows(UnsupportedOperationException.class, collider.slots::clear);
        assertThrows(UnsupportedOperationException.class, collider.layers::clear);
        assertThrows(IllegalArgumentException.class, () -> builder.size(0, 166));
    }

    @Test
    void progressQuantizesOnItsActiveAxisAndWrapsAtTheTickPeriod() {
        for (Direction direction : Direction.values()) {
            JeiRecipeLayout.Layer bar = bar(direction, 40, 20, 12);
            boolean vertical = direction == Direction.UP || direction == Direction.DOWN;
            assertSame(direction, bar.direction);
            assertEquals(vertical ? 12 : 20, bar.imageSize);
            assertEquals(0.375f, bar.fraction(750, true));
            assertEquals(vertical ? 4f / 12 : 7f / 20, bar.fraction(750, false));
            assertEquals(0f, bar.fraction(2000, false));
            assertEquals(0.5f, bar.fraction(3000, false));
        }
    }

    @Test
    void invalidProgressSizesAndPeriodsFailBeforeRendering() {
        assertThrows(IllegalArgumentException.class, () -> bar(Direction.RIGHT, 200, 0, 20));
        assertThrows(IllegalArgumentException.class, () -> bar(Direction.UP, 200, 20, -1));
        assertThrows(IllegalArgumentException.class, () -> bar(Direction.LEFT, 0, 20, 20));
        assertThrows(IllegalArgumentException.class, () -> bar(Direction.DOWN, Integer.MAX_VALUE, 20, 20));
        JeiRecipeLayout.Layer vertical = bar(Direction.UP, 200, 3, 12);
        assertEquals(12, vertical.imageSize);
        assertEquals(0f, vertical.fraction(1, false));
        assertTrue(Float.isFinite(vertical.fraction(9999, false)));
    }

    @Test
    void explicitProvidersAreValidatedWithoutInvokingTheDrawHook() {
        assertFalse(JeiRecipeLayout.Provider.class.isAssignableFrom(RecipeMapUI.class));
        assertNull(JeiRecipeLayout.resolve(new Object(), 1, 1, 1, 1));
        assertNull(JeiRecipeLayout.resolve(null, 1, 1, 1, 1));
        JeiRecipeLayout.Provider missing = () -> null;
        assertThrows(NullPointerException.class, () -> JeiRecipeLayout.resolve(missing, 1, 1, 1, 1));

        AtomicInteger draws = new AtomicInteger();
        JeiRecipeLayout layout = JeiRecipeLayout.builder().onDraw(recipe -> draws.incrementAndGet()).build();
        JeiRecipeLayout.Provider provider = () -> layout;
        assertSame(layout, JeiRecipeLayout.resolve(provider, 0, 0, 0, 0));
        assertEquals(0, draws.get());
        layout.onDraw.accept(null);
        assertEquals(1, draws.get());
    }

    private static JeiRecipeLayout.Layer bar(Direction direction, int ticks, int width, int height) {
        return JeiRecipeLayout.builder().progressForRecipe(recipe -> {
            throw new AssertionError("Texture lookup requires a bound recipe");
        }, direction, ticks, 3, 11, width, height).build().layers.get(0);
    }
}
