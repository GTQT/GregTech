package gregtech.api.pattern;

import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.pattern.element.StructureElementCapability;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

final class StructureOperationContext {

    @Nullable
    private final StructureDefinition<?> definition;
    @NotNull
    private final MultiPiecePattern pattern;
    @NotNull
    private final PieceRuntimes runtimes;
    @NotNull
    private final String checkTracePath;
    @NotNull
    private final String detail;

    StructureOperationContext(@Nullable StructureDefinition<?> definition,
                              @NotNull MultiPiecePattern multiPiecePattern,
                              @NotNull PieceRuntimes pieceRuntimes) {
        this.definition = definition;
        this.pattern = multiPiecePattern;
        this.runtimes = pieceRuntimes;
        this.checkTracePath = definition == null ? "v3-typed-pattern" : "definition";
        this.detail = "pieces=" + multiPiecePattern.getPieceCount();
    }

    @Nullable
    StructureDefinition<?> definition() {
        return definition;
    }

    @NotNull
    MultiPiecePattern pattern() {
        return pattern;
    }

    @NotNull
    PieceRuntimes runtimes() {
        return runtimes;
    }

    @NotNull
    String checkTracePath() {
        return checkTracePath;
    }

    @NotNull
    String describe() {
        return detail;
    }

    @NotNull
    PieceRuntimes newCandidateRuntimes() {
        return new PieceRuntimes(pattern);
    }

    @NotNull
    StructureOperationDiagnostics diagnostics(@NotNull StructureEvaluationContext.Operation operation) {
        return StructureOperationDiagnostics.of(checkTracePath, operation.name(), detail, pattern.getPieceCount());
    }

    static boolean supportsSnapshotMatch(@NotNull MultiPiecePattern pattern) {
        for (StructurePiece piece : pattern.getPieceList()) {
            if (piece.isConditional() || !piece.hasSnapshotChecker()) {
                return false;
            }
            for (IStructureElement<?>[][] layer : piece.getTemplate().getElements()) {
                for (IStructureElement<?>[] row : layer) {
                    for (IStructureElement<?> element : row) {
                        if (element == null || !element.supports(StructureElementCapability.SNAPSHOT_MATCH)) {
                            return false;
                        }
                    }
                }
            }
        }
        return true;
    }
}
