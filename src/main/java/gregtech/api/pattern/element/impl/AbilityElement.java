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

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Direct element accepting hatches for any of a shared ability set.
 */
public class AbilityElement implements ITypedStructureElement<Object> {

    private final MultiblockAbility<?>[] abilities;
    private final int minCount;
    private final int maxCount;
    private final int minLayerCount;
    private final int maxLayerCount;
    private final int previewCount;
    private final StructureElementPreview preview;

    public AbilityElement(MultiblockAbility<?>... abilities) {
        this(0, -1, -1, abilities);
    }

    public AbilityElement(int minCount, int maxCount, MultiblockAbility<?>... abilities) {
        this(minCount, maxCount, -1, abilities);
    }

    public AbilityElement(int minCount, int maxCount, int previewCount,
                          MultiblockAbility<?>... abilities) {
        this(minCount, maxCount, 0, -1, previewCount, abilities);
    }

    private AbilityElement(int minCount, int maxCount, int minLayerCount, int maxLayerCount, int previewCount,
                           MultiblockAbility<?>... abilities) {
        Objects.requireNonNull(abilities, "AbilityElement abilities must not be null");
        ElementCountPolicyHelper.validateCountBounds(minCount, maxCount, "AbilityElement global");
        ElementCountPolicyHelper.validateCountBounds(minLayerCount, maxLayerCount, "AbilityElement layer");
        this.abilities = Arrays.stream(abilities)
                .filter(Objects::nonNull)
                .toArray(MultiblockAbility<?>[]::new);
        this.minCount = ElementCountPolicyHelper.normalizeMinCount(minCount);
        this.maxCount = maxCount;
        this.minLayerCount = ElementCountPolicyHelper.normalizeMinCount(minLayerCount);
        this.maxLayerCount = maxLayerCount;
        this.previewCount = previewCount;
        this.preview = buildPreview();
    }

    public static AbilityElement perLayer(int minLayerCount, int maxLayerCount, int previewCount,
                                          MultiblockAbility<?>... abilities) {
        return new AbilityElement(0, -1, minLayerCount, maxLayerCount, previewCount, abilities);
    }

    @Override
    public boolean check(@NotNull StructureEvaluationContext<Object> context) {
        MetaTileEntity mte = getMetaTileEntity(context.getTileEntity());
        IMultiblockAbilityPart<?> abilityPart = asAbilityPart(mte);
        MultiblockAbility<?> matchedAbility = findMatchedAbility(abilityPart);
        if (matchedAbility == null) {
            return false;
        }

        return context.transaction(transactionContext -> {
            StructureMatchCollector collector = transactionContext.getCollector();
            if (hasCountConstraint() && !collector.recordAbility(this, (IMultiblockPart) abilityPart)) {
                transactionContext.setError(new CountLimitError(CountLimitError.Kind.MAX_GLOBAL, maxCount));
                return false;
            }
            if (!hasCountConstraint()) {
                collector.addPart((IMultiblockPart) abilityPart);
            }
            return true;
        });
    }

    @Override
    public BlockInfo[] getCandidates() {
        return registeredTiles().map(AbilityElement::candidateInfo).toArray(BlockInfo[]::new);
    }

    private Stream<MetaTileEntity> registeredTiles() {
        return Arrays.stream(abilities)
                .map(MultiblockAbility.REGISTRY::get)
                .filter(Objects::nonNull)
                .flatMap(List::stream)
                .filter(Objects::nonNull);
    }

    @Override
    public StructureElementPreview getPreview() {
        return preview;
    }

    /** @return the abilities this element accepts (never null) */
    @NotNull
    public MultiblockAbility<?>[] getAbilities() {
        return abilities.clone();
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
    public int getMinLayerCount() {
        return minLayerCount;
    }

    @Override
    public int getMaxLayerCount() {
        return maxLayerCount;
    }

    @Override
    public void collectRequirements(@NotNull StructureEvaluationContext<Object> context) {
        if (!ElementCountPolicyHelper.hasLimit(minCount, maxCount)) {
            return;
        }
        if (ElementCountPolicyHelper.shouldDeclareSingleAbility(abilities.length == 1, true)) {
            context.getCollector().declareAbility(
                    this, abilities[0], minCount, maxCount,
                    () -> new CountLimitError(CountLimitError.Kind.MIN_GLOBAL, minCount),
                    () -> new CountLimitError(CountLimitError.Kind.MAX_GLOBAL, maxCount));
        } else {
            context.getCollector().declareCount(
                    this, minCount, maxCount,
                    () -> new CountLimitError(CountLimitError.Kind.MIN_GLOBAL, minCount),
                    () -> new CountLimitError(CountLimitError.Kind.MAX_GLOBAL, maxCount));
        }
    }

    private boolean hasCountConstraint() {
        return ElementCountPolicyHelper.hasLimit(minCount, maxCount);
    }

    private MultiblockAbility<?> findMatchedAbility(IMultiblockAbilityPart<?> abilityPart) {
        if (abilityPart == null) {
            return null;
        }
        Object[] partAbilities = abilityPart.getAbilities().toArray();
        int idx = ElementCountPolicyHelper.indexOfIdentityMatch(abilities, partAbilities);
        return idx < 0 ? null : (MultiblockAbility<?>) partAbilities[idx];
    }

    @NotNull
    private StructureElementPreview buildPreview() {
        StructureElementPreview.Builder builder = StructureElementPreview.builder();
        StructureElementPreview.CandidateGroup.Builder groupBuilder =
                StructureElementPreview.CandidateGroup.builder(this::getCandidates)
                        .abilities(abilities)
                        .tileCandidates(this::registeredTiles);
        boolean isLimited = ElementCountPolicyHelper.isPreviewLimited(
                minCount, maxCount, minLayerCount, maxLayerCount);
        if (hasCountConstraint()) {
            groupBuilder.global(minCount, maxCount);
        }
        if (ElementCountPolicyHelper.hasLimit(minLayerCount, maxLayerCount)) {
            groupBuilder.layer(minLayerCount, maxLayerCount);
        }
        if (previewCount >= 0) {
            groupBuilder.previewCount(previewCount);
        }
        StructureElementPreview.CandidateGroup group = groupBuilder.build();
        if (isLimited) {
            builder.limited(group);
        } else {
            builder.common(group);
        }
        return builder.build();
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

    private static BlockInfo candidateInfo(MetaTileEntity tile) {
        MetaTileEntityHolder holder = new MetaTileEntityHolder();
        holder.setMetaTileEntity(tile);
        holder.getMetaTileEntity().onPlacement();
        holder.getMetaTileEntity().setFrontFacing(EnumFacing.SOUTH);
        return new ExteriorFacingBlockInfo(tile.getBlock().getDefaultState(), holder);
    }
}
