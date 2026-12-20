package gregtech.api.pattern;

import gregtech.api.pattern.element.FormedStructureMetadata;
import gregtech.api.pattern.element.StructureCompiler;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * Repeatable piece positioned relative to a previously resolved piece center.
 */
public final class DynamicRepeatGroupPiece extends RepeatGroupPiece {

    private final String anchorPieceName;
    private final int[] anchorStep;

    public DynamicRepeatGroupPiece(@NotNull String name, @NotNull PieceTemplate template,
                                   @NotNull Vec3i staticOffset, @NotNull OffsetMode offsetMode,
                                   @Nullable StructureCondition<?> condition,
                                   int[] axes, int[][] ranges, int[] steps,
                                   @Nullable String[] channelNames, int[] centerOffset,
                                   @NotNull StructureCompiler.SearchStrategy strategy,
                                   @NotNull String anchorPieceName, @NotNull int[] anchorStep) {
        this(name, template, staticOffset, offsetMode, condition, axes, ranges, steps,
                channelNames, centerOffset, strategy, anchorPieceName, anchorStep, true);
    }

    public DynamicRepeatGroupPiece(@NotNull String name, @NotNull PieceTemplate template,
                                   @NotNull Vec3i staticOffset, @NotNull OffsetMode offsetMode,
                                   @Nullable StructureCondition<?> condition,
                                   int[] axes, int[][] ranges, int[] steps,
                                   @Nullable String[] channelNames, int[] centerOffset,
                                   @NotNull StructureCompiler.SearchStrategy strategy,
                                   @NotNull String anchorPieceName, @NotNull int[] anchorStep,
                                   boolean toolingVisible) {
        super(name, template, staticOffset, offsetMode, condition,
                axes, ranges, steps, channelNames, centerOffset, strategy, toolingVisible);
        this.anchorPieceName = Objects.requireNonNull(anchorPieceName, "anchorPieceName must not be null");
        Objects.requireNonNull(anchorStep, "anchorStep must not be null");
        if (anchorStep.length != 3) {
            throw new IllegalArgumentException("anchorStep must be a 3-element array (right, up, back)");
        }
        this.anchorStep = anchorStep.clone();
    }

    @NotNull
    public String getAnchorPieceName() {
        return anchorPieceName;
    }

    @NotNull
    public int[] getAnchorStep() {
        return anchorStep.clone();
    }

    @NotNull
    @Override
    public BlockPos getCenterPos(@NotNull BlockPos controllerPos,
                                 @NotNull StructureOrientation orientation,
                                 @Nullable FormedStructureMetadata prior) {
        if (prior == null) {
            return super.getCenterPos(controllerPos, orientation);
        }
        BlockPos anchorCenter = prior.getPieceCenter(anchorPieceName);
        if (anchorCenter == null) {
            return super.getCenterPos(controllerPos, orientation);
        }
        int[] anchorReps = prior.getPieceRepeats(anchorPieceName);
        int count = anchorReps.length == 0 ? 1 : anchorReps[0];
        Vec3i offset = getOffset();
        int[] dynamic = {
                offset.getX() + anchorStep[0] * count,
                offset.getY() + anchorStep[1] * count,
                offset.getZ() + anchorStep[2] * count
        };
        return getOffsetMode().apply(anchorCenter, dynamic, orientation);
    }

}
