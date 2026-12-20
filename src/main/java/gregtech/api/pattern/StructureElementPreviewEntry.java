package gregtech.api.pattern;

import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureElementPreview;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Per-cell preview metadata consumed by JEI/projector tooling.
 *
 * <p>Carries the direct element preview plus its preview tooltip.
 */
public final class StructureElementPreviewEntry {

    @NotNull
    private final StructureElementPreview preview;
    @NotNull
    private final List<String> tooltip;
    @Nullable
    final StructureElementPreview.CandidateGroup selectedGroup;

    StructureElementPreviewEntry(@NotNull StructureElementPreview preview,
                                 @NotNull List<String> tooltip,
                                 @Nullable StructureElementPreview.CandidateGroup selectedGroup) {
        this.preview = Objects.requireNonNull(preview, "preview");
        this.tooltip = Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(tooltip, "tooltip")));
        this.selectedGroup = selectedGroup;
    }

    @NotNull
    public static StructureElementPreviewEntry of(@NotNull StructureElementPreview preview,
                                                  @NotNull List<String> tooltip) {
        return new StructureElementPreviewEntry(preview, tooltip, null);
    }

    @NotNull
    public static StructureElementPreviewEntry fromElement(@NotNull IStructureElement<?> element) {
        List<String> tooltip = new ArrayList<>();
        element.addPreviewTooltip(tooltip);
        return of(element.getPreview(), tooltip);
    }

    @NotNull
    public StructureElementPreview getPreview() {
        return preview;
    }

    @NotNull
    public List<String> getTooltip() {
        return tooltip;
    }

    @Nullable
    public StructureElementPreview.CandidateGroup getSelectedGroup() {
        return selectedGroup;
    }
}
