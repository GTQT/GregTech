package gregtech.common.metatileentities.multi.electric;

import gregtech.api.capability.IOpticalComputationHatch;
import gregtech.api.capability.IOpticalComputationProvider;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.MultiblockWithDisplayBase;
import gregtech.api.metatileentity.multiblock.ui.MultiblockUIBuilder;
import gregtech.api.pattern.FormedStructureView;
import gregtech.api.pattern.casing.DeclarativePatternBuilder;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.util.KeyUtil;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.client.renderer.texture.Textures;
import gregtech.common.blocks.BlockComputerCasing;
import gregtech.common.blocks.BlockFusionCasing;
import gregtech.common.blocks.MetaBlocks;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * Regenerates an optical signal whose strength was spent by cable decay.
 * <p>
 * The relay is wired through hatches, not through the controller's own faces: the controller is
 * embedded in the casing wall, so only its front face would ever touch the outside. Reception
 * hatches read the incoming cable; transmission hatches expose the same signal to the outgoing
 * cable at full strength, so a fresh decay budget starts at this block.
 * <p>
 * Both optical protocols are relayed. Computation is aggregated from the reception computation
 * hatches by this controller; optical research data is forwarded by the transmission data hatch,
 * which already asks its controller for the reception data hatches. The relay never amplifies
 * capacity: the forwarded CWU/t is still bounded by the cable materials on both sides of it, and
 * {@code seen} collections from the asking machine keep relay chains from feeding back into
 * themselves.
 */
public class MetaTileEntityOpticalRepeater extends MultiblockWithDisplayBase implements IOpticalComputationProvider {

    private static final StructureDefinition<?> STRUCTURE_DEFINITION = StructureDefinition.getOrBuild(
            "gregtech:optical_repeater", () -> DeclarativePatternBuilder.start()
                    .aisle("XXX", "XXX", "XXX")
                    .aisle("XXX", "XCX", "XXX")
                    .aisle("XXX", "XSX", "XXX")
                    .self('S', MetaTileEntityOpticalRepeater.class)
                    .block('C',
                            MetaBlocks.FUSION_CASING.getState(BlockFusionCasing.CasingType.SUPERCONDUCTOR_COIL))
                    .casing('X', MetaBlocks.COMPUTER_CASING.getState(BlockComputerCasing.CasingType.COMPUTER_CASING))
                    .hatch(MultiblockAbility.COMPUTATION_DATA_RECEPTION, 0, 4)
                    .hatch(MultiblockAbility.COMPUTATION_DATA_TRANSMISSION, 0, 4)
                    .hatch(MultiblockAbility.OPTICAL_DATA_RECEPTION, 0, 4)
                    .hatch(MultiblockAbility.OPTICAL_DATA_TRANSMISSION, 0, 4)
                    .buildStructureDefinition());

    /** Computation hatches that read an incoming cable; refreshed on structure (re)formation. */
    private List<IOpticalComputationHatch> computationInputs = Collections.emptyList();
    private int dataInputs;
    private int computationOutputs;
    private int dataOutputs;
    private boolean traversingRequest;
    private boolean traversingMax;
    private boolean traversingBridge;

    public MetaTileEntityOpticalRepeater(ResourceLocation metaTileEntityId) {
        super(metaTileEntityId);
    }

    public static IBlockState getCasingState() {
        return MetaBlocks.COMPUTER_CASING.getState(BlockComputerCasing.CasingType.COMPUTER_CASING);
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
        return new MetaTileEntityOpticalRepeater(metaTileEntityId);
    }

    @Override
    protected @NotNull StructureDefinition<?> createStructureDefinition() {
        return STRUCTURE_DEFINITION;
    }

    @Override
    protected void formStructure(@NotNull FormedStructureView formed) {
        formStructureWithDisplay(formed);
        this.computationInputs = new ArrayList<>(getAbilities(MultiblockAbility.COMPUTATION_DATA_RECEPTION));
        this.dataInputs = getAbilities(MultiblockAbility.OPTICAL_DATA_RECEPTION).size();
        this.computationOutputs = getAbilities(MultiblockAbility.COMPUTATION_DATA_TRANSMISSION).size();
        this.dataOutputs = getAbilities(MultiblockAbility.OPTICAL_DATA_TRANSMISSION).size();
    }

    @Override
    public void invalidateStructure() {
        super.invalidateStructure();
        this.computationInputs = Collections.emptyList();
        this.dataInputs = 0;
        this.computationOutputs = 0;
        this.dataOutputs = 0;
    }

    @Override
    protected void updateFormedValid() {
        // the port cache is refreshed when the structure (re)forms; nothing to poll every tick
    }

