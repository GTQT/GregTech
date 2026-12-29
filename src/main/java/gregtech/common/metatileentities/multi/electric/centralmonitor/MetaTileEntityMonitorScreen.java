package gregtech.common.metatileentities.multi.electric.centralmonitor;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.cover.Cover;
import gregtech.api.cover.CoverHolder;
import gregtech.api.items.behavior.MonitorPluginBaseBehavior;
import gregtech.api.items.behavior.ProxyHolderPluginBehavior;
import gregtech.api.items.itemhandlers.GTItemStackHandler;
import gregtech.api.items.toolitem.ToolClasses;
import gregtech.api.items.toolitem.ToolHelper;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.pipenet.tile.IPipeTile;
import gregtech.api.util.FacingPos;
import gregtech.api.util.GTLog;
import gregtech.api.util.LocalizationUtils;
import gregtech.api.util.world.ChunkUnloadChecks;
import gregtech.client.renderer.monitor.MonitorScreenRenderer;
import gregtech.common.covers.CoverDigitalInterface;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityMultiblockPart;
import gregtech.common.mui.monitor.MonitorScreenPanel;
import gregtech.core.network.packets.ServerPacketTargetHelper;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import codechicken.lib.raytracer.CuboidRayTraceResult;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

public class MetaTileEntityMonitorScreen extends MetaTileEntityMultiblockPart {

    // run-time data
    public CoverDigitalInterface coverTMP;
    public MonitorPluginBaseBehavior plugin;
    // persistent data
    public FacingPos coverPos;
    public CoverDigitalInterface.MODE mode = CoverDigitalInterface.MODE.FLUID;
    public int slot = 0;
    public float scale = 1;
    public int frameColor = 0XFF00FF00;
    private long lastClickTime;
    private UUID lastClickUUID;
    private ItemStackHandler inventory;
    private ItemStack installed = ItemStack.EMPTY;
    private MonitorPluginBaseBehavior installedType;
    private NBTTagCompound clientPluginConfig;
    private long pluginGeneration;

    public MetaTileEntityMonitorScreen(ResourceLocation metaTileEntityId) {
        super(metaTileEntityId, 1);
    }

    private static double[] handleRayTraceResult(RayTraceResult rayTraceResult) {
        BlockPos blockPos = rayTraceResult.getBlockPos();
        return CentralMonitorHelper.computeHitLocalCoords(rayTraceResult.sideHit,
                rayTraceResult.hitVec.x, rayTraceResult.hitVec.y, rayTraceResult.hitVec.z,
                blockPos.getX(), blockPos.getY(), blockPos.getZ());
    }

    public void setMode(FacingPos cover, CoverDigitalInterface.MODE mode) {
        CoverDigitalInterface last_cover = this.getCoverFromPosSide(coverPos);
        CoverDigitalInterface now_cover = this.getCoverFromPosSide(cover);
        if (this.mode == mode) {
            if (Objects.equals(cover, coverPos) && last_cover == null && cover == null ||
                    last_cover != null && last_cover == now_cover) {
                return;
            }
        }
        if (last_cover != null && this.mode != CoverDigitalInterface.MODE.PROXY) {
            last_cover.unSubProxyMode(this.mode);
        }
        if (now_cover != null && mode != CoverDigitalInterface.MODE.PROXY) {
            now_cover.subProxyMode(mode);
        }
        this.coverTMP = null;
        this.coverPos = cover;
        this.mode = mode;
        updateProxyPlugin();
        writeCustomData(GregtechDataCodes.UPDATE_ALL, this::writeSync);
        this.markDirty();
    }

    public void setMode(FacingPos cover) {
        setMode(cover, this.mode);
    }

    public void setMode(CoverDigitalInterface.MODE mode) {
        this.setMode(this.coverPos, mode);
    }

    public void setConfig(int slot, float scale, int color) {
        int nextSlot = CentralMonitorHelper.sanitizeConfigSlot(slot, this.slot);
        float nextScale = CentralMonitorHelper.sanitizeConfigScale(scale, this.scale);
        if (this.scale == nextScale && this.slot == nextSlot && this.frameColor == color)
            return;
        this.slot = nextSlot;
        this.scale = nextScale;
        this.frameColor = color;
        writeCustomData(GregtechDataCodes.UPDATE_ALL, this::writeSync);
        markDirty();
    }

