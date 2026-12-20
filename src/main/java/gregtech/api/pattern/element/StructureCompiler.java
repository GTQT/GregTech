package gregtech.api.pattern.element;

import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.pattern.AbilityGroupLimit;
import gregtech.api.pattern.DynamicOffsetPiece;
import gregtech.api.pattern.DynamicRepeatGroupPiece;
import gregtech.api.pattern.MultiPiecePattern;
import gregtech.api.pattern.PieceTemplate;
import gregtech.api.pattern.PieceTemplateCompiler;
import gregtech.api.pattern.RepeatGroupPiece;
import gregtech.api.pattern.StructureIncrementalSupport;
import gregtech.api.pattern.StructurePiece;
import gregtech.api.pattern.element.impl.AbilityElement;
import gregtech.api.pattern.element.impl.ChainElement;
import gregtech.api.pattern.element.impl.CountedElement;
import gregtech.api.pattern.element.impl.HatchElement;
import gregtech.api.pattern.element.impl.MetaTileEntityElement;
import gregtech.api.pattern.element.impl.WrapperElement;
import gregtech.api.util.BlockInfo;
import gregtech.api.util.RelativeDirection;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Unified compilation entry point: StructureDefinition → MultiPiecePattern.
 *
 * <p>Each {@link IStructurePiece} produces at most 1 {@link StructurePiece}:
 * <ul>
 *   <li>Fixed piece → 1 × StructurePiece</li>
 *   <li>Repeatable piece → 1 × RepeatGroupPiece (with search strategy auto-selected)</li>
 * </ul>
 *
 * <p>Search strategy selection (axis-separable auto-dispatch):
 * <ul>
 *   <li>Single axis → SLIDING_1D</li>
 *   <li>Multi-axis axis-separable shape → INDEPENDENT_1D</li>
 *   <li>Multi-axis coupled shape → NESTED_BACKTRACKING</li>
 * </ul>
 */
public final class StructureCompiler {

    private StructureCompiler() {}

    // --- Search strategy enum ---

    /**
     * Search strategy for repeatable pieces.
     * Selected at compile time based on base shape and axis count.
     */
    public enum SearchStrategy {
        /** Single 1D sliding window (single axis). */
        SLIDING_1D,
        /** Independent 1D per axis (multi-axis axis-separable shape). */
        INDEPENDENT_1D,
        /** Nested backtracking (multi-axis non-tensor). */
        NESTED_BACKTRACKING
    }

    // --- Main compilation entry point ---

