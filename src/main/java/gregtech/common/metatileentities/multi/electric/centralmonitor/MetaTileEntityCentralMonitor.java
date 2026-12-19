package gregtech.common.metatileentities.multi.electric.centralmonitor;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.impl.EnergyContainerList;
import gregtech.api.cover.Cover;
import gregtech.api.gui.GuiTextures;
import gregtech.api.gui.ModularUI;
import gregtech.api.gui.widgets.WidgetGroup;
import gregtech.api.metatileentity.IFastRenderMetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.MultiblockWithDisplayBase;
import gregtech.api.metatileentity.multiblock.ui.MultiblockUIBuilder;
import gregtech.api.pattern.FormedStructureView;
import gregtech.api.pattern.MultiblockShapeInfo;
import gregtech.api.pattern.StructureContributionKey;
import gregtech.api.pattern.StructureDependency;
import gregtech.api.pattern.StructureElementPreviewEntry;
import gregtech.api.pattern.StructureEvaluationContext;
import gregtech.api.pattern.StructureHintResult;
import gregtech.api.pattern.StructureIncrementalSupport;
import gregtech.api.pattern.StructureOperationRequest;
import gregtech.api.pattern.StructureRuntime;
import gregtech.api.pattern.StructureRuntimeDetectionContext;
import gregtech.api.pattern.casing.DeclarativePatternBuilder;
import gregtech.api.pattern.casing.GTStructureChannels;
import gregtech.api.pattern.casing.StructureChannel;
import gregtech.api.pattern.element.Elements;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.ITypedStructureElement;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.pattern.element.impl.ChainElement;
import gregtech.api.pattern.element.impl.HatchElement;
import gregtech.api.pipenet.tile.IPipeTile;
import gregtech.api.pipenet.tile.TileEntityPipeBase;
import gregtech.api.util.BlockInfo;
import gregtech.api.util.FacingPos;
import gregtech.api.util.GTUtility;
import gregtech.api.util.KeyUtil;
import gregtech.api.util.RelativeDirection;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.client.renderer.texture.Textures;
import gregtech.client.utils.RenderUtil;
import gregtech.common.ConfigHolder;
import gregtech.common.blocks.BlockMetalCasing;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.covers.CoverDigitalInterface;
import gregtech.common.gui.widget.monitor.WidgetScreenGrid;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.pipelike.cable.net.EnergyNet;
import gregtech.common.pipelike.cable.net.WorldENet;
import gregtech.common.pipelike.cable.tile.TileEntityCable;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

public class MetaTileEntityCentralMonitor extends MultiblockWithDisplayBase implements IFastRenderMetaTileEntity {

    public final static int MAX_HEIGHT = 9;
    public final static int MAX_WIDTH = 14;
    private final static long ENERGY_COST = ConfigHolder.machines.centralMonitorEuCost;
    private static final int MIN_HEIGHT = 2;
    private static final int MIN_WIDTH = 3;
    private static final StructureContributionKey<MonitorDimensions, MonitorDimensions>
            MONITOR_DIMENSIONS_KEY = StructureContributionKey.uniform(
            "gregtech:central_monitor/dimensions");
    private static final MonitorScreenElement MONITOR_SCREEN_ELEMENT =
            new MonitorScreenElement();
    private static final StructureDefinition<MetaTileEntityCentralMonitor>
            STRUCTURE_DEFINITION = StructureDefinition.getOrBuild(
            "gregtech:central_monitor",
            () -> StructureDefinition
                    .<MetaTileEntityCentralMonitor>builder(
                            RelativeDirection.UP,
                            RelativeDirection.BACK,
                            RelativeDirection.RIGHT)
                    .piece("runtime", "S")
                    .where('S', gregtech.api.pattern.element.Elements.self(
                            MetaTileEntityCentralMonitor.class))
                    .end()
                    .globalAbilityLimit(
                            MultiblockAbility.INPUT_ENERGY, 1, 3)
                    .runtimeDetector(
                            MetaTileEntityCentralMonitor::detectRuntimeStructure)
                    .build());
    // run-time data
    public int width;
    @SideOnly(Side.CLIENT)
    public List<BlockPos> parts;
    public MetaTileEntityMonitorScreen[][] screens;
    // detected structure dimensions
    public int height = 3;
    private long lastUpdate;
    private WeakReference<EnergyNet> currentEnergyNet;
    private List<BlockPos> activeNodes;
    private Set<FacingPos> netCovers;
    private Set<FacingPos> remoteCovers;
    private boolean isActive;
    private EnergyContainerList inputEnergy;

    public MetaTileEntityCentralMonitor(ResourceLocation metaTileEntityId) {
        super(metaTileEntityId);
    }