    /** Whether this relay currently has both something to receive and somewhere to send it. */
    public boolean isForwarding() {
        return isComputationForwarding() || isDataForwarding();
    }

    private boolean isComputationForwarding() {
        return !computationInputs.isEmpty() && computationOutputs > 0;
    }

    private boolean isDataForwarding() {
        return dataInputs > 0 && dataOutputs > 0;
    }

    private int getInputPortCount() {
        return computationInputs.size() + dataInputs;
    }

    private int getOutputPortCount() {
        return computationOutputs + dataOutputs;
    }

    @Override
    public int requestCWUt(int cwut, boolean simulate, @NotNull Collection<IOpticalComputationProvider> seen) {
        if (traversingRequest || cwut <= 0) return 0;
        boolean added = !seen.contains(this);
        if (added) seen.add(this);
        traversingRequest = true;
        try {
            int allocated = 0;
            for (IOpticalComputationProvider provider : computationInputs) {
                if (allocated >= cwut) break;
                if (seen.contains(provider)) continue;
                allocated += provider.requestCWUt(cwut - allocated, simulate, seen);
            }
            return allocated;
        } finally {
            traversingRequest = false;
            if (added) seen.remove(this);
        }
    }

    @Override
    public int getMaxCWUt(@NotNull Collection<IOpticalComputationProvider> seen) {
        if (traversingMax) return 0;
        boolean added = !seen.contains(this);
        if (added) seen.add(this);
        traversingMax = true;
        try {
            int total = 0;
            for (IOpticalComputationProvider provider : computationInputs) {
                if (seen.contains(provider)) continue;
                total += provider.getMaxCWUt(seen);
            }
            return total;
        } finally {
            traversingMax = false;
            if (added) seen.remove(this);
        }
    }

    @Override
    public boolean canBridge(@NotNull Collection<IOpticalComputationProvider> seen) {
        if (traversingBridge) return false;
        boolean added = !seen.contains(this);
        if (added) seen.add(this);
        traversingBridge = true;
        try {
            // no input port at all: pass quietly, the same way an unlinked hatch does
            if (computationInputs.isEmpty()) return true;
            for (IOpticalComputationProvider provider : computationInputs) {
                if (seen.contains(provider)) continue;
                if (provider.canBridge(seen)) return true;
            }
            return false;
        } finally {
            traversingBridge = false;
            if (added) seen.remove(this);
        }
    }

    @Override
    public boolean hasMaintenanceMechanics() {
        return false;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public ICubeRenderer getBaseTexture(IMultiblockPart sourcePart) {
        return Textures.COMPUTER_CASING;
    }

    @SideOnly(Side.CLIENT)
    @Override
    protected @NotNull ICubeRenderer getFrontOverlay() {
        return Textures.DATA_BANK_OVERLAY;
    }

    @Override
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {
        super.renderMetaTileEntity(renderState, translation, pipeline);
        // lastActive is synced to tracking clients; the port cache only exists on the server
        getFrontOverlay().renderOrientedState(renderState, translation, pipeline, getFrontFacing(), lastActive,
                lastActive);
    }

    @Override
    protected void configureDisplayText(MultiblockUIBuilder builder) {
        builder.setWorkingStatus(true, isActive())
                .setWorkingStatusKeys("gregtech.multiblock.idling", "gregtech.multiblock.idling",
                        "gregtech.machine.optical_repeater.forwarding")
                .addCustom((list, syncer) -> {
                    int inputs = syncer.syncInt(this::getInputPortCount);
                    int outputs = syncer.syncInt(this::getOutputPortCount);
                    if (syncer.syncBoolean(this::isStructureFormed)) {
                        list.add(KeyUtil.lang(TextFormatting.GREEN,
                                "gregtech.machine.optical_repeater.channels", inputs, outputs));
                    }
                })
                .addWorkingStatusLine();
    }

    @Override
    public boolean shouldShowVoidingModeButton() {
        return false;
    }

    @Override
    public boolean isActive() {
        return super.isActive() && isForwarding();
    }

    @Override
    public void addInformation(ItemStack stack, @Nullable World world, @NotNull List<String> tooltip,
                               boolean advanced) {
        super.addInformation(stack, world, tooltip, advanced);
        tooltip.add(I18n.format("gregtech.machine.optical_repeater.tooltip.1"));
        tooltip.add(I18n.format("gregtech.machine.optical_repeater.tooltip.2"));
        tooltip.add(I18n.format("gregtech.machine.optical_repeater.tooltip.3"));
        tooltip.add(I18n.format("gregtech.machine.optical_repeater.tooltip.4"));
    }
}