    public CoverDigitalInterface getCoverFromPosSide(FacingPos posFacing) {
        if (posFacing == null) return null;
        TileEntity tile = getLoadedTile(posFacing.getPos());
        CoverHolder coverHolder = null;
        if (tile instanceof IGregTechTileEntity holder && holder.isValid()) {
            coverHolder = holder.getMetaTileEntity();
        } else if (tile instanceof IPipeTile<?, ?> pipeTile) {
            coverHolder = pipeTile.getCoverableImplementation();
        }
        if (coverHolder != null) {
            Cover cover = coverHolder.getCoverAtSide(posFacing.getFacing());
            if (cover instanceof CoverDigitalInterface digitalInterface) {
                return digitalInterface;
            }
        }
        return null;
    }

    static List<CoverDigitalInterface> collectLoadedCovers(Collection<FacingPos> coverPositions,
                                                             Function<FacingPos, CoverDigitalInterface> resolver) {
        List<CoverDigitalInterface> covers = new ArrayList<>();
        for (FacingPos coverPos : coverPositions) {
            CoverDigitalInterface cover = resolver.apply(coverPos);
            if (cover != null) {
                covers.add(cover);
            }
        }
        return covers;
    }

    public IGregTechTileEntity getHolderFromPos(BlockPos pos) {
        TileEntity te = getLoadedTile(pos);
        if (te instanceof IGregTechTileEntity && ((IGregTechTileEntity) te).isValid()) {
            return (IGregTechTileEntity) te;
        }
        return null;
    }

    @Nullable
    private TileEntity getLoadedTile(@Nullable BlockPos pos) {
        World world = getWorld();
        return ChunkUnloadChecks.isBlockActiveAndLoaded(world, pos) ? world.getTileEntity(pos) : null;
    }

    public void updateCoverValid(Set<FacingPos> covers) {
        if (this.coverPos != null) {
            if (!covers.contains(this.coverPos)) {
                setMode(null, CoverDigitalInterface.MODE.PROXY);
            }
        }
    }

    private void writeSync(PacketBuffer buf) {
        buf.writeBoolean(this.coverPos != null);
        if (this.coverPos != null) {
            buf.writeBlockPos(coverPos.getPos());
            buf.writeByte(coverPos.getFacing().getIndex());
        }
        buf.writeByte(this.mode.ordinal());
        buf.writeVarInt(this.slot);
        buf.writeFloat(this.scale);
        buf.writeVarInt(this.frameColor);
    }

    private void readSync(PacketBuffer buf) {
        if (buf.readBoolean()) {
            BlockPos pos = buf.readBlockPos();
            EnumFacing side = EnumFacing.byIndex(buf.readByte());
            FacingPos pair = new FacingPos(pos, side);
            if (!pair.equals(this.coverPos)) {
                this.coverTMP = null;
                this.coverPos = pair;
            }
        } else {
            this.coverPos = null;
            this.coverTMP = null;
        }
        byte rawMode = buf.readByte();
        int modeOrdinal = CentralMonitorHelper.clampModeOrdinal(rawMode, CoverDigitalInterface.MODE.VALUES.length);
        if (modeOrdinal != rawMode) {
            GTLog.logger.error("Invalid monitor screen mode ordinal {} in sync packet at position {}", rawMode,
                    getPos());
        }
        this.mode = CoverDigitalInterface.MODE.VALUES[modeOrdinal];
        this.slot = CentralMonitorHelper.sanitizeConfigSlot(buf.readVarInt(), 0);
        this.scale = CentralMonitorHelper.sanitizeConfigScale(buf.readFloat(), 1.0f);
        this.frameColor = buf.readVarInt();
        updateProxyPlugin();
    }

    private void updateProxyPlugin() {
        if (this.plugin instanceof ProxyHolderPluginBehavior) {
            if (this.mode == CoverDigitalInterface.MODE.PROXY && coverPos != null) {
                ((ProxyHolderPluginBehavior) this.plugin).onHolderPosUpdated(coverPos.getPos());
            } else {
                ((ProxyHolderPluginBehavior) this.plugin).onHolderPosUpdated(null);
            }
        }
    }