    public static IBlockState getCasingState() {
        return MetaBlocks.METAL_CASING.getState(BlockMetalCasing.MetalCasingType.STEEL_SOLID);
    }

    private static boolean detectRuntimeStructure(
            @NotNull StructureRuntimeDetectionContext<
                    MetaTileEntityCentralMonitor> context) {
        int detectedHeight = 1;
        for (int vertical = 0; vertical <= MAX_HEIGHT - 2; vertical++) {
            BlockPos probe = context.localPos(
                    vertical, 0, 1,
                    RelativeDirection.UP,
                    RelativeDirection.BACK,
                    RelativeDirection.RIGHT);
            if (!isMonitorScreen(context.getWorld(), probe)) {
                break;
            }
            detectedHeight++;
        }
        BlockPos bottomScreenPos = context.localPos(
                -1, 0, 1,
                RelativeDirection.UP,
                RelativeDirection.BACK,
                RelativeDirection.RIGHT);
        if (!isMonitorScreen(context.getWorld(), bottomScreenPos) || detectedHeight < MIN_HEIGHT) {
            return context.fail(
                    bottomScreenPos,
                    "at least " + MIN_HEIGHT + " contiguous monitor rows",
                    "detected height " + (detectedHeight - 1));
        }

        int detectedWidth = 0;
        for (int column = 1; column <= MAX_WIDTH; column++) {
            BlockPos probe = context.localPos(
                    0, 0, column,
                    RelativeDirection.UP,
                    RelativeDirection.BACK,
                    RelativeDirection.RIGHT);
            if (!isMonitorScreen(context.getWorld(), probe)) {
                break;
            }
            detectedWidth++;
        }
        if (detectedWidth < MIN_WIDTH) {
            return context.fail(
                    context.localPos(
                            0, 0, detectedWidth + 1,
                            RelativeDirection.UP,
                            RelativeDirection.BACK,
                            RelativeDirection.RIGHT),
                    "at least " + MIN_WIDTH + " contiguous monitor columns",
                    "detected width " + detectedWidth);
        }

        for (int column = 1; column <= detectedWidth; column++) {
            BlockPos belowPos = context.localPos(
                    -2, 0, column,
                    RelativeDirection.UP,
                    RelativeDirection.BACK,
                    RelativeDirection.RIGHT);
            BlockPos abovePos = context.localPos(
                    detectedHeight - 1, 0, column,
                    RelativeDirection.UP,
                    RelativeDirection.BACK,
                    RelativeDirection.RIGHT);
            boolean extendsBelow = isMonitorScreen(context.getWorld(), belowPos);
            boolean extendsAbove = isMonitorScreen(context.getWorld(), abovePos);
            if (extendsBelow || extendsAbove) {
                return context.fail(
                        extendsBelow ? belowPos : abovePos,
                        "monitor height in [" + MIN_HEIGHT + ", " + MAX_HEIGHT + "]",
                        "screen wall extends beyond detected height " + detectedHeight);
            }
        }

        MonitorDimensions dimensions =
                new MonitorDimensions(detectedWidth, detectedHeight);
        context.emit(MONITOR_DIMENSIONS_KEY, dimensions);

        IStructureElement<?> controllerElement =
                Elements.self(
                        MetaTileEntityCentralMonitor.class);
        IStructureElement<?> frameElement = new ChainElement(
                Elements.block(getCasingState()),
                new HatchElement(
                        MultiblockAbility.INPUT_ENERGY, 0, 3));

        for (int vertical = -1;
                vertical <= detectedHeight - 2;
                vertical++) {
            BlockPos topPos = context.localPos(
                    vertical, 0, 0,
                    RelativeDirection.UP,
                    RelativeDirection.BACK,
                    RelativeDirection.RIGHT);
            IStructureElement<?> topElement =
                    vertical == 0 ? controllerElement : frameElement;
            if (!context.match(topPos, topElement)) {
                return context.failAgainstWorld(
                        topPos,
                        vertical == 0
                                ? "central monitor controller"
                                : "steel frame or input energy hatch");
            }

            for (int column = 1;
                    column <= detectedWidth;
                    column++) {
                BlockPos screenPos = context.localPos(
                        vertical, 0, column,
                        RelativeDirection.UP,
                        RelativeDirection.BACK,
                        RelativeDirection.RIGHT);
                if (!context.match(screenPos, MONITOR_SCREEN_ELEMENT)) {
                    return context.failAgainstWorld(
                            screenPos,
                            "central monitor screen");
                }
            }

            BlockPos endPos = context.localPos(
                    vertical, 0, detectedWidth + 1,
                    RelativeDirection.UP,
                    RelativeDirection.BACK,
                    RelativeDirection.RIGHT);
            if (!context.match(endPos, frameElement)) {
                return context.failAgainstWorld(
                        endPos,
                        "steel frame or input energy hatch");
            }
        }
        return true;
    }

