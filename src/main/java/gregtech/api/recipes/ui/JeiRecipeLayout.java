package gregtech.api.recipes.ui;

import gregtech.api.mui.widget.ProgressBarSizing;
import gregtech.api.recipes.Recipe;
import gregtech.api.util.function.impl.TimedProgressSupplier;

import com.cleanroommc.modularui.drawable.UITexture;
import com.cleanroommc.modularui.widgets.ProgressWidget.Direction;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

public final class JeiRecipeLayout {

    @FunctionalInterface
    public interface Provider {
        JeiRecipeLayout createJeiLayout();
    }

    public final int width;
    public final int templateHeight;
    public final List<Slot> slots;
    public final List<Layer> layers;
    public final @Nullable Consumer<Recipe> onDraw;

    private JeiRecipeLayout(Builder builder) {
        width = builder.width;
        templateHeight = builder.templateHeight;
        slots = Collections.unmodifiableList(new ArrayList<>(builder.slots));
        layers = Collections.unmodifiableList(new ArrayList<>(builder.layers));
        onDraw = builder.onDraw;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static @Nullable JeiRecipeLayout resolve(Object ui, int itemInputs, int itemOutputs,
                                                     int fluidInputs, int fluidOutputs) {
        // Addons can pair a MUI2 machine panel with a custom createJeiUITemplate override.
        JeiRecipeLayout layout;
        if (ui instanceof Provider provider) {
            layout = Objects.requireNonNull(provider.createJeiLayout(), "Missing HEI layout");
        } else if (ui instanceof RecipeMapUI<?> standard && ui.getClass() == RecipeMapUI.class &&
                standard.usesMui2()) {
            layout = standard.createStandardJeiLayout(itemInputs, itemOutputs, fluidInputs, fluidOutputs);
        } else {
            return null;
        }
        for (Slot slot : layout.slots) {
            int limit = slot.fluid ? (slot.output ? fluidOutputs : fluidInputs) :
                    (slot.output ? itemOutputs : itemInputs);
            if (slot.index >= limit) {
                throw new IllegalArgumentException(ui.getClass().getName() + ": " + slot +
                        " exceeds capacity " + limit);
            }
        }
        return layout;
    }

    public int height(int propertyHeightShift) {
        return templateHeight * 2 / 3 + propertyHeightShift;
    }

    public static final class Slot {

        public final boolean fluid, output;
        public final int index, x, y;
        public final @Nullable UITexture overlay;

        private Slot(boolean fluid, boolean output, int index, int x, int y, @Nullable UITexture overlay) {
            this.fluid = fluid;
            this.output = output;
            this.index = index;
            this.x = x;
            this.y = y;
            this.overlay = overlay;
        }

        public int heiIndex(int itemInputs, int fluidInputs) {
            return output ? (fluid ? fluidInputs : itemInputs) + index : index;
        }

        @Override
        public String toString() {
            return (fluid ? "fluid" : "item") + (output ? " output " : " input ") + index;
        }
    }

    public static final class Layer {

        public final Function<Recipe, UITexture> texture;
        public final @Nullable Direction direction;
        public final int x, y, width, height;
        public final int imageSize;
        public final float startFraction, endFraction;
        private final int cycleMillis;

        private Layer(Function<Recipe, UITexture> texture, @Nullable Direction direction, int ticks,
                      int x, int y, int width, int height, int imageSize, float startFraction, float endFraction) {
            if (width <= 0 || height <= 0 || imageSize <= 0) {
                throw new IllegalArgumentException("Invalid HEI layer size");
            }
            if (direction != null && (ticks <= 0 || ticks > Integer.MAX_VALUE / 50)) {
                throw new IllegalArgumentException("Invalid HEI progress period: " + ticks);
            }
            if (!(0.0f <= startFraction && startFraction < endFraction && endFraction <= 1.0f)) {
                throw new IllegalArgumentException(
                        "Invalid HEI progress interval: " + startFraction + ".." + endFraction);
            }
            this.texture = Objects.requireNonNull(texture);
            this.direction = direction;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.imageSize = imageSize;
            this.startFraction = startFraction;
            this.endFraction = endFraction;
            this.cycleMillis = ticks * 50;
        }

        public float fraction(long elapsedMillis, boolean smooth) {
            if (direction == null) return 1.0f;
            double raw = TimedProgressSupplier.computeProgress(elapsedMillis, cycleMillis, false);
            return ProgressBarSizing.computeProgressUV(segmentFraction(raw), imageSize, smooth);
        }

        float segmentFraction(double raw) {
            if (raw <= startFraction) return 0.0f;
            if (raw >= endFraction) return 1.0f;
            return (float) ((raw - startFraction) / ((double) endFraction - startFraction));
        }
    }

    public static final class Builder {

        private int width = 176;
        private int templateHeight = 166;
        private final List<Slot> slots = new ArrayList<>();
        private final List<Layer> layers = new ArrayList<>();
        private Consumer<Recipe> onDraw;

        private Builder() {}

        public Builder size(int width, int templateHeight) {
            if (width <= 0 || templateHeight < 2 || templateHeight > Integer.MAX_VALUE / 2) {
                throw new IllegalArgumentException("Invalid HEI template size");
            }
            this.width = width;
            this.templateHeight = templateHeight;
            return this;
        }

        public Builder itemSlot(boolean output, int index, int x, int y) {
            return itemSlot(output, index, x, y, null);
        }

        public Builder itemSlot(boolean output, int index, int x, int y, @Nullable UITexture overlay) {
            return slot(new Slot(false, output, index, x, y, overlay));
        }

        public Builder fluidSlot(boolean output, int index, int x, int y) {
            return fluidSlot(output, index, x, y, null);
        }

        public Builder fluidSlot(boolean output, int index, int x, int y, @Nullable UITexture overlay) {
            return slot(new Slot(true, output, index, x, y, overlay));
        }

        private Builder slot(Slot next) {
            if (next.index < 0) throw new IllegalArgumentException("Negative slot index: " + next);
            for (Slot slot : slots) {
                if (slot.fluid == next.fluid && slot.output == next.output && slot.index == next.index) {
                    throw new IllegalArgumentException("Duplicate HEI slot: " + next);
                }
            }
            slots.add(next);
            return this;
        }

        public Builder image(UITexture texture, int x, int y, int width, int height) {
            Objects.requireNonNull(texture);
            layers.add(new Layer(recipe -> texture, null, 0, x, y, width, height, width, 0.0f, 1.0f));
            return this;
        }

        public Builder progress(UITexture texture, Direction direction, int ticks,
                                int x, int y, int width, int height) {
            Objects.requireNonNull(texture);
            return progressForRecipe(recipe -> texture, direction, ticks, x, y, width, height);
        }

        public Builder progressForRecipe(Function<Recipe, UITexture> texture, Direction direction, int ticks,
                                         int x, int y, int width, int height) {
            int imageSize = ProgressBarSizing.resolveAutoImageSize(direction, width, height);
            layers.add(new Layer(texture, direction, ticks, x, y, width, height, imageSize, 0.0f, 1.0f));
            return this;
        }

        public Builder progressSegment(UITexture texture, int x, int y, int width, int height, int imageSize,
                                       Direction direction, int durationTicks, float startFraction, float endFraction) {
            Objects.requireNonNull(texture);
            layers.add(new Layer(recipe -> texture, Objects.requireNonNull(direction), durationTicks,
                    x, y, width, height, imageSize, startFraction, endFraction));
            return this;
        }

        public Builder onDraw(Consumer<Recipe> draw) {
            onDraw = Objects.requireNonNull(draw);
            return this;
        }

        public JeiRecipeLayout build() {
            return new JeiRecipeLayout(this);
        }
    }
}