    public int getX() {
        MultiblockControllerBase controller = this.getController();
        if (controller != null) {
            BlockPos ctrlPos = controller.getPos();
            BlockPos screenPos = this.getPos();
            return CentralMonitorHelper.computeScreenX(
                    controller.getFrontFacing(), controller.getUpwardsFacing(),
                    ctrlPos.getX(), ctrlPos.getY(), ctrlPos.getZ(),
                    screenPos.getX(), screenPos.getY(), screenPos.getZ());
        }
        return -1;
    }

    public int getY() {
        MultiblockControllerBase controller = this.getController();
        if (controller != null) {
            BlockPos ctrlPos = controller.getPos();
            BlockPos screenPos = this.getPos();
            int height = ((MetaTileEntityCentralMonitor) controller).height;
            return CentralMonitorHelper.computeScreenY(
                    controller.getFrontFacing(), controller.getUpwardsFacing(), height,
                    ctrlPos.getX(), ctrlPos.getY(), ctrlPos.getZ(),
                    screenPos.getX(), screenPos.getY(), screenPos.getZ());
        }
        return -1;
    }

    public boolean isActive() {
        coverTMP = mode == CoverDigitalInterface.MODE.PROXY ? null : getCoverFromPosSide(coverPos);
        if (coverTMP != null && !coverTMP.isProxy()) coverTMP = null;
        return coverTMP != null || plugin != null;
    }

    public void pluginDirty() {
        if (plugin != null && installed == inventory.getStackInSlot(0) && !installed.isEmpty()) {
            plugin.writeToNBT(installed.getOrCreateSubCompound("monitor_plugin"));
            markDirty();
        }
    }

    public long getPluginGeneration() {
        return pluginGeneration;
    }

    private void replacePlugin(ItemStack stack, @Nullable MonitorPluginBaseBehavior type,
                               @Nullable NBTTagCompound config) {
        if (plugin != null) plugin.onMonitorValid(null, false);
        installed = stack;
        installedType = type;
        clientPluginConfig = null;
        pluginGeneration++;
        plugin = type == null ? null : type.createPlugin();
        if (plugin != null) {
            plugin.readFromNBT(config != null ? config : stack.getOrCreateSubCompound("monitor_plugin"));
            plugin.onMonitorValid(this, true);
            updateProxyPlugin();
        }
    }

    public void syncClientPlugin(ItemStack stack, @Nullable NBTTagCompound config) {
        World world = getWorld();
        if (world != null && !world.isRemote) return;
        MonitorPluginBaseBehavior type = stack.isEmpty() ? null : MonitorPluginBaseBehavior.getBehavior(stack);
        if (type == null) {
            if (plugin != null || installed != ItemStack.EMPTY) replacePlugin(ItemStack.EMPTY, null, null);
            return;
        }

        NBTTagCompound effective = config != null ? config : stack.getSubCompound("monitor_plugin");
        if (effective == null) effective = new NBTTagCompound();
        if (plugin != null && installedType == type) {
            installed = stack;
            // Sparse item tags can omit defaults that writeToNBT fills in.
            if (config == null && effective.equals(clientPluginConfig)) return;
            NBTTagCompound current = new NBTTagCompound();
            plugin.writeToNBT(current);
            if (!current.equals(effective)) plugin.readFromNBT(effective);
        } else {
            replacePlugin(stack, type, effective);
        }
        clientPluginConfig = effective.copy();
    }

    public void refreshPlugin() {
        if (getWorld() == null || getWorld().isRemote) return;
        ItemStack stack = inventory.getStackInSlot(0);
        MonitorPluginBaseBehavior type = MonitorPluginBaseBehavior.getBehavior(stack);
        if (installed == stack && installedType == type) return;
        writeCustomData(GregtechDataCodes.UPDATE_PLUGIN_ITEM, buf -> buf.writeItemStack(stack));
        replacePlugin(stack, type, null);
        markDirty();
    }

    @Override
    public void update() {
        super.update();
        refreshPlugin();
        if (plugin != null && getController() != null) plugin.update();
    }

    private void releasePluginResources() {
        if (plugin != null && getWorld() != null && getWorld().isRemote) plugin.releaseClientResources();
    }

    @Override
    public void invalidate() {
        releasePluginResources();
        super.invalidate();
    }