    private static boolean isMonitorScreen(
            @NotNull World world,
            @NotNull BlockPos pos) {
        if (!world.isBlockLoaded(pos, false)) return false;
        MetaTileEntity metaTileEntity = GTUtility.getMetaTileEntity(world, pos);
        return metaTileEntity != null
                && metaTileEntity.metaTileEntityId.equals(
                MetaTileEntities.MONITOR_SCREEN.metaTileEntityId);
    }

    private EnergyNet getEnergyNet() {
        if (!this.getWorld().isRemote) {
            TileEntity te = getNeighbor(frontFacing.getOpposite());
            if (te instanceof TileEntityCable) {
                TileEntityPipeBase<?, ?> tileEntityCable = (TileEntityCable) te;
                EnergyNet currentEnergyNet = this.currentEnergyNet.get();
                if (currentEnergyNet != null && currentEnergyNet.isValid() &&
                        currentEnergyNet.containsNode(tileEntityCable.getPipePos())) {
                    return currentEnergyNet; // return current net if it is still valid
                }
                WorldENet worldENet = (WorldENet) tileEntityCable.getPipeBlock()
                        .getWorldPipeNet(tileEntityCable.getPipeWorld());
                currentEnergyNet = worldENet.getNetFromPos(tileEntityCable.getPipePos());
                if (currentEnergyNet != null) {
                    this.currentEnergyNet = new WeakReference<>(currentEnergyNet);
                }
                return currentEnergyNet;
            }
        }
        return null;
    }

    private void updateNodes() {
        EnergyNet energyNet = getEnergyNet();
        if (energyNet == null) {
            activeNodes.clear();
            lastUpdate = -1;
            return;
        }
        if (energyNet.getLastUpdate() == lastUpdate) {
            return;
        }
        lastUpdate = energyNet.getLastUpdate();
        activeNodes.clear();
        energyNet.getAllNodes().forEach((pos, node) -> {
            if (node.isActive) {
                activeNodes.add(pos);
            }
        });
    }

    public void addRemoteCover(FacingPos cover) {
        if (remoteCovers != null) {
            if (remoteCovers.add(cover)) {
                writeCustomData(GregtechDataCodes.UPDATE_COVERS, this::writeCovers);
            }
        }
    }

    private boolean checkCovers() {
        boolean dirty = false;
        updateNodes();
        Set<FacingPos> checkCovers = new HashSet<>();
        World world = this.getWorld();
        for (BlockPos pos : activeNodes) {
            if (!world.isBlockLoaded(pos, false)) continue;
            TileEntity tileEntityCable = world.getTileEntity(pos);
            if (!(tileEntityCable instanceof TileEntityPipeBase)) {
                continue;
            }
            for (EnumFacing facing : EnumFacing.VALUES) {
                if (((IPipeTile<?, ?>) tileEntityCable).isConnected(facing)) {
                    BlockPos adjacent = pos.offset(facing);
                    if (!world.isBlockLoaded(adjacent, false)) continue;
                    TileEntity tileEntity = world.getTileEntity(adjacent);
                    if (tileEntity instanceof IGregTechTileEntity) {
                        MetaTileEntity metaTileEntity = ((IGregTechTileEntity) tileEntity).getMetaTileEntity();
                        if (metaTileEntity != null) {
                            Cover cover = metaTileEntity.getCoverAtSide(facing.getOpposite());
                            if (cover instanceof CoverDigitalInterface digitalInterface && digitalInterface.isProxy()) {
                                checkCovers.add(new FacingPos(metaTileEntity.getPos(), cover.getAttachedSide()));
                            }
                        }
                    }
                }
            }
        }
        Iterator<FacingPos> iterator = remoteCovers.iterator();
        while (iterator.hasNext()) {
            FacingPos blockPosFace = iterator.next();
            if (!world.isBlockLoaded(blockPosFace.getPos(), false)) continue;
            TileEntity tileEntity = world.getTileEntity(blockPosFace.getPos());
            if (tileEntity instanceof IGregTechTileEntity) {
                MetaTileEntity metaTileEntity = ((IGregTechTileEntity) tileEntity).getMetaTileEntity();
                if (metaTileEntity != null) {
                    Cover cover = metaTileEntity.getCoverAtSide(blockPosFace.getFacing());
                    if (cover instanceof CoverDigitalInterface digitalInterface && digitalInterface.isProxy()) {
                        continue;
                    }
                }
            }
            iterator.remove();
            dirty = true;
        }
        retainUnloadedCovers(netCovers, checkCovers, pos -> world.isBlockLoaded(pos, false));
        if (checkCovers.size() != netCovers.size() || !netCovers.containsAll(checkCovers)) {
            netCovers = checkCovers;
            dirty = true;
        }
        return dirty;
    }

