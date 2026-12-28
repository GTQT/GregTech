package gregtech.api.metatileentity.multiblock;

import net.minecraft.util.text.ITextComponent;

import java.util.List;

public interface IProgressBarMultiblock {

    default boolean showProgressBar() {
        return true;
    }

    /**
     * Can optionally have two progress bars side-by-side. Can support up to 3 bars. Any other values will default to 1.
     */
    default int getNumProgressBars() {
        return 1;
    }

    /** Fill percentages, formatted as a double from [0, 1] of the progress bar(s). */
    double getFillPercentage(int index);

    /**
     * Add hover text to your progress bar(s).
     *
     * @param index The index, 0, 1, or 2, of your progress bar. Only relevant if you have multiple bars.
     */
    default void addBarHoverText(List<ITextComponent> hoverList, int index) {}
}