    @Override
    public void onUnload() {
        releasePluginResources();
        super.onUnload();
    }

    @SideOnly(Side.CLIENT)
    public void renderScreen(float partialTicks, RayTraceResult rayTraceResult) {
        MonitorScreenRenderer.render(this, partialTicks, rayTraceResult, false);
    }

    @Override
    public void writeInitialSyncData(PacketBuffer buf) {
        super.writeInitialSyncData(buf);
        writeSync(buf);
        buf.writeItemStack(this.inventory.getStackInSlot(0));
        if (plugin != null) {
            plugin.writeInitialSyncData(buf);
        }
    }

    @Override
    public void receiveInitialSyncData(PacketBuffer buf) {
        super.receiveInitialSyncData(buf);
        readSync(buf);
        try {
            ItemStack itemStack = buf.readItemStack();
            inventory.setStackInSlot(0, itemStack);
            syncClientPlugin(itemStack, null);
            if (plugin != null) plugin.receiveInitialSyncData(buf);
        } catch (IOException e) {
            GTLog.logger.error("Could not initialize Monitor Screen from InitialSyncData buffer", e);
        }
    }

    @Override
    public void receiveCustomData(int dataId, PacketBuffer buf) {
        super.receiveCustomData(dataId, buf);
        if (dataId == GregtechDataCodes.UPDATE_ALL) {
            readSync(buf);
        } else if (dataId == GregtechDataCodes.UPDATE_PLUGIN_DATA) { // plugin
            if (plugin != null) {
                int id = buf.readVarInt();
                if (id == GregtechDataCodes.UPDATE_PLUGIN_CONFIG) clientPluginConfig = null;
                plugin.readPluginData(id, buf);
            }
        } else if (dataId == GregtechDataCodes.UPDATE_PLUGIN_ITEM) {
            try {
                ItemStack itemStack = buf.readItemStack();
                inventory.setStackInSlot(0, itemStack);
                syncClientPlugin(itemStack, null);
            } catch (IOException e) {
                GTLog.logger.error("Could not initialize Monitor Screen from CustomData buffer", e);
            }
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound data) {
        if (this.coverPos != null) {
            data.setTag("coverPos", NBTUtil.createPosTag(this.coverPos.getPos()));
            data.setByte("coverSide", (byte) this.coverPos.getFacing().getIndex());
        }
        data.setByte("mode", (byte) this.mode.ordinal());
        data.setFloat("scale", this.scale);
        data.setInteger("color", this.frameColor);
        data.setInteger("slot", this.slot);
        data.setTag("Inventory", this.inventory.serializeNBT());
        return super.writeToNBT(data);
    }

    @Override
    public void readFromNBT(NBTTagCompound data) {
        super.readFromNBT(data);
        this.frameColor = data.hasKey("color") ? data.getInteger("color") : 0XFF00Ff00;
        this.scale = CentralMonitorHelper.sanitizeConfigScale(
                data.hasKey("scale") ? data.getFloat("scale") : 1.0f, 1.0f);
        this.slot = CentralMonitorHelper.sanitizeConfigSlot(
                data.hasKey("slot") ? data.getInteger("slot") : 0, 0);
        byte rawMode = data.hasKey("mode") ? data.getByte("mode") : 0;
        int modeOrdinal = CentralMonitorHelper.clampModeOrdinal(rawMode, CoverDigitalInterface.MODE.VALUES.length);
        if (modeOrdinal != rawMode) {
            GTLog.logger.error("Invalid monitor screen mode ordinal {} in NBT at position {}", rawMode, getPos());
        }
        this.mode = CoverDigitalInterface.MODE.VALUES[modeOrdinal];
        this.inventory.deserializeNBT(data.getCompoundTag("Inventory"));
        if (data.hasKey("coverPos") && data.hasKey("coverSide")) {
            BlockPos pos = NBTUtil.getPosFromTag(data.getCompoundTag("coverPos"));
            EnumFacing side = EnumFacing.byIndex(data.getByte("coverSide"));
            this.coverPos = new FacingPos(pos, side);
        } else {
            this.coverPos = null;
        }
        ItemStack stack = inventory.getStackInSlot(0);
        replacePlugin(stack, MonitorPluginBaseBehavior.getBehavior(stack), null);
    }

    @Override
    protected void initializeInventory() {
        super.initializeInventory();
        this.inventory = new GTItemStackHandler(this) {

            @Override
            public int getSlotLimit(int slot) {
                return 1;
            }

            @Override
            public boolean isItemValid(int slot, @NotNull ItemStack stack) {
                MonitorPluginBaseBehavior behavior = MonitorPluginBaseBehavior.getBehavior(stack);
                return behavior != null;
            }

            @Override
            public void setStackInSlot(int slot, @NotNull ItemStack stack) {
                validateSlotIndex(slot);
                stacks.set(slot, stack);
                onContentsChanged(slot);
            }

            @Override
            public void onContentsChanged(int slot) {
                World world = getWorld();
                if (world != null && world.isRemote) return;
                super.onContentsChanged(slot);
                refreshPlugin();
            }
        };
        this.itemInventory = this.inventory;
    }

    @Override
    public boolean shouldRenderOverlay() {
        MultiblockControllerBase controller = this.getController();
        return controller instanceof MetaTileEntityCentralMonitor && controller.isActive();
    }

    @Override
    public boolean canPlaceCoverOnSide(@NotNull EnumFacing side) {
        return this.getController() != null && this.getController().getFrontFacing() != side;
    }

    @Override
    public void onRemoval() {
        super.onRemoval();
        if (!this.getWorld().isRemote) {
            this.setMode(null, this.mode);
        }
    }

    @Override
    public <T> T getCapability(Capability<T> capability, EnumFacing side) {
        if (capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY ||
                capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
            Cover cover = getCoverFromPosSide(this.coverPos);
            if (cover != null) {
                return cover.getCoverableView().getCapability(capability, cover.getAttachedSide());
            }
        }
        return null;
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity metaTileEntityHolder) {
        return new MetaTileEntityMonitorScreen(this.metaTileEntityId);
    }

    @Override
    public boolean usesMui2() {
        return true;
    }

    public boolean isMonitorPowered() {
        return getController() instanceof MetaTileEntityCentralMonitor monitor && monitor.isActive();
    }

    @Override
    public boolean hasMachineUI() {
        return super.hasMachineUI() && isMonitorPowered();
    }

    public boolean canEditScreen(EntityPlayer player) {
        return isValid() && peekActiveController() instanceof MetaTileEntityCentralMonitor monitor &&
                monitor.isActive() && monitor.canReachMonitor(player) && getHolderFromPos(getPos()) == getHolder() &&
                canBeModifiedBy(player) && getWorld().isBlockModifiable(player, getPos()) &&
                player.canPlayerEdit(getPos(), monitor.getFrontFacing(), player.getHeldItemMainhand());
    }

    @Override
    public ModularPanel buildUI(PosGuiData guiData, PanelSyncManager syncManager, UISettings settings) {
        return MonitorScreenPanel.build(this, syncManager, settings);
    }

    @Override
    public void attachTabs(@NotNull ModularPanel panel, @NotNull PosGuiData guiData,
                           @NotNull PanelSyncManager syncManager) {}

    @Override
    public void initSidePanel(@NotNull PosGuiData guiData, @NotNull PanelSyncManager syncManager,
                              @NotNull ModularPanel mainPanel) {}

    // adaptive click, supports scaling. x and y is the pos of the origin screen (scale = 1). this func must be called
    // when screen is active.
    public boolean onClickLogic(EntityPlayer playerIn, EnumHand hand, EnumFacing facing, boolean isRight, double x,
                                double y) {
        if (this.plugin != null) {
            boolean flag = this.plugin.onClickLogic(playerIn, hand, facing, isRight, x, y);
            if (flag) return true;
        }
        if (this.getWorld().isRemote) return true;
        CoverDigitalInterface cover = getCoverFromPosSide(this.coverPos);
        if (isRight) {
            if (cover != null && cover.isProxy() && this.mode != CoverDigitalInterface.MODE.PROXY) {
                if (playerIn.isSneaking() && playerIn.getHeldItemMainhand().isEmpty() && this.plugin == null) {
                    int slotDelta = CentralMonitorHelper.resolveSneakSlotDelta(x, y);
                    if (slotDelta != 0) {
                        this.setConfig(this.slot + slotDelta, this.scale, this.frameColor);
                        return true;
                    }
                }
                if (cover.modeRightClick(playerIn, hand, this.mode, this.slot) == EnumActionResult.PASS) {
                    if (!playerIn.isSneaking() && this.openGUIOnRightClick()) {
                        TileEntity te = cover.getCoveredTE();
                        if (te != null) {
                            BlockPos pos = te.getPos();
                            IBlockState state = te.getWorld().getBlockState(pos);
                            state.getBlock().onBlockActivated(cover.getWorld(), pos, state, playerIn, hand,
                                    cover.getCoveredFacing(), 0.5f, 0.5f, 0.5f);
                        }
                        return true;
                    } else {
                        return false;
                    }
                }
                return true;
            }
        } else {
            if (cover != null && cover.isProxy() && this.mode != CoverDigitalInterface.MODE.PROXY) {
                return cover.modeLeftClick(playerIn, this.mode, this.slot);
            }
        }
        return false;
    }

    private boolean handleHitResultWithScale(EntityPlayer playerIn, EnumHand hand, EnumFacing facing, boolean isRight,
                                             CuboidRayTraceResult rayTraceResult) {
        boolean flag = false;
        if (rayTraceResult != null && rayTraceResult.typeOfHit == RayTraceResult.Type.BLOCK &&
                this.getController() != null) {
            double[] pos = handleRayTraceResult(rayTraceResult);
            MetaTileEntityMonitorScreen[][] screens = ((MetaTileEntityCentralMonitor) this.getController()).screens;
            int mX = this.getX(), mY = this.getY();
            if (screens == null || screens.length == 0 || mX < 0 || mY < 0) {
                return false;
            }
            int width = screens.length;
            int maxHeight = screens[0] != null ? screens[0].length : 0;
            if (!CentralMonitorHelper.isScreenCoordInBounds(mX, mY, width, maxHeight)) {
                return false;
            }
            int max = Math.max(mX, mY);
            for (int i = 0; i <= max && mX - i >= 0; i++) {
                int col = mX - i;
                MetaTileEntityMonitorScreen[] column = screens[col];
                if (column == null) continue;
                for (int j = 0; j <= max && mY - j >= 0; j++) {
                    int row = mY - j;
                    if (!CentralMonitorHelper.isScreenCoordInBounds(col, row, width, column.length)) {
                        continue;
                    }
                    MetaTileEntityMonitorScreen screen = column[row];
                    if (screen != null && screen.isActive()) {
                        double xR = CentralMonitorHelper.computeScaledHitX(pos[0], i, screen.scale);
                        double yR = CentralMonitorHelper.computeScaledHitY(pos[1], j, screen.scale);
                        if (CentralMonitorHelper.isWithinNormalizedBounds(xR, yR))
                            if (screen.onClickLogic(playerIn, hand, facing, isRight, xR, yR)) {
                                flag = true;
                            }
                    }
                }
            }
        }
        return flag;
    }

    @Nullable
    public double[] traceMonitorHit(EntityPlayerMP player) {
        if (player.world != getWorld()) return null;
        Vec3d eye = player.getPositionEyes(1);
        double reach = Math.min(player.getEntityAttribute(EntityPlayer.REACH_DISTANCE).getAttributeValue(),
                ServerPacketTargetHelper.monitorReach(scale));
        Vec3d end = eye.add(player.getLook(1).scale(reach));
        BlockPos min = new BlockPos(Math.min(eye.x, end.x), Math.min(eye.y, end.y), Math.min(eye.z, end.z));
        BlockPos max = new BlockPos(Math.max(eye.x, end.x), Math.max(eye.y, end.y), Math.max(eye.z, end.z));
        if (!player.world.isAreaLoaded(min, max)) return null;
        return checkLookingAt(player.world.rayTraceBlocks(eye, end, false, false, false));
    }

    @Nullable
    public double[] checkLookingAt(@Nullable RayTraceResult rayTraceResult) {
        if (this.getWorld() != null) {
            MultiblockControllerBase controller = this.getController();
            if (rayTraceResult != null && rayTraceResult.typeOfHit == RayTraceResult.Type.BLOCK && controller != null &&
                    rayTraceResult.sideHit == controller.getFrontFacing()) {
                int i, j;
                TileEntity tileEntity = getLoadedTile(rayTraceResult.getBlockPos());
                if (tileEntity instanceof IGregTechTileEntity &&
                        ((IGregTechTileEntity) tileEntity).getMetaTileEntity() instanceof MetaTileEntityMonitorScreen screenHit) {
                    if (controller == screenHit.getController()) {
                        i = ((MetaTileEntityMonitorScreen) ((IGregTechTileEntity) tileEntity).getMetaTileEntity())
                                .getX() - this.getX();
                        j = ((MetaTileEntityMonitorScreen) ((IGregTechTileEntity) tileEntity).getMetaTileEntity())
                                .getY() - this.getY();
                        double[] pos = handleRayTraceResult(rayTraceResult);
                        if ((i >= 0 && j >= 0)) {
                            pos[0] = CentralMonitorHelper.computeScaledHitX(pos[0], i, this.scale);
                            pos[1] = CentralMonitorHelper.computeScaledHitY(pos[1], j, this.scale);
                            if (CentralMonitorHelper.isWithinNormalizedBounds(pos[0], pos[1]))
                                return new double[] { pos[0], pos[1] };
                        }
                    }
                }
            }
        }
        return null;
    }

    @Override
    public boolean onRightClick(EntityPlayer playerIn, EnumHand hand, EnumFacing facing,
                                CuboidRayTraceResult hitResult) {
        if (!(!playerIn.isSneaking() && ToolHelper.isTool(playerIn.getHeldItem(hand), ToolClasses.SCREWDRIVER)) &&
                !MetaTileEntities.MONITOR_SCREEN.getStackForm().isItemEqual(playerIn.getHeldItem(hand))) {
            if (playerIn.world.getTotalWorldTime() - lastClickTime < 2 &&
                    playerIn.getPersistentID().equals(lastClickUUID)) {
                return true;
            }
            lastClickTime = playerIn.world.getTotalWorldTime();
            lastClickUUID = playerIn.getPersistentID();

            MultiblockControllerBase controller = this.getController();
            if (controller instanceof MetaTileEntityCentralMonitor &&
                    controller.isActive() && controller.getFrontFacing() == facing) {
                return handleHitResultWithScale(playerIn, hand, facing, true, hitResult);
            }
        }
        if (!playerIn.world.isRemote && !playerIn.isSneaking() && !canEditScreen(playerIn)) return false;
        return super.onRightClick(playerIn, hand, facing, hitResult);
    }

    @Override
    public boolean onScrewdriverClick(EntityPlayer playerIn, EnumHand hand, EnumFacing facing,
                                      CuboidRayTraceResult hitResult) {
        return !playerIn.isSneaking() && (playerIn.world.isRemote || canEditScreen(playerIn)) &&
                tryOpenMachineUI(playerIn);
    }

    @Override
    public void onLeftClick(EntityPlayer playerIn, EnumFacing facing, CuboidRayTraceResult hitResult) {
        if (playerIn.world.getTotalWorldTime() - lastClickTime < 2 &&
                playerIn.getPersistentID().equals(lastClickUUID)) {
            return;
        }
        lastClickTime = playerIn.world.getTotalWorldTime();
        lastClickUUID = playerIn.getPersistentID();
        MultiblockControllerBase controller = this.getController();
        if (controller != null && controller.isActive() && controller.getFrontFacing() == facing) {
            handleHitResultWithScale(playerIn, null, facing, false, hitResult);
        }
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, @Nullable World player, List<String> tooltip, boolean advanced) {
        super.addInformation(stack, player, tooltip, advanced);
        tooltip.add(LocalizationUtils.format("gregtech.multiblock.monitor_screen.tooltip.1"));
        tooltip.add(LocalizationUtils.format("gregtech.multiblock.monitor_screen.tooltip.2"));
        tooltip.add(LocalizationUtils.format("gregtech.multiblock.monitor_screen.tooltip.3"));
    }

    @Override
    @SideOnly(Side.CLIENT)
    @SuppressWarnings("rawtypes")
    public Pair getParticleTexture() {
        return Pair.of(null, -1);
    }

    @Override
    public boolean showToolUsages() {
        return false;
    }

    @Override
    public boolean hasFrontFacing() {
        return false;
    }
}