    static void retainUnloadedCovers(@Nullable Set<FacingPos> existingCovers, Set<FacingPos> rebuiltCovers,
                                     Predicate<BlockPos> isBlockLoaded) {
        if (existingCovers == null) return;
        for (FacingPos existing : existingCovers) {
            if (rebuiltCovers.contains(existing)) continue;
            BlockPos coverPos = existing.getPos();
            BlockPos sourceCablePos = coverPos.offset(existing.getFacing());
            if (!isBlockLoaded.test(coverPos) || !isBlockLoaded.test(sourceCablePos)) {
                rebuiltCovers.add(existing);
            }
        }
    }

    private void writeCovers(PacketBuffer buf) {
        if (netCovers == null) {
            buf.writeInt(0);
        } else {
            buf.writeInt(netCovers.size());
            for (FacingPos cover : netCovers) {
                buf.writeBlockPos(cover.getPos());
                buf.writeByte(cover.getFacing().getIndex());
            }
        }
        if (remoteCovers == null) {
            buf.writeInt(0);
        } else {
            buf.writeInt(remoteCovers.size());
            for (FacingPos cover : remoteCovers) {
                buf.writeBlockPos(cover.getPos());
                buf.writeByte(cover.getFacing().getIndex());
            }
        }
    }

    private void readCovers(PacketBuffer buf) {
        netCovers = new HashSet<>();
        remoteCovers = new HashSet<>();
        int size = buf.readInt();
        for (int i = 0; i < size; i++) {
            netCovers.add(new FacingPos(buf.readBlockPos(), EnumFacing.byIndex(buf.readByte())));
        }
        size = buf.readInt();
        for (int i = 0; i < size; i++) {
            remoteCovers.add(new FacingPos(buf.readBlockPos(), EnumFacing.byIndex(buf.readByte())));
        }
    }

    private void writeParts(PacketBuffer buf) {
        buf.writeInt(
                (int) this.getMultiblockParts().stream().filter(MetaTileEntityMonitorScreen.class::isInstance).count());
        this.getMultiblockParts().forEach(part -> {
            if (part instanceof MetaTileEntityMonitorScreen) {
                buf.writeBlockPos(((MetaTileEntityMonitorScreen) part).getPos());
            }
        });
    }

    private void readParts(PacketBuffer buf) {
        parts = new ArrayList<>();
        clearScreens();
        int size = buf.readInt();
        for (int i = 0; i < size; i++) {
            parts.add(buf.readBlockPos());
        }
    }

    public boolean isActive() {
        return isStructureFormed() && isActive;
    }

    private void setActive(boolean isActive) {
        if (isActive == this.isActive) return;
        this.isActive = isActive;
        writeCustomData(GregtechDataCodes.UPDATE_ACTIVE, buf -> buf.writeBoolean(this.isActive));
    }

