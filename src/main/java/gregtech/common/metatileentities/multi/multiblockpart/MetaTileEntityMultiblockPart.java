package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.api.capability.IRecipeMapHolder;
import gregtech.api.capability.impl.MultiblockRecipeLogic;
import gregtech.api.metatileentity.ITieredMetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IColorChannelPart;
import gregtech.api.metatileentity.multiblock.IMultiblockAbilityPart;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.metatileentity.multiblock.MultiblockWorldData;
import gregtech.api.mui.factory.MetaTileEntityGuiFactory;
import gregtech.api.mui.widget.SidePanel;
import gregtech.api.util.GTUtility;
import gregtech.api.util.world.ChunkUnloadChecks;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.client.renderer.texture.Textures;
import gregtech.client.renderer.texture.cube.SimpleOrientedCubeRenderer;
import gregtech.client.renderer.texture.cube.VisualStateRenderer;
import gregtech.client.renderer.texture.custom.FireboxActiveRenderer;
import gregtech.client.utils.RenderUtil;
import gregtech.common.creativetab.GTCreativeTabs;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.ColourMultiplier;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.drawable.ItemDrawable;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

import static gregtech.api.capability.GregtechDataCodes.SYNC_CONTROLLER;

public abstract class MetaTileEntityMultiblockPart extends MetaTileEntity
        implements IMultiblockPart, ITieredMetaTileEntity {

    private final int tier;
    protected ICubeRenderer hatchTexture = null;
    private BlockPos controllerPos;
    private MultiblockControllerBase controllerTile;
    private final List<MultiblockControllerBase> attachedControllers = new ArrayList<>(1);

    // Move multiblock parts from the generic machines tab into their own tab
    {
        creativeTabs.add(GTCreativeTabs.TAB_GREGTECH_MULTIBLOCK_PARTS);
        creativeTabs.remove(GTCreativeTabs.TAB_GREGTECH_MACHINES);
    }

    public MetaTileEntityMultiblockPart(ResourceLocation metaTileEntityId, int tier) {
        super(metaTileEntityId);
        this.tier = tier;
        initializeInventory();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Pair<TextureAtlasSprite, Integer> getParticleTexture() {
        return Pair.of(getBaseTexture().getParticleSprite(), getPaintingColorForRendering());
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {
        ICubeRenderer baseTexture = getBaseTexture();
        IVertexOperation[] basePipeline = pipeline;

        boolean colorChannelPart = this instanceof IColorChannelPart part && part.showColorChannelPatch();
        if (!colorChannelPart) {
            pipeline = ArrayUtils.add(pipeline,
                    new ColourMultiplier(GTUtility.convertRGBtoOpaqueRGBA_CL(getPaintingColorForRendering())));
        }

        if (baseTexture instanceof FireboxActiveRenderer || baseTexture instanceof SimpleOrientedCubeRenderer) {
            baseTexture.renderOriented(renderState, translation, pipeline, getFrontFacing());
        } else {
            baseTexture.render(renderState, translation, pipeline);
        }

        if (colorChannelPart && isPainted()) {
            renderColorChannelIndicator(renderState, translation, basePipeline);
        }
    }

    @SideOnly(Side.CLIENT)
    protected void renderColorChannelIndicator(CCRenderState renderState, Matrix4 translation,
                                               IVertexOperation[] pipeline) {
        IVertexOperation[] ops = ArrayUtils.add(pipeline,
                new ColourMultiplier(GTUtility.convertRGBtoOpaqueRGBA_CL(getPaintingColorForRendering())));
        Textures.COLOR_CHANNEL_INDICATOR_COLORED.renderSided(getFrontFacing(), renderState,
                RenderUtil.adjustTrans(translation, getFrontFacing(), 1), ops);
        Textures.COLOR_CHANNEL_INDICATOR_FRAME.renderSided(getFrontFacing(), renderState, translation, pipeline);
    }

    public int getTier() {
        return tier;
    }

    public MultiblockControllerBase getController() {
        return resolveController(false);
    }

    /** Read-only server query. Do not repair the cached attachment or unqueue either chunk. */
    public @Nullable MultiblockControllerBase peekActiveController() {
        if (getWorld() == null || getWorld().isRemote) return null;
        return controllerTile != null && isActiveAttachment(controllerTile) ? controllerTile : null;
    }

    private boolean isActiveAttachment(MultiblockControllerBase controller) {
        return isControllerPresent(controller, false) && controller.getMultiblockParts().contains(this);
    }

    private boolean isControllerPresent(MultiblockControllerBase controller, boolean allowPendingUnload) {
        World world = getWorld();
        if (world == null) return getHolder() == null && controller.getHolder() == null;
        BlockPos pos = controller.getPos();
        if (world.isRemote || controller.getWorld() != world || !controller.isValid() ||
                pos == null || !world.isValid(pos)) return false;
        Chunk chunk = ChunkUnloadChecks.getActiveLoadedChunk(world, pos);
        if (chunk == null && allowPendingUnload) {
            // A queued unload may be cancelled. Reading World here would unqueue it.
            long key = ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4);
            chunk = ChunkUnloadChecks.getLoadedChunkWithoutUnqueue(world, key);
            return chunk != null && chunk.getTileEntityMap().get(pos) == controller.getHolder();
        }
        return chunk != null && chunk.getTileEntityMap().get(pos) == controller.getHolder() &&
                world.getTileEntity(pos) == controller.getHolder();
    }

    @Nullable
    protected MultiblockControllerBase getLoadedController() {
        return resolveController(true);
    }

    @Nullable
    private MultiblockControllerBase resolveController(boolean allowPendingUnload) {
        World world = getWorld();
        if (world == null) return null;
        if (world.isRemote) {
            if (controllerPos == null || !world.isValid(controllerPos)) {
                controllerTile = null;
                return null;
            }
            IChunkProvider provider = world.getChunkProvider();
            Chunk chunk = provider == null ? null :
                    provider.getLoadedChunk(controllerPos.getX() >> 4, controllerPos.getZ() >> 4);
            if (chunk == null || !chunk.isLoaded() || chunk.isEmpty()) {
                controllerTile = null;
                return null;
            }
            TileEntity te = chunk.getTileEntityMap().get(controllerPos);
            if (controllerTile != null && (!controllerTile.isValid() || te != controllerTile.getHolder())) {
                controllerTile = null;
            }
            if (controllerTile == null && te instanceof IGregTechTileEntity gtte &&
                    gtte.getMetaTileEntity() instanceof MultiblockControllerBase controller &&
                    controller.isValid()) {
                controllerTile = controller;
            }
            return controllerTile;
        }
        if (controllerTile == null) return null;
        if (!controllerTile.isValid() || !controllerTile.getMultiblockParts().contains(this)) {
            controllerTile = null;
            return null;
        }
        BlockPos cPos = controllerTile.getPos();
        if (cPos == null || !world.isValid(cPos)) {
            controllerTile = null;
            return null;
        }
        if (world.getChunkProvider() instanceof ChunkProviderServer serverProvider) {
            Chunk chunk = serverProvider.loadedChunks.get(ChunkPos.asLong(cPos.getX() >> 4, cPos.getZ() >> 4));
            if (chunk == null || !chunk.isLoaded()) {
                controllerTile = null;
                return null;
            }
            if (ChunkUnloadChecks.isChunkPendingUnload(world, serverProvider, chunk)) {
                if (!allowPendingUnload) {
                    return null;
                }
                if (chunk.getTileEntityMap().get(cPos) != controllerTile.getHolder()) {
                    controllerTile = null;
                    return null;
                }
                return controllerTile;
            }
            if (world.getTileEntity(cPos) != controllerTile.getHolder()) {
                controllerTile = null;
                return null;
            }
            return controllerTile;
        }
        if (!world.isBlockLoaded(cPos, false)) {
            controllerTile = null;
            return null;
        }
        TileEntity activeTe = world.getTileEntity(cPos);
        if (activeTe != null && activeTe != controllerTile.getHolder()) {
            controllerTile = null;
            return null;
        }
        return controllerTile;
    }

    /**
     * 侧边栏加一颗“打开控制器”的按钮：只要这个仓还挂在某个成型多方块上，就可以一键跳回控制器界面。
     */
    @Override
    protected void registerSidePanelButtons(@NotNull SidePanel sidePanel) {
        super.registerSidePanelButtons(sidePanel);

        MultiblockControllerBase controller = getController();
        if (controller == null) return;

        PanelSyncManager syncManager = sidePanel.getSyncManager();
        syncManager.registerSyncedAction("open_controller", false, true, buffer -> {
            EntityPlayer player = syncManager.getPlayer();
            MultiblockControllerBase current = getController();
            if (player == null || current == null || !current.isValid()) return;
            if (player.world != current.getWorld()) return;
            MetaTileEntityGuiFactory.open(player, current);
        });

        sidePanel.add(new ButtonWidget<>()
                .name("open_controller")
                .size(18)
                .overlay(new ItemDrawable(controller.getStackForm()).asIcon().size(16))
                .addTooltipLine(IKey.lang("gregtech.mui.multiblock_part.open_controller"))
                .onMousePressed(button -> {
                    if (button != 0) return false;
                    syncManager.callSyncedAction("open_controller");
                    return true;
                }));
    }

    @Override
    protected void onReplaced(@Nullable MetaTileEntity replacement) {
        World world = getWorld();
        if (world != null && !world.isRemote) {
            MultiblockControllerBase controller = getLoadedController();
            if (controller != null) {
                controller.invalidateStructure();
            }
            onUnload();
            MultiblockWorldData.get(world).onBlockChanged(getPos(), world.getTotalWorldTime());
        }
    }

    private void setController(MultiblockControllerBase controller1) {
        this.controllerTile = controller1;
        this.controllerPos = controller1 != null && controller1.getPos() != null ?
                controller1.getPos().toImmutable() : null;
        World world = getWorld();
        if (world != null && !world.isRemote) {
            writeCustomData(SYNC_CONTROLLER, writer -> {
                writer.writeBoolean(controllerTile != null);
                if (controllerTile != null) {
                    writer.writeBlockPos(controllerTile.getPos());
                }
            });
        }
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IBlockState getCasingBlock() {
        MultiblockControllerBase controller = getController();
        if (controller != null) {
            return controller.getCasingBlock(this);
        }
        return null;
    }

    public ICubeRenderer getBaseTexture() {
        MultiblockControllerBase controller = getController();
        if (controller != null) {
            IBlockState casing = controller.getCasingBlock(this);
            if (casing != null) return this.hatchTexture = new VisualStateRenderer(casing);
            return this.hatchTexture = controller.getBaseTexture(this);
        } else if (this.hatchTexture != null && !(this.hatchTexture instanceof VisualStateRenderer)) {
            if (hatchTexture != Textures.getInactiveTexture(hatchTexture)) {
                return this.hatchTexture = Textures.getInactiveTexture(hatchTexture);
            }
            return this.hatchTexture;
        } else {
            return Textures.VOLTAGE_CASINGS[tier];
        }
    }

    public boolean shouldRenderOverlay() {
        MultiblockControllerBase controller = getController();
        return controller == null || controller.shouldRenderOverlay(this);
    }

    @Override
    public boolean isValidFrontFacing(EnumFacing facing) {
        return true;
    }

    @Override
    public void setPaintingColor(int paintingColor, @Nullable EnumFacing side) {
        int previousColor = getPaintingColor();
        super.setPaintingColor(paintingColor, side);
        if (previousColor == getPaintingColor()) {
            return;
        }
        // 仅输入部件染色变化影响颜色通道分组;延迟清缓存而不中断正在运行的配方
        if (getWorld() != null && !getWorld().isRemote && isImportPart()) {
            MultiblockControllerBase controller = getLoadedController();
            if (controller instanceof IRecipeMapHolder holder &&
                    holder.getRecipeMapWorkable() instanceof MultiblockRecipeLogic multiblockLogic) {
                multiblockLogic.onHatchColorChanged();
            }
        }
    }

    private boolean isImportPart() {
        if (!(this instanceof IMultiblockAbilityPart<?> abilityPart)) {
            return false;
        }
        List<MultiblockAbility<?>> abilities = abilityPart.getAbilities();
        return abilities.contains(MultiblockAbility.IMPORT_ITEMS) ||
                abilities.contains(MultiblockAbility.IMPORT_FLUIDS) ||
                abilities.contains(MultiblockAbility.STEAM_IMPORT_ITEMS) ||
                abilities.contains(MultiblockAbility.STEAM_IMPORT_FLUID);
    }

    /**
     * 染色随物品保留。物品栏渲染走 {@link MetaTileEntity#getPaintingColorForRendering()},
     * 其在 world 为 null 时改读渲染上下文栈上的 {@code PaintingColor},故颜色也能正确显示。
     */
    @Override
    public void writeItemStackData(NBTTagCompound itemStack) {
        super.writeItemStackData(itemStack);
        if (isPainted()) {
            itemStack.setInteger(TAG_KEY_PAINTING_COLOR, getPaintingColor());
        }
    }

    @Override
    public void initFromItemStackData(NBTTagCompound itemStack) {
        super.initFromItemStackData(itemStack);
        if (itemStack.hasKey(TAG_KEY_PAINTING_COLOR)) {
            // 走 setPaintingColor 以同步客户端,否则颜色通道指示器要等下一次区块同步才显示
            setPaintingColor(itemStack.getInteger(TAG_KEY_PAINTING_COLOR));
        }
    }

    @Override
    public void writeInitialSyncData(PacketBuffer buf) {
        super.writeInitialSyncData(buf);
        MultiblockControllerBase controller = getLoadedController();
        buf.writeBoolean(controller != null);
        if (controller != null) {
            buf.writeBlockPos(controller.getPos());
        }
    }

    @Override
    public void receiveInitialSyncData(PacketBuffer buf) {
        super.receiveInitialSyncData(buf);
        if (buf.readBoolean()) {
            this.controllerPos = buf.readBlockPos();
            this.controllerTile = null;
        }
    }

    @Override
    public void receiveCustomData(int dataId, PacketBuffer buf) {
        super.receiveCustomData(dataId, buf);
        if (dataId == SYNC_CONTROLLER) {
            if (buf.readBoolean()) {
                this.controllerPos = buf.readBlockPos();
                this.controllerTile = null;
            } else {
                this.controllerPos = null;
                this.controllerTile = null;
            }
            scheduleRenderUpdate();
        }
    }

    @Override
    public void onRemoval() {
        super.onRemoval();
        MultiblockControllerBase controller = getLoadedController();
        if (getWorld() != null && !getWorld().isRemote && controller != null) {
            controller.invalidateStructure();
        }
    }

    public boolean hasMultipleFormedControllers() {
        if (attachedControllers.size() < 2) return false;
        boolean found = false;
        for (MultiblockControllerBase controller : attachedControllers) {
            if (!isControllerPresent(controller, true) || !controller.getMultiblockParts().contains(this) ||
                    !controller.isStructureFormed()) continue;
            if (found) return true;
            found = true;
        }
        return false;
    }

    private void pruneAttachments(MultiblockControllerBase changed, boolean adding) {
        BlockPos replaced = adding ? changed.getPos() : null;
        // Attachment callbacks precede publication of the formed state and parts list.
        attachedControllers.removeIf(controller -> controller == changed ||
                replaced != null && replaced.equals(controller.getPos()) || !isControllerPresent(controller, true));
    }

    @Override
    public void addToMultiBlock(MultiblockControllerBase controllerBase) {
        pruneAttachments(controllerBase, true);
        attachedControllers.add(controllerBase);
        setController(controllerBase);
        scheduleRenderUpdate();
    }

    @Override
    public void removeFromMultiBlock(MultiblockControllerBase controllerBase) {
        pruneAttachments(controllerBase, false);
        int remaining = attachedControllers.size();
        MultiblockControllerBase last = remaining == 0 ? null : attachedControllers.get(remaining - 1);
        if (controllerTile != last || last == null && controllerPos != null) setController(last);
        scheduleRenderUpdate();
    }

    @Override
    public boolean isAttachedToMultiBlock() {
        return getController() != null;
    }

    @Override
    public boolean isAttachedIncludingPendingUnload() {
        return getLoadedController() != null;
    }

    @Override
    public int getDefaultPaintingColor() {
        return !isAttachedToMultiBlock() && hatchTexture == null ? super.getDefaultPaintingColor() : 0xFFFFFF;
    }

    @Override
    public boolean getIsWeatherOrTerrainResistant() {
        MultiblockControllerBase controllerBase = getLoadedController();
        if (controllerBase == null) return super.getIsWeatherOrTerrainResistant();
        return controllerBase.isMultiblockPartWeatherResistant(this);
    }
}
