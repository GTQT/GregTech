package gregtech.api.pattern.element.impl;

import gregtech.api.GregTechAPI;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.pattern.StructureEvaluationContext;
import gregtech.api.pattern.element.ITypedStructureElement;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.util.BlockInfo;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/**
 * Element that matches the controller's own MetaTileEntity type (self predicate).
 */
public class SelfElement implements ITypedStructureElement<Object> {

    private final Class<? extends MultiblockControllerBase> controllerClass;
    @Nullable
    private final ResourceLocation controllerId;
    private final StructureElementPreview preview;

    public SelfElement(Class<? extends MultiblockControllerBase> controllerClass) {
        this(controllerClass, null);
    }

    /**
     * Creates a self element constrained to one controller registration.
     *
     * <p>This is needed for controller families that share an implementation class but have
     * different structure variants. Without the ID constraint, the first registered variant is
     * used for structure previews.</p>
     */
    public SelfElement(Class<? extends MultiblockControllerBase> controllerClass,
                       @Nullable ResourceLocation controllerId) {
        this.controllerClass = Objects.requireNonNull(controllerClass, "controllerClass must not be null");
        this.controllerId = controllerId;
        this.preview = StructureElementPreview.builder()
                .common(StructureElementPreview.CandidateGroup.builder(this::getCandidates)
                        .itemCandidates(() -> registeredTiles().map(MetaTileEntity::getStackForm))
                        .build())
                .build();
    }

    @Override
    public boolean check(@NotNull StructureEvaluationContext<Object> context) {
        TileEntity te = context.getTileEntity();
        if (te instanceof IGregTechTileEntity) {
            MetaTileEntity mte = ((IGregTechTileEntity) te).getMetaTileEntity();
            return matches(mte);
        }
        return false;
    }

    @Override
    @NotNull
    public BlockInfo[] getCandidates() {
        BlockInfo[] matches = registeredTiles().map(SelfElement::candidateInfo).toArray(BlockInfo[]::new);
        return matches.length == 0 ? new BlockInfo[] { BlockInfo.EMPTY } : matches;
    }

    private Stream<MetaTileEntity> registeredTiles() {
        if (GregTechAPI.mteManager == null) {
            return Stream.empty();
        }
        return GregTechAPI.mteManager.getRegistries().stream()
                .flatMap(registry -> StreamSupport.stream(registry.spliterator(), false))
                .filter(this::matches);
    }

    @Override
    @NotNull
    public StructureElementPreview getPreview() {
        return preview;
    }

    @Override
    public boolean isCenter() {
        return true;
    }

    private boolean matches(@Nullable MetaTileEntity metaTileEntity) {
        return metaTileEntity != null && controllerClass.isInstance(metaTileEntity) &&
                (controllerId == null || controllerId.equals(metaTileEntity.metaTileEntityId));
    }

    @NotNull
    private static BlockInfo candidateInfo(@NotNull MetaTileEntity metaTileEntity) {
        MetaTileEntityHolder holder = new MetaTileEntityHolder();
        holder.setMetaTileEntity(metaTileEntity);
        MetaTileEntity stored = holder.getMetaTileEntity();
        if (stored != null) {
            stored.onPlacement();
            stored.setFrontFacing(EnumFacing.SOUTH);
        }
        return new BlockInfo(metaTileEntity.getBlock().getDefaultState(), holder);
    }
}
