package gregtech.common.metatileentities.multi.electric;

import gregtech.api.capability.IDistillationTower;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.impl.DistillationTowerLogicHandler;
import gregtech.api.capability.impl.GCYMMultiblockRecipeLogic;
import gregtech.api.metatileentity.GCYMRecipeMapMultiblockController;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.RecipeMapMultiblockController;
import gregtech.api.metatileentity.multiblock.ui.MultiblockUIBuilder;
import gregtech.api.pattern.FormedStructureView;
import gregtech.api.pattern.StructurePieceKey;
import gregtech.api.pattern.casing.DeclarativePatternBuilder;
import gregtech.api.pattern.casing.GTStructureChannels;
import gregtech.api.pattern.element.Elements;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.RecipeMaps;
import gregtech.api.util.KeyUtil;
import gregtech.api.util.RelativeDirection;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.client.renderer.texture.Textures;
import gregtech.client.renderer.texture.cube.OrientedOverlayRenderer;
import gregtech.common.blocks.BlockBoilerCasing;
import gregtech.common.blocks.BlockLargeMultiblockCasing;
import gregtech.common.blocks.MetaBlocks;
import gregtech.core.sound.GTSoundEvents;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.function.Function;

import static gregtech.api.util.RelativeDirection.BACK;
import static gregtech.api.util.RelativeDirection.RIGHT;
import static gregtech.api.util.RelativeDirection.UP;

/**
 * Requires an unfortunate amount of copy-pasted logic from
 * {@link gregtech.common.metatileentities.multi.electric.MetaTileEntityDistillationTower}
 */
public class MetaTileEntityLargeDistillery extends GCYMRecipeMapMultiblockController implements IDistillationTower {

    private static final String PIECE_BODY = "body";
    private static final StructurePieceKey BODY_PIECE = StructurePieceKey.of(PIECE_BODY);
    private static final StructureDefinition<?> STRUCTURE_DEFINITION = StructureDefinition.getOrBuild(
            "gcym:large_distillery", () ->
                    DeclarativePatternBuilder.start(RIGHT, BACK, UP)
                            .piece("bottom")
                            .aisle("#YSY#", "YYYYY", "YYYYY", "YYYYY", "#YYY#")
                            .piece("controller")
                            .aisle("#YYY#", "YAAAY", "YAAAY", "YAAAY", "#YYY#")
                            .repeatablePiece(PIECE_BODY, 1, 12)
                            .aisle("##X##", "#XAX#", "XAPAX", "#XAX#", "##X##")
                            .withAisleChannel(GTStructureChannels.STRUCTURE_HEIGHT.getName())
                            .piece("top")
                            .aisle("#####", "#ZZZ#", "#ZCZ#", "#ZZZ#", "#####")
                            .self('S', MetaTileEntityLargeDistillery.class)
                            .casing('Y', getCasingState())
                            .energyInput(1, 2)
                            .fluidInput(1, 2)
                            .itemInput(1, 2)
                            .autoGCYM(true, false, true, true)
                            .maintenance()
                            .casing('X', getCasingState())
                            .custom(Elements.abilitiesPerLayer(0, 1, 1, MultiblockAbility.EXPORT_FLUIDS), 12)
                            .block('Z', getCasingState())
                            .block('P', getCasingState2())
                            .hatch('C', MultiblockAbility.MUFFLER_HATCH)
                            .air('A')
                            .any('#')
                            .buildStructureDefinition()
    );
    protected final DistillationTowerLogicHandler handler;

    public MetaTileEntityLargeDistillery(ResourceLocation metaTileEntityId) {
        super(metaTileEntityId, new RecipeMap[] { RecipeMaps.DISTILLATION_RECIPES, RecipeMaps.DISTILLERY_RECIPES });
        this.recipeMapWorkable = new LargeDistilleryRecipeLogic(this);
        this.handler = new DistillationTowerLogicHandler(this);
    }

    public static IBlockState getCasingState() {
        return MetaBlocks.LARGE_MULTIBLOCK_CASING.getState(BlockLargeMultiblockCasing.CasingType.WATERTIGHT_CASING);
    }

    public static IBlockState getCasingState2() {
        return MetaBlocks.BOILER_CASING.getState(BlockBoilerCasing.BoilerCasingType.STEEL_PIPE);
    }

    @Override
    public boolean isThread() {
        return false;
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity metaTileEntityHolder) {
        return new MetaTileEntityLargeDistillery(this.metaTileEntityId);
    }

    @Override
    @NotNull
    public EnumFacing getPreviewFrontFacing() {
        return EnumFacing.SOUTH;
    }

    /**
     * Used if MultiblockPart Abilities need to be sorted a certain way, like Distillation Tower and Assembly Line.
     * <br>
     * <br>
     * There will be <i>consequences</i> if this is changed. Make sure to set the logic handler to one with a properly
     * overriden {@link DistillationTowerLogicHandler#determineOrderedFluidOutputs()}
     */
    @Override
    protected Function<BlockPos, Integer> multiblockPartSorter() {
        return RelativeDirection.UP.getSorter(getFrontFacing(), getUpwardsFacing(), isFlipped());
    }