    /**
     * Compile a StructureDefinition into a MultiPiecePattern.
     *
     * @param def the structure definition to compile
     * @return the compiled multi-piece pattern
     */
    @NotNull
    public static MultiPiecePattern compile(@NotNull StructureDefinition<?> def) {
        List<StructurePiece> pieces = new ArrayList<>();

        // Track the centerOffset from the first piece that has an isCenter element.
        // Subsequent pieces without isCenter and with default centerOffset {0,0,0}
        // will inherit this reference centerOffset so that their template is aligned
        // with the first piece (e.g. a "body" piece aligns with the "bottom" piece
        // that contains the controller 'S' predicate).
        int[] referenceCenterOffset = null;

        // Resolve the controller center before compiling any piece. Declarative
        // layouts may place the controller in a later named piece.
        for (StructureDefinition.PieceEntry entry : def.getPieceEntries()) {
            IStructurePiece candidate = entry.piece;
            if (candidate instanceof StructureDefinition.MutablePiece mp && mp.template != null) {
                if (referenceCenterOffset == null && hasCenterElement(mp.template)) {
                    PieceTemplate.CenterOffset center = mp.template.getCenterOffset();
                    referenceCenterOffset = new int[]{center.x(), center.y(), center.z()};
                    break;
                }
                continue;
            }
            boolean hasCenter = false;
            for (IStructureElement element : candidate.getSymbolMap().values()) {
                if (element.isCenter()) {
                    hasCenter = true;
                    break;
                }
            }
            if (hasCenter) {
                PieceTemplate centerTemplate = compilePieceToPieceTemplate(
                        candidate, def.getStructureDir(), null, null);
                PieceTemplate.CenterOffset center = centerTemplate.getCenterOffset();
                referenceCenterOffset = new int[]{center.x(), center.y(), center.z()};
                break;
            }
        }

        for (StructureDefinition.PieceEntry entry : def.getPieceEntries()) {
            IStructurePiece p = entry.piece;

            // Handle pre-built template pieces.
            if (p instanceof StructureDefinition.MutablePiece) {
                StructureDefinition.MutablePiece mp = (StructureDefinition.MutablePiece) p;
                if (mp.template != null) {
                    StructurePiece piece = entry.anchorPieceName != null
                            ? new DynamicOffsetPiece(
                                    p.getName(), mp.template, entry.baseOffset, entry.offsetMode,
                                    entry.condition, entry.anchorPieceName, entry.anchorStep,
                                    p.isToolingVisible(), p.isOptional())
                            : new StructurePiece(p.getName(), mp.template,
                                    entry.baseOffset, entry.offsetMode, entry.condition,
                                    (snap, origin, orientation, prior, runtime, session) ->
                                            runtime.getState().checkPatternAtSnapshotExact(
                                                    snap, origin, orientation, 0, 0, 0, session),
                                    p.isToolingVisible(), p.isOptional());
                    pieces.add(piece);
                    if (referenceCenterOffset == null) {
                        PieceTemplate.CenterOffset co = mp.template.getCenterOffset();
                        referenceCenterOffset = new int[]{co.x(), co.y(), co.z()};
                    }
                    continue;
                }
            }

            // Check whether this piece has an isCenter element
            boolean hasCenter = false;
            for (IStructureElement elem : p.getSymbolMap().values()) {
                if (elem.isCenter()) {
                    hasCenter = true;
                    break;
                }
            }

            PieceTemplate tpl = compilePieceToPieceTemplate(p, def.getStructureDir(),
                    null, hasCenter ? null : referenceCenterOffset);

            // Update reference centerOffset from the first piece that has isCenter
            if (hasCenter && referenceCenterOffset == null) {
                PieceTemplate.CenterOffset co = tpl.getCenterOffset();
                referenceCenterOffset = new int[]{co.x(), co.y(), co.z()};
            }

            // Resolve the effective centerOffset for RepeatGroupPiece constructor
            int[] pieceCenterOffset = StructureCompilerGeometryHelper.resolveEffectiveCenterOffset(
                    hasCenter, p.getCenterOffset(), referenceCenterOffset);

            if (p.isRepeatable()) {
                boolean axisSeparable = isAxisSeparable(p);
                SearchStrategy strategy = pickStrategy(p, axisSeparable);
                RepeatGroupPiece group;
                if (entry.anchorPieceName != null) {
                    group = new DynamicRepeatGroupPiece(
                            p.getName(), tpl, entry.baseOffset, entry.offsetMode, entry.condition,
                            p.getRepeatAxes(), p.getRepeatRanges(), p.getStepSizes(),
                            p.getRepeatChannelNames(), pieceCenterOffset, strategy,
                            entry.anchorPieceName, entry.anchorStep, p.isToolingVisible());
                } else {
                    group = new RepeatGroupPiece(
                            p.getName(), tpl, entry.baseOffset, entry.offsetMode, entry.condition,
                            p.getRepeatAxes(), p.getRepeatRanges(), p.getStepSizes(),
                            p.getRepeatChannelNames(), pieceCenterOffset, strategy, p.isToolingVisible());
                }
                pieces.add(group);
            } else if (entry.anchorPieceName != null) {
                // Dynamic-anchor piece: position is computed at check time from the
                // runtime repeat count of the named anchor piece. Used to place a
                // fixed piece that follows a repeatable body whose extent is only
                // known at runtime (e.g. a "top" piece after a "body" piece).
                DynamicOffsetPiece piece = new DynamicOffsetPiece(
                        p.getName(), tpl, entry.baseOffset, entry.offsetMode,
                        entry.condition, entry.anchorPieceName, entry.anchorStep,
                        p.isToolingVisible(), p.isOptional());
                pieces.add(piece);
            } else {
                // Fixed piece: single StructurePiece holding the canonical PieceTemplate directly
                StructurePiece piece = new StructurePiece(p.getName(), tpl,
                         entry.baseOffset, entry.offsetMode, entry.condition,
                         (snap, origin, orientation, prior, runtime, session) ->
                                 runtime.getState().checkPatternAtSnapshotExact(
                                         snap, origin, orientation, 0, 0, 0, session),
                         p.isToolingVisible(), p.isOptional());
                pieces.add(piece);
            }
        }
        Map<MultiblockAbility<?>, int[]> abilityLimits = new HashMap<>();
        for (Map.Entry<MultiblockAbility<?>, StructureDefinition.AbilityLimit> entry :
                def.getAbilityLimits().entrySet()) {
            abilityLimits.put(entry.getKey(), new int[]{entry.getValue().min, entry.getValue().max});
        }
        // Hatch limits declared by structure elements are invisible here by default, which hides the
        // minimum counts from JEI and makes the auto-builder place no hatches.
        for (StructureDefinition.PieceEntry entry : def.getPieceEntries()) {
            if (entry.piece instanceof StructureDefinition.MutablePiece mp && mp.template != null) {
                for (IStructureElement<?>[][] layer : mp.template.getElements()) {
                    for (IStructureElement<?>[] row : layer) {
                        for (IStructureElement<?> element : row) {
                            collectInheritedAbilityLimits(element, abilityLimits);
                        }
                    }
                }
                continue;
            }
            for (IStructureElement element : entry.piece.getSymbolMap().values()) {
                collectInheritedAbilityLimits(element, abilityLimits);
            }
        }
        List<AbilityGroupLimit> abilityGroupLimits = new ArrayList<>(def.getAbilityGroupLimits());
        return new MultiPiecePattern(pieces, abilityLimits, abilityGroupLimits);
    }