    private void clearScreens() {
        if (screens != null) {
            for (MetaTileEntityMonitorScreen[] screen : screens) {
                for (MetaTileEntityMonitorScreen s : screen) {
                    if (s != null) s.removeFromMultiBlock(this);
                }
            }
        }
        screens = new MetaTileEntityMonitorScreen[width][height];
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {
        super.renderMetaTileEntity(renderState, translation, pipeline);
        Textures.SCREEN.renderSided(getFrontFacing(), renderState, translation, pipeline);
        Textures.COVER_INTERFACE_PROXY.renderSided(getFrontFacing().getOpposite(), renderState, translation, pipeline);
    }

    @Override
    protected void configureDisplayText(MultiblockUIBuilder builder) {
        builder.addCustom((list, syncer) -> {
            if (isStructureFormed()) {
                list.add(KeyUtil.lang(TextFormatting.GRAY, "gregtech.multiblock.central_monitor.height",
                        syncer.syncInt(this.height)));
                list.add(KeyUtil.lang(TextFormatting.GRAY, "gregtech.multiblock.central_monitor.width",
                        syncer.syncInt(this.width)));
            }
        });
    }

    @Override
    protected void configureWarningText(MultiblockUIBuilder builder) {
        builder.addCustom((list, syncer) -> {
            if (syncer.syncBoolean(() -> isStructureFormed() && !drainEnergy(true))) {
                list.add(KeyUtil.lang(TextFormatting.GRAY, "gregtech.multiblock.central_monitor.low_power"));
            }
        });
    }

    @Override
    public boolean shouldShowVoidingModeButton() {
        return false;
    }

    @Override
    public void writeInitialSyncData(PacketBuffer buf) {
        super.writeInitialSyncData(buf);
        buf.writeInt(width);
        buf.writeInt(height);
        buf.writeBoolean(isActive);
        writeCovers(buf);
        writeParts(buf);
    }

    @Override
    public void receiveInitialSyncData(PacketBuffer buf) {
        super.receiveInitialSyncData(buf);
        this.width = buf.readInt();
        this.height = buf.readInt();
        this.isActive = buf.readBoolean();
        readCovers(buf);
        readParts(buf);
    }

    @Override
    public void receiveCustomData(int id, PacketBuffer buf) {
        super.receiveCustomData(id, buf);
        if (id == GregtechDataCodes.UPDATE_ALL) {
            this.width = buf.readInt();
            this.height = buf.readInt();
            readCovers(buf);
            readParts(buf);
        } else if (id == GregtechDataCodes.UPDATE_COVERS) {
            readCovers(buf);
        } else if (id == GregtechDataCodes.UPDATE_ACTIVE) {
            this.isActive = buf.readBoolean();
        } else if (id == GregtechDataCodes.STRUCTURE_FORMED) {
            if (!this.isStructureFormed()) {
                clearScreens();
            }
        }
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity metaTileEntityHolder) {
        return new MetaTileEntityCentralMonitor(metaTileEntityId);
    }

    @Override
    protected void updateFormedValid() {
        if (this.getOffsetTimer() % 20 == 0) {
            setActive(drainEnergy(false));
            if (checkCovers()) {
                this.getMultiblockParts().forEach(part -> {
                    Set<FacingPos> covers = getAllCovers();
                    if (part instanceof MetaTileEntityMonitorScreen) {
                        ((MetaTileEntityMonitorScreen) part).updateCoverValid(covers);
                    }
                });
                writeCustomData(GregtechDataCodes.UPDATE_COVERS, this::writeCovers);
            }
        }
    }

    /**
     * @return if the Central Monitor was able to drain enough energy.
     */
    private boolean drainEnergy(boolean simulate) {
        long energyToDrain = CentralMonitorHelper.computeMonitorEnergyCost(ENERGY_COST,
                this.getMultiblockParts().size());
        long resultEnergy = inputEnergy.getEnergyStored() - energyToDrain;
        if (resultEnergy >= 0L && resultEnergy <= inputEnergy.getEnergyCapacity()) {
            if (!simulate)
                inputEnergy.changeEnergy(-energyToDrain);
            return true;
        }
        return false;
    }

    public Set<FacingPos> getAllCovers() {
        Set<FacingPos> allCovers = new HashSet<>();
        if (netCovers != null) {
            allCovers.addAll(netCovers);
        }
        if (remoteCovers != null) {
            allCovers.addAll(remoteCovers);
        }
        return allCovers;
    }

    @Override
    protected StructureDefinition<?> createStructureDefinition() {
        return STRUCTURE_DEFINITION;
    }

    @NotNull
    private StructureDefinition<?> buildToolingDefinition(int previewHeight) {
        StringBuilder start = new StringBuilder("AS");
        StringBuilder slice = new StringBuilder("BB");
        StringBuilder end = new StringBuilder("AA");
        for (int i = 0; i < previewHeight - 2; i++) {
            start.append('A');
            slice.append('B');
            end.append('A');
        }
        return DeclarativePatternBuilder.start(
                RelativeDirection.UP, RelativeDirection.BACK, RelativeDirection.RIGHT)
                .piece("top")
                .aisle(start.toString())
                .repeatablePiece("body", MIN_WIDTH, MAX_WIDTH)
                .aisle(slice.toString())
                .withAisleChannel(GTStructureChannels.STRUCTURE_WIDTH.getName())
                .piece("bottom")
                .aisle(end.toString())
                .self('S', MetaTileEntityCentralMonitor.class)
                .metaTileEntities('B', MetaTileEntities.MONITOR_SCREEN)
                .casing('A', getCasingState())
                .energyInput(1, 3)
                .buildStructureDefinition();
    }

    @Override
    public List<MultiblockShapeInfo> getMatchingShapes() {
        return getMatchingShapes(Collections.emptyMap());
    }

    @Override
    public List<MultiblockShapeInfo> getMatchingShapes(
            @Nullable Map<String, Integer> channelValues) {
        StructureRuntime runtime =
                createDynamicStructureRuntime(buildToolingDefinition(resolvePreviewHeight(channelValues)));
        return Collections.singletonList(runtime.previewMultiPiece(
                StructureOperationRequest.previewMultiPiece(
                        channelValues, this)).getShape());
    }

    @NotNull
    @Override
    public Map<BlockPos, StructureElementPreviewEntry>
    buildStructurePreviewEntries(
            @Nullable Map<String, Integer> channelValues) {
        StructureRuntime runtime =
                createDynamicStructureRuntime(buildToolingDefinition(resolvePreviewHeight(channelValues)));
        return runtime.previewMultiPiece(
                StructureOperationRequest.previewMultiPiece(
                        channelValues, this)).getPreviewEntries();
    }

    @Override
    public boolean autoBuildStructure(
            @NotNull StructureOperationRequest request) {
        request.requireBuildKind();
        createDynamicStructureRuntime(buildToolingDefinition(resolvePreviewHeight(request.getChannelValues())))
                .buildAllPieces(request);
        return true;
    }

    @Override
    public void spawnStructureHints(
            @NotNull StructureOperationRequest request) {
        hintStructure(request);
    }

    @NotNull
    @Override
    public StructureHintResult hintStructure(
            @NotNull StructureOperationRequest request) {
        return createDynamicStructureRuntime(buildToolingDefinition(resolvePreviewHeight(request.getChannelValues())))
                .hintAllPieces(request);
    }

    /**
     * Resolve the preview height from channel values, falling back to the last detected height when no
     * {@code structure_height} channel is present or the value is out of range.
     */
    private int resolvePreviewHeight(@Nullable Map<String, Integer> channelValues) {
        Integer ch = channelValues != null
                ? channelValues.get(GTStructureChannels.STRUCTURE_HEIGHT.getName())
                : null;
        return CentralMonitorHelper.resolvePreviewHeight(ch != null ? ch : 0, this.height);
    }

    @NotNull
    @Override
    protected StructureRuntime createToolingPreviewRuntime(
            @Nullable Map<String, Integer> channelValues) {
        return createDynamicStructureRuntime(
                buildToolingDefinition(resolvePreviewHeight(channelValues)));
    }

    /**
     * Expose width and height channels so the structure projector can configure preview size and auto-build dimensions
     * for the central monitor. The runtime structure definition is a minimal runtime-detected piece and does not carry
     * channel metadata, so the channels are reported here explicitly based on the tooling definition's capabilities.
     */
    @NotNull
    @Override
    public List<StructureChannel> getSupportedChannels() {
        return Arrays.asList(
                GTStructureChannels.STRUCTURE_WIDTH,
                GTStructureChannels.STRUCTURE_HEIGHT);
    }

    @NotNull
    @Override
    public int[] getChannelRange(@NotNull StructureChannel channel) {
        if (channel == GTStructureChannels.STRUCTURE_WIDTH) {
            return new int[] { MIN_WIDTH, MAX_WIDTH };
        }
        if (channel == GTStructureChannels.STRUCTURE_HEIGHT) {
            return new int[] { MIN_HEIGHT, MAX_HEIGHT };
        }
        return new int[] { 0, 0 };
    }

    @Override
    @SideOnly(Side.CLIENT)
    public String[] getDescription() {
        return new String[] { I18n.format("gregtech.multiblock.central_monitor.tooltip.1") };
    }

    @Override
    protected void formStructure(@NotNull FormedStructureView formed) {
        MonitorDimensions dimensions = formed.getAggregate(
                MONITOR_DIMENSIONS_KEY);
        if (dimensions == null) {
            invalidateStructure();
            return;
        }
        width = dimensions.width;
        height = dimensions.height;
        formStructureWithDisplay(formed);
        lastUpdate = 0;
        currentEnergyNet = new WeakReference<>(null);
        activeNodes = new ArrayList<>();
        netCovers = new HashSet<>();
        remoteCovers = new HashSet<>();
        inputEnergy = new EnergyContainerList(this.getAbilities(MultiblockAbility.INPUT_ENERGY));
        checkCovers();
        screens = new MetaTileEntityMonitorScreen[width][height];
        for (IMultiblockPart part : this.getMultiblockParts()) {
            if (part instanceof MetaTileEntityMonitorScreen screen) {
                int screenX = screen.getX();
                int screenY = screen.getY();
                if (CentralMonitorHelper.isScreenCoordInBounds(screenX, screenY, width, height)) {
                    screens[screenX][screenY] = screen;
                }
            }
        }
        writeCustomData(GregtechDataCodes.UPDATE_ALL, packetBuffer -> {
            packetBuffer.writeInt(width);
            packetBuffer.writeInt(height);
            writeCovers(packetBuffer);
            writeParts(packetBuffer);
        });
    }

    @Override
    public <T> T getCapability(Capability<T> capability, EnumFacing side) {
        if (side == this.frontFacing.getOpposite() && capability == GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER) {
            return GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER.cast(IEnergyContainer.DEFAULT);
        }
        return null;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public ICubeRenderer getBaseTexture(IMultiblockPart iMultiblockPart) {
        return Textures.SOLID_STEEL_CASING;
    }

    @Override
    public boolean shouldRenderInPass(int pass) {
        if (this.isStructureFormed()) {
            return pass == 0;
        }
        return false;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean isGlobalRenderer() {
        return true;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderMetaTileEntity(double x, double y, double z, float partialTicks) {
        World world = getWorld();
        if (world == null || !isStructureFormed() || screens == null) return;
        RenderUtil.useStencil(() -> {
            GlStateManager.pushMatrix();
            try {
                RenderUtil.moveToFace(x, y, z, frontFacing);
                RenderUtil.rotateToFace(frontFacing, upwardsFacing);
                // Anchor the mask at the far edge because local -X points toward structure RIGHT.
                RenderUtil.renderRect(-0.5f - width, -0.5f - (height - 2), width, height, 0.001f, 0xFF000000);
            } finally {
                GlStateManager.popMatrix();
            }
        }, () -> {
            if (isActive) RenderUtil.useLightMap(240, 240, () -> renderScreens(world, x, y, z, partialTicks));
        }, true);
    }

    @SideOnly(Side.CLIENT)
    private void renderScreens(World world, double x, double y, double z, float partialTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.player;
        RayTraceResult lookedAt = player == null || mc.playerController == null ? null :
                player.rayTrace(mc.playerController.getBlockReachDistance(), partialTicks);
        BlockPos origin = getPos();
        for (int column = 0; column < width; column++) {
            for (int row = 0; row < height; row++) {
                MetaTileEntityMonitorScreen screen = screens[column][row];
                if (screen == null) continue;
                if (!screen.isValid() || !world.isBlockLoaded(screen.getPos(), false)) {
                    screen.removeFromMultiBlock(this);
                    screens[column][row] = null;
                    continue;
                }
                if (!screen.isActive()) continue;
                BlockPos pos = screen.getPos();
                GlStateManager.pushMatrix();
                try {
                    RenderUtil.moveToFace(x + pos.getX() - origin.getX(), y + pos.getY() - origin.getY(),
                            z + pos.getZ() - origin.getZ(), frontFacing);
                    RenderUtil.rotateToFace(frontFacing, upwardsFacing);
                    screen.renderScreen(partialTicks, lookedAt);
                } finally {
                    GlStateManager.popMatrix();
                }
            }
        }

        for (BlockPos pos : parts) {
            if (!world.isBlockLoaded(pos, false)) continue;
            if (world.getTileEntity(pos) instanceof IGregTechTileEntity holder &&
                    holder.getMetaTileEntity() instanceof MetaTileEntityMonitorScreen screen) {
                int column = screen.getX();
                int row = screen.getY();
                if (!CentralMonitorHelper.isScreenCoordInBounds(column, row, width, height)) continue;
                if (screens[column][row] == screen) continue;
                if (screens[column][row] != null) {
                    screens[column][row].removeFromMultiBlock(this);
                }
                screen.addToMultiBlock(this);
                screens[column][row] = screen;
            }
        }
    }

    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        BlockPos sp, ep;
        EnumFacing spin = this.upwardsFacing;
        if (frontFacing.getAxis() == EnumFacing.Axis.Y) {
            sp = this.getPos().offset(spin, -2);
            ep = sp.offset(spin, height + 1).offset(spin.rotateY(), (width + 2) * frontFacing.getYOffset());
        } else {
            if (spin == EnumFacing.NORTH) {
                sp = this.getPos().offset(EnumFacing.DOWN, 2);
                ep = sp.offset(EnumFacing.UP, height + 1).offset(this.frontFacing.rotateY(), -width - 2);
            } else if (spin == EnumFacing.SOUTH) {
                sp = this.getPos().offset(EnumFacing.UP, 2);
                ep = sp.offset(EnumFacing.DOWN, height + 1).offset(this.frontFacing.rotateY(), width + 2);
            } else if (spin == EnumFacing.WEST) {
                sp = this.getPos().offset(frontFacing.rotateY(), -2);
                ep = sp.offset(frontFacing.rotateY(), height + 1).offset(EnumFacing.UP, width + 2);
            } else {
                sp = this.getPos().offset(frontFacing.rotateY(), 2);
                ep = sp.offset(frontFacing.rotateY(), -height - 1).offset(EnumFacing.DOWN, width + 2);
            }
        }
        return new AxisAlignedBB(sp, ep);
    }

    // Disallow flip because otherwise a controller could be shared between multiple valid structures
    @Override
    public boolean allowsFlip() {
        return false;
    }

    @Override
    protected ModularUI createUI(EntityPlayer entityPlayer) {
        if (!isActive()) {
            return super.createUI(entityPlayer);
        } else {
            WidgetScreenGrid[][] screenGrids = new WidgetScreenGrid[width][height];
            WidgetGroup group = new WidgetGroup();
            for (int i = 0; i < width; i++) {
                for (int j = 0; j < height; j++) {
                    screenGrids[i][j] = new WidgetScreenGrid(4 * width, 4 * height, i, j);
                    group.addWidget(screenGrids[i][j]);
                }
            }
            if (!this.getWorld().isRemote) {
                this.getMultiblockParts().forEach(part -> {
                    if (part instanceof MetaTileEntityMonitorScreen screen) {
                        int x = screen.getX();
                        int y = screen.getY();
                        if (CentralMonitorHelper.isScreenCoordInBounds(x, y, width, height)) {
                            screenGrids[x][y].setScreen(screen);
                        }
                    }
                });
            } else {
                parts.forEach(partPos -> {
                    if (!getWorld().isBlockLoaded(partPos, false)) return;
                    TileEntity tileEntity = getWorld().getTileEntity(partPos);
                    if (tileEntity instanceof IGregTechTileEntity && ((IGregTechTileEntity) tileEntity)
                            .getMetaTileEntity() instanceof MetaTileEntityMonitorScreen part) {
                        int x = part.getX();
                        int y = part.getY();
                        if (CentralMonitorHelper.isScreenCoordInBounds(x, y, width, height)) {
                            screenGrids[x][y].setScreen(part);
                        }
                    }
                });
            }
            return ModularUI.builder(GuiTextures.BOXED_BACKGROUND, 28 * width, 28 * height)
                    .widget(group)
                    .build(this.getHolder(), entityPlayer);
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World player, List<String> tooltip, boolean advanced) {
        super.addInformation(stack, player, tooltip, advanced);
        tooltip.add(I18n.format("gregtech.multiblock.central_monitor.tooltip.1"));
        tooltip.add(I18n.format("gregtech.multiblock.central_monitor.tooltip.2", MAX_WIDTH, MAX_HEIGHT));
        tooltip.add(I18n.format("gregtech.multiblock.central_monitor.tooltip.3"));
        tooltip.add(I18n.format("gregtech.multiblock.central_monitor.tooltip.4", ENERGY_COST));
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addToolUsages(ItemStack stack, @Nullable World world, List<String> tooltip, boolean advanced) {
        tooltip.add(I18n.format("gregtech.tool_action.wrench.set_facing"));
    }

    @Override
    public boolean hasMaintenanceMechanics() {
        return false;
    }

    private static final class MonitorDimensions {

        private final int width;
        private final int height;

        private MonitorDimensions(int width, int height) {
            this.width = width;
            this.height = height;
        }

        @Override
        public boolean equals(Object object) {
            if (this == object) return true;
            if (!(object instanceof MonitorDimensions)) return false;
            MonitorDimensions that = (MonitorDimensions) object;
            return width == that.width && height == that.height;
        }

        @Override
        public int hashCode() {
            return 31 * width + height;
        }

        @Override
        public String toString() {
            return width + "x" + height;
        }
    }

    private static final class MonitorScreenElement
            implements ITypedStructureElement<Object> {

        private final StructureElementPreview preview =
                StructureElementPreview.of(this::getCandidates);

        @Override
        public boolean check(
                @NotNull StructureEvaluationContext<Object> context) {
            MetaTileEntity metaTileEntity =
                    GTUtility.getMetaTileEntity(
                            context.getWorld(), context.getPos());
            if (metaTileEntity == null
                    || !metaTileEntity.metaTileEntityId.equals(
                    MetaTileEntities.MONITOR_SCREEN.metaTileEntityId)) {
                return false;
            }
            if (metaTileEntity instanceof IMultiblockPart) {
                context.getCollector().addPart(
                        (IMultiblockPart) metaTileEntity);
            }
            return true;
        }

        @Override
        public BlockInfo[] getCandidates() {
            return Elements.metaTileEntities(MetaTileEntities.MONITOR_SCREEN).getCandidates();
        }

        @NotNull
        @Override
        public StructureElementPreview getPreview() {
            return preview;
        }

        @NotNull
        @Override
        public StructureIncrementalSupport getIncrementalSupport() {
            return StructureIncrementalSupport.TYPED_CONTRIBUTION;
        }

        @NotNull
        @Override
        public Set<StructureDependency> getDependencies() {
            return Collections.emptySet();
        }
    }
}