    /**
     * Whether this multi can be rotated or face upwards. <br>
     * <br>
     * There will be <i>consequences</i> if this returns true. Make sure to set the logic handler to one with a properly
     * overriden {@link DistillationTowerLogicHandler#determineOrderedFluidOutputs()}
     */
    @Override
    public boolean allowsExtendedFacing() {
        return false;
    }

    @Override
    protected void configureDisplayText(MultiblockUIBuilder builder) {
        builder.addCustom((keyList, syncer) -> {
            if (!syncer.syncBoolean(this::isStructureFormed)) {
                return;
            }
            FluidStack[] holder = new FluidStack[1];
            boolean hasFluid = syncer.syncBoolean(() -> {
                IMultipleTankHandler inputInventory = getInputFluidInventory();
                FluidStack drained = inputInventory == null ? null : inputInventory.drain(Integer.MAX_VALUE, false);
                if (drained != null && drained.amount > 0) {
                    holder[0] = drained;
                    return true;
                }
                return false;
            });
            if (hasFluid) {
                FluidStack synced = syncer.syncFluidStack(() -> holder[0]);
                if (synced != null) {
                    keyList.add(KeyUtil.lang(TextFormatting.GRAY,
                            "gregtech.multiblock.distillation_tower.distilling_fluid",
                            KeyUtil.fluid(TextFormatting.AQUA, synced)));
                }
            }
        });
        super.configureDisplayText(builder);
    }

    @Override
    protected void formStructure(@NotNull FormedStructureView formed) {
        formRecipeMapStructure(formed);
        if (this.handler == null) return;
        handler.determineLayerCountFromReps(formed.getPieceRepeat(BODY_PIECE, 0));
        handler.determineOrderedFluidOutputs();
    }

    protected boolean usesAdvHatchLogic() {
        return getCurrentRecipeMap() == RecipeMaps.DISTILLATION_RECIPES;
    }

    @Override
    public void invalidateStructure() {
        super.invalidateStructure();
        this.handler.invalidate();
    }

    @Override
    protected @NotNull StructureDefinition<?> createStructureDefinition() {
        return STRUCTURE_DEFINITION;
    }

    @Override
    public boolean allowSameFluidFillForOutputs() {
        return !usesAdvHatchLogic();
    }

    @SideOnly(Side.CLIENT)
    @Override
    public ICubeRenderer getBaseTexture(IMultiblockPart iMultiblockPart) {
        return Textures.WATERTIGHT_CASING;
    }

    @Override
    public SoundEvent getBreakdownSound() {
        return GTSoundEvents.BREAKDOWN_ELECTRICAL;
    }

    @SideOnly(Side.CLIENT)
    @Override
    protected @NotNull OrientedOverlayRenderer getFrontOverlay() {
        return Textures.LARGE_DISTILLERY_OVERLAY;
    }

    @Override
    public int getFluidOutputLimit() {
        if (usesAdvHatchLogic()) return this.handler.getLayerCount();
        else return super.getFluidOutputLimit();
    }

    @Override
    public boolean hasMufflerMechanics() {
        return true;
    }

    @Override
    public boolean isTiered() {
        return false;
    }

    private class LargeDistilleryRecipeLogic extends GCYMMultiblockRecipeLogic {

        public LargeDistilleryRecipeLogic(RecipeMapMultiblockController tileEntity) {
            super(tileEntity);
        }

        @Override
        protected boolean checkOutputFluidSpace(@NotNull List<FluidStack> fluids,
                                                @NotNull IMultipleTankHandler exportFluids) {
            return usesAdvHatchLogic() ?
                    handler.applyFluidToOutputs(fluids, false) :
                    super.checkOutputFluidSpace(fluids, exportFluids);
        }

        @Override
        protected void commitFluidOutputs(@NotNull List<FluidStack> fluids,
                                          @NotNull IMultipleTankHandler exportFluids) {
            if (usesAdvHatchLogic()) {
                handler.applyFluidToOutputs(fluids, true);
            } else {
                super.commitFluidOutputs(fluids, exportFluids);
            }
        }

        @Override
        protected int limitFluidOutputParallel(@NotNull Recipe recipe,
                                               @NotNull IMultipleTankHandler exportFluids,
                                               int maxParallel,
                                               boolean voidFluids) {
            if (!usesAdvHatchLogic()) {
                return super.limitFluidOutputParallel(recipe, exportFluids, maxParallel, voidFluids);
            }
            return voidFluids ? maxParallel :
                    handler.limitFluidOutputParallel(recipe.getAllFluidOutputs(), maxParallel);
        }

        @Override
        protected IMultipleTankHandler getOutputTank() {
            return usesAdvHatchLogic() ? handler.getFluidTanks() : super.getOutputTank();
        }
    }
}