    private static boolean hasCenterElement(@NotNull PieceTemplate template) {
        for (IStructureElement<?>[][] layer : template.getElements()) {
            for (IStructureElement<?>[] row : layer) {
                for (IStructureElement<?> element : row) {
                    if (element != null && element.isCenter()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static void collectInheritedAbilityLimits(@Nullable IStructureElement element,
                                                      @NotNull Map<MultiblockAbility<?>, int[]> limits) {
        if (element instanceof CompiledStructureElement<?> compiled) {
            IStructureElement<?> unwrapped = compiled.getSource();
            if (unwrapped != element) {
                collectInheritedAbilityLimits(unwrapped, limits);
            }
            return;
        }
        if (element instanceof WrapperElement wrapper) {
            collectInheritedAbilityLimits(wrapper.peekDelegate(), limits);
            return;
        }
        if (element instanceof AbilityElement abilityElement) {
            MultiblockAbility<?>[] abilities = abilityElement.getAbilities();
            int min = abilityElement.getMinGlobalCount();
            int max = abilityElement.getMaxGlobalCount();
            if (abilities.length == 1 && (min > 0 || max >= 0)) {
                mergeAbilityLimit(limits, abilities[0], min, max);
            }
            return;
        }
        if (element instanceof HatchElement hatchElement) {
            int min = hatchElement.getMinGlobalCount();
            int max = hatchElement.getMaxGlobalCount();
            if (min > 0 || max >= 0) {
                mergeAbilityLimit(limits, hatchElement.getAbility(), min, max);
            }
            return;
        }
        if (element instanceof MetaTileEntityElement mteElement) {
            MultiblockAbility<?> ability = mteElement.getAbility();
            int min = mteElement.getMinGlobalCount();
            int max = mteElement.getMaxGlobalCount();
            if (ability != null && (min > 0 || max >= 0)) {
                mergeAbilityLimit(limits, ability, min, max);
            }
            return;
        }
        if (element instanceof CountedElement counted) {
            int cMin = counted.getMinGlobalCount();
            int cMax = counted.getMaxGlobalCount();
            Map<MultiblockAbility<?>, int[]> delegateLimits = new LinkedHashMap<>();
            collectInheritedAbilityLimits(counted.getDelegate(), delegateLimits);
            if (!delegateLimits.isEmpty()) {
                for (Map.Entry<MultiblockAbility<?>, int[]> entry : delegateLimits.entrySet()) {
                    int[] dl = entry.getValue();
                    int effMin = Math.max(dl[0], Math.max(0, cMin));
                    int effMax = cMax < 0 ? dl[1] : (dl[1] < 0 ? cMax : Math.min(dl[1], cMax));
                    mergeAbilityLimit(limits, entry.getKey(), effMin, effMax);
                }
            } else if (cMin > 0 || cMax >= 0) {
                MultiblockAbility<?> singleAbility = unwrapSingleAbility(counted.getDelegate());
                if (singleAbility != null) {
                    mergeAbilityLimit(limits, singleAbility, cMin, cMax);
                }
            }
            return;
        }
        if (element instanceof ChainElement chain) {
            for (IStructureElement child : chain.getElements()) {
                collectInheritedAbilityLimits(child, limits);
            }
        }
    }

    @Nullable
    private static MultiblockAbility<?> unwrapSingleAbility(@NotNull IStructureElement element) {
        if (element instanceof WrapperElement wrapper) {
            return unwrapSingleAbility(wrapper.peekDelegate());
        }
        if (element instanceof CountedElement counted) {
            return unwrapSingleAbility(counted.getDelegate());
        }
        if (element instanceof AbilityElement abilityElement) {
            MultiblockAbility<?>[] abilities = abilityElement.getAbilities();
            return abilities.length == 1 ? abilities[0] : null;
        }
        if (element instanceof HatchElement hatchElement) {
            return hatchElement.getAbility();
        }
        if (element instanceof MetaTileEntityElement mteElement) {
            return mteElement.getAbility();
        }
        return null;
    }

    private static void mergeAbilityLimit(@NotNull Map<MultiblockAbility<?>, int[]> limits,
                                          @NotNull MultiblockAbility<?> ability, int min, int max) {
        limits.put(ability, StructureCompilerGeometryHelper.mergeAbilityLimit(limits.get(ability), min, max));
    }

    // --- AABB computation ---

    /**
     * Compute the maximum AABB for the structure definition.
     * Used by async structure checker for snapshot bounds.
     *
     * <p>Returns a pair of BlockPos: [min corner, max corner] in structure-local
     * coordinates relative to the controller position.
     *
     * @param def the structure definition
     * @return array of two BlockPos: [min, max]
     */
    @NotNull
    public static BlockPos[] computeMaxAABB(@NotNull StructureDefinition<?> def) {
        int minX = 0, minY = 0, minZ = 0;
        int maxX = 0, maxY = 0, maxZ = 0;

        for (StructureDefinition.PieceEntry entry : def.getPieceEntries()) {
            IStructurePiece p = entry.piece;
            Vec3i offset = entry.baseOffset;

            // Get base piece dimensions from the compiled template
            PieceTemplate tpl = compilePieceToPieceTemplate(p, def.getStructureDir());
            int finger = tpl.getZLength();
            int thumb = tpl.getYLength();
            int palm = tpl.getXLength();
            PieceTemplate.CenterOffset center = tpl.getCenterOffset();

            int[] axes = p.isRepeatable() ? p.getRepeatAxes() : new int[0];
            int[][] ranges = p.isRepeatable() ? p.getRepeatRanges() : new int[0][0];
            int[] steps = p.isRepeatable() ? p.getStepSizes() : new int[0];
            int[] bounds = StructureCompilerGeometryHelper.expandLocalPieceBounds(
                    offset.getX(), offset.getY(), offset.getZ(),
                    palm, thumb, finger,
                    center.x(), center.y(), center.minZ(), center.maxZ(),
                    axes, ranges, steps);

            minX = Math.min(minX, bounds[0]);
            minY = Math.min(minY, bounds[1]);
            minZ = Math.min(minZ, bounds[2]);
            maxX = Math.max(maxX, bounds[3]);
            maxY = Math.max(maxY, bounds[4]);
            maxZ = Math.max(maxZ, bounds[5]);
        }

        return new BlockPos[]{new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ)};
    }

    // --- Axis-separable detection ---

    /**
     * Detect if a piece's base pattern is a tensor product
     * (all cells use the same symbol/element).
     *
     * <p>A tensor product pattern has uniform structure along all repeat axes,
     * allowing independent 1D search per axis instead of nested backtracking.
     *
     * @param piece the structure piece to check
     * @return true if the pattern is a tensor product
     */
    static boolean isTensorProduct(@NotNull IStructurePiece piece) {
        return StructureCompilerGeometryHelper.isTensorProductFlag(analyzeShapeFlags(piece));
    }

    static boolean isAxisSeparable(@NotNull IStructurePiece piece) {
        return StructureCompilerGeometryHelper.isAxisSeparableFlag(analyzeShapeFlags(piece));
    }

    private static int analyzeShapeFlags(@NotNull IStructurePiece piece) {
        Map<Character, IStructureElement> symbolMap = piece.getSymbolMap();
        return StructureCompilerGeometryHelper.analyzeShapeFlags(
                piece.getPattern(),
                piece.getRepeatAxes(),
                c -> isAxisProbeElement(symbolMap.get((char) c)));
    }

    private static boolean isAxisProbeElement(@Nullable IStructureElement element) {
        if (element == null) {
            return false;
        }
        if (!element.supports(StructureElementCapability.SNAPSHOT_MATCH)) {
            return false;
        }
        if (element.getIncrementalSupport() == StructureIncrementalSupport.OPAQUE) {
            return false;
        }
        if (!element.getDependencies().isEmpty()) {
            return false;
        }
        BlockInfo[] candidates = element.getCandidates();
        int candidateCount = candidates == null ? 0 : candidates.length;
        return candidateCount <= 1
                && element.getMinGlobalCount() == 0
                && element.getMaxGlobalCount() == -1
                && element.getMinLayerCount() == 0
                && element.getMaxLayerCount() == -1;
    }

    static SearchStrategy pickStrategy(@NotNull IStructurePiece p, boolean isTensor) {
        int code = StructureCompilerGeometryHelper.pickStrategyCode(p.getRepeatAxes().length, isTensor);
        if (code == StructureCompilerGeometryHelper.STRATEGY_SLIDING_1D) {
            return SearchStrategy.SLIDING_1D;
        }
        return code == StructureCompilerGeometryHelper.STRATEGY_INDEPENDENT_1D
                ? SearchStrategy.INDEPENDENT_1D
                : SearchStrategy.NESTED_BACKTRACKING;
    }

    // --- Piece template compilation ---

    /**
     * Compile an {@link IStructurePiece} into a canonical {@link PieceTemplate}.
     * The resulting {@code PieceTemplate} is passed directly to
     * {@link StructurePiece}.
     *
     * <p>If any element in the symbol map is a center element ({@code isCenter() == true}),
     * the template will auto-discover the center offset. Otherwise, the piece's
     * explicit center offset is used.
     *
     * @param piece        the structure piece to compile
     * @param structureDir the structure direction triple [charDir, stringDir, aisleDir]
     * @return the compiled piece IR
     */
    @NotNull
    public static PieceTemplate compilePieceToPieceTemplate(@NotNull IStructurePiece piece,
                                                             @NotNull RelativeDirection[] structureDir) {
        return compilePieceToPieceTemplate(piece, structureDir, null);
    }

    /**
     * Compile a piece into a {@link PieceTemplate}, optionally attaching an
     * auto-generated structure description. The description is propagated
     * through the underlying {@link PieceTemplateCompiler} so the resulting
     * template is fully immutable (no setter is required).
     *
     * @param piece                  the piece to compile
     * @param structureDir           the 3 relative directions
     * @param structureDescription   optional description lines; {@code null}/empty means "no description"
     * @return the compiled piece IR
     */
    @NotNull
    public static PieceTemplate compilePieceToPieceTemplate(@NotNull IStructurePiece piece,
                                                             @NotNull RelativeDirection[] structureDir,
                                                             @Nullable List<String> structureDescription) {
        return compilePieceToPieceTemplate(piece, structureDir, structureDescription, null);
    }

    /**
     * Compile a piece into a {@link PieceTemplate} with an optional reference
     * center offset for alignment with a preceding isCenter piece.
     *
     * <p>When the piece has no isCenter element and its own centerOffset is the
     * default {@code {0,0,0}}, the {@code referenceCenterOffset} (typically from
     * the first piece that contains the controller 'S' predicate) is used instead.
     * This ensures that all pieces in a multi-piece structure share the same
     * center alignment, preventing cross-piece misalignment in auto-build and
     * structure checking.
     *
     * @param piece                    the piece to compile
     * @param structureDir             the 3 relative directions
     * @param structureDescription     optional description lines; {@code null}/empty means "no description"
     * @param referenceCenterOffset    center offset inherited from the first isCenter piece,
     *                                 or {@code null} to use the piece's own centerOffset
     * @return the compiled piece IR
     */
    @NotNull
    public static PieceTemplate compilePieceToPieceTemplate(@NotNull IStructurePiece piece,
                                                             @NotNull RelativeDirection[] structureDir,
                                                             @Nullable List<String> structureDescription,
                                                             @Nullable int[] referenceCenterOffset) {
        // Handle pieces with a pre-built canonical template.
        if (piece instanceof StructureDefinition.MutablePiece) {
            StructureDefinition.MutablePiece mp = (StructureDefinition.MutablePiece) piece;
            if (mp.template != null) {
                return mp.template;
            }
        }

        // Build the piece's template directly via PieceTemplateCompiler.
        PieceTemplateCompiler compiler = new PieceTemplateCompiler(
                structureDir[0], structureDir[1], structureDir[2]);

        String[][] pattern = piece.getPattern();
        Map<Character, IStructureElement> symbolMap = piece.getSymbolMap();

        // Add aisles to the compiler
        for (String[] aisle : pattern) {
            compiler.aisle(aisle);
        }

        // Add symbol mappings
        for (Map.Entry<Character, IStructureElement> entry : symbolMap.entrySet()) {
            compiler.whereElement(entry.getKey(), entry.getValue());
        }

        // Determine center offset strategy
        boolean hasCenter = false;
        for (IStructureElement elem : symbolMap.values()) {
            if (elem.isCenter()) {
                hasCenter = true;
                break;
            }
        }

        if (hasCenter) {
            return compiler.buildPieceTemplate(structureDescription);
        } else {
            int[] co = StructureCompilerGeometryHelper.resolveEffectiveCenterOffset(
                    false, piece.getCenterOffset(), referenceCenterOffset);
            int[] templateCenterOffset = new int[]{co[0], co[1], co[2], co[2], co[2]};
            return compiler.buildPieceTemplate(templateCenterOffset, structureDescription);
        }
    }

    /**
     * Compile a piece into a template. If any element in the symbol map is a
     * center element (isCenter = true), the template will auto-discover the
     * center offset. Otherwise, the piece's explicit center offset is used.
     *
     * @param piece        the structure piece to compile
     * @param structureDir the structure direction triple [charDir, stringDir, aisleDir]
     * @return the compiled piece template
     */
    @NotNull
    public static PieceTemplate compilePieceTemplate(@NotNull IStructurePiece piece,
                                                     @NotNull RelativeDirection[] structureDir) {
        return compilePieceToPieceTemplate(piece, structureDir);
    }

    /**
     * Compile a piece into a template, optionally attaching an auto-generated
     * structure description. The description is propagated through the
     * underlying {@link PieceTemplateCompiler} so the resulting template is
     * fully immutable (no setter is required).
     *
     * @param piece                  the piece to compile
     * @param structureDir           the 3 relative directions
     * @param structureDescription   optional description lines; {@code null}/empty means "no description"
     * @return the compiled piece template
     */
    @NotNull
    public static PieceTemplate compilePieceTemplate(@NotNull IStructurePiece piece,
                                                     @NotNull RelativeDirection[] structureDir,
                                                     @Nullable List<String> structureDescription) {
        return compilePieceToPieceTemplate(piece, structureDir, structureDescription);
    }
}
