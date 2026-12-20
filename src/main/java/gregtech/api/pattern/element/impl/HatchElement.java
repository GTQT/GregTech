package gregtech.api.pattern.element.impl;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockAbilityPart;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.pattern.CountLimitError;
import gregtech.api.pattern.StructureEvaluationContext;
import gregtech.api.pattern.StructureMatchCollector;
import gregtech.api.pattern.element.ITypedStructureElement;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.util.BlockInfo;
import gregtech.api.util.ExteriorFacingBlockInfo;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Element that matches hatch positions for multiblock abilities.
 */
public class HatchElement implements ITypedStructureElement<Object> {

    private final MultiblockAbility<?> ability;
    private final int minCount;
    private final int maxCount;
    private final int previewCount;
    @Nullable
    private final Supplier<? extends MetaTileEntity> defaultCandidate;
    private final StructureElementPreview preview;

    public HatchElement(MultiblockAbility<?> ability) {
        this(ability, 0, -1, -1, null);
    }

    public HatchElement(MultiblockAbility<?> ability, int minCount, int maxCount) {
        this(ability, minCount, maxCount, -1, null);
    }

    public HatchElement(MultiblockAbility<?> ability, int minCount, int maxCount, int previewCount) {
        this(ability, minCount, maxCount, previewCount, null);
    }

    public HatchElement(MultiblockAbility<?> ability, int minCount, int maxCount, int previewCount,
                        @Nullable Supplier<? extends MetaTileEntity> defaultCandidate) {
        this.ability = Objects.requireNonNull(ability, "HatchElement ability must not be null");
        ElementCountPolicyHelper.validateCountBounds(minCount, maxCount, "HatchElement");
        this.minCount = ElementCountPolicyHelper.normalizeMinCount(minCount);
        this.maxCount = maxCount;
        this.previewCount = previewCount;
        this.defaultCandidate = defaultCandidate;
        this.preview = buildPreview();
    }

    @NotNull
    public MultiblockAbility<?> getAbility() {
        return ability;
    }

    @Override
    public boolean check(StructureEvaluationContext<Object> context) {
        MetaTileEntity mte = getMetaTileEntity(context.getTileEntity());
        IMultiblockAbilityPart<?> abilityPart = asAbilityPart(mte);
        if (!hasAbility(abilityPart)) {
            return false;
        }

        return context.transaction(transactionContext -> {
            StructureMatchCollector collector = transactionContext.getCollector();
            boolean recorded = collector.recordAbility(this, (IMultiblockPart) abilityPart);
            if (!recorded) {
                transactionContext.setError(new CountLimitError(CountLimitError.Kind.MAX_GLOBAL, maxCount));
            }
            return recorded;
        });
    }

    @Override
    public BlockInfo[] getCandidates() {
        return registeredTiles().map(HatchElement::candidateInfo).toArray(BlockInfo[]::new);
    }

    private Stream<MetaTileEntity> registeredTiles() {
        List<MetaTileEntity> tiles = MultiblockAbility.REGISTRY.get(ability);
        return tiles == null ? Stream.empty() : tiles.stream().filter(Objects::nonNull);
    }

    @Override
    public StructureElementPreview getPreview() {
        return preview;
    }

    @Override
    public int getMinGlobalCount() {
        return minCount;
    }

    @Override
    public int getMaxGlobalCount() {
        return maxCount;
    }

    @Override
    public void collectRequirements(StructureEvaluationContext<Object> context) {
        context.getCollector().declareAbility(
                this, ability, minCount, maxCount,
                () -> new CountLimitError(CountLimitError.Kind.MIN_GLOBAL, minCount),
                () -> new CountLimitError(CountLimitError.Kind.MAX_GLOBAL, maxCount));
    }

    @NotNull
    private StructureElementPreview buildPreview() {
        StructureElementPreview.Builder builder = StructureElementPreview.builder();
        StructureElementPreview.CandidateGroup.Builder groupBuilder =
                StructureElementPreview.CandidateGroup.builder(this::getCandidates)
                        .abilities(ability)
                        .tileCandidates(this::registeredTiles);
        if (hasCountConstraint()) {
            groupBuilder.global(minCount, maxCount);
        }
        if (previewCount >= 0) {
            groupBuilder.previewCount(previewCount);
        }
        if (defaultCandidate != null) {
            groupBuilder.defaultCandidate(defaultCandidate);
        }
        StructureElementPreview.CandidateGroup group = groupBuilder.build();
        if (hasCountConstraint()) {
            builder.limited(group);
        } else {
            builder.common(group);
        }
        return builder.build();
    }

    private boolean hasCountConstraint() {
        return ElementCountPolicyHelper.hasLimit(minCount, maxCount);
    }

    private static MetaTileEntity getMetaTileEntity(TileEntity tileEntity) {
        if (tileEntity instanceof IGregTechTileEntity) {
            return ((IGregTechTileEntity) tileEntity).getMetaTileEntity();
        }
        return null;
    }

    private static IMultiblockAbilityPart<?> asAbilityPart(MetaTileEntity metaTileEntity) {
        return metaTileEntity instanceof IMultiblockAbilityPart<?>
                ? (IMultiblockAbilityPart<?>) metaTileEntity
                : null;
    }

    private boolean hasAbility(IMultiblockAbilityPart<?> abilityPart) {
        if (abilityPart == null) {
            return false;
        }
        return ElementCountPolicyHelper.indexOfIdentityMatch(
                new Object[]{ability}, abilityPart.getAbilities().toArray()) >= 0;
    }

    private static BlockInfo candidateInfo(MetaTileEntity tile) {
        MetaTileEntityHolder holder = new MetaTileEntityHolder();
        holder.setMetaTileEntity(tile);
        holder.getMetaTileEntity().onPlacement();
        holder.getMetaTileEntity().setFrontFacing(EnumFacing.SOUTH);
        return new ExteriorFacingBlockInfo(tile.getBlock().getDefaultState(), holder);
    }
}
