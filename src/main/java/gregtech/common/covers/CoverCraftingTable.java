package gregtech.common.covers;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.cover.CoverBase;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverHolder;
import gregtech.api.cover.CoverWithUI;
import gregtech.api.cover.CoverableView;
import gregtech.client.renderer.texture.Textures;
import gregtech.common.inventory.handlers.SingleItemStackHandler;
import gregtech.common.inventory.handlers.ToolItemStackHandler;
import gregtech.common.metatileentities.storage.QuantumWorkbenchInventory;
import gregtech.common.metatileentities.workbench.CraftingRecipeLogic;
import gregtech.common.metatileentities.workbench.CraftingRecipeMemory;
import gregtech.common.metatileentities.workbench.IWorkbenchHolder;
import gregtech.common.mui.widget.workbench.WorkbenchUI;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.items.ItemStackHandler;

import codechicken.lib.raytracer.CuboidRayTraceResult;
import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Cuboid6;
import codechicken.lib.vec.Matrix4;
import com.cleanroommc.modularui.factory.SidedPosGuiData;
import com.cleanroommc.modularui.network.NetworkUtils;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.google.common.base.Preconditions;
import org.jetbrains.annotations.NotNull;

import java.util.Arrays;
import java.util.Collections;

/**
 * 工作台覆盖板：直接安装在机器 / 管道侧面，右键即可打开与工作台机器完全一致的合成站界面。
 * <p>
 * 界面由 {@link WorkbenchUI} 构建，与 {@link gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench}
 * 共用同一套逻辑，因此 3x3 合成、库存取料、工具槽、内部库存、配方记忆与合成链功能都与工作台机器保持一致。
 */
public class CoverCraftingTable extends CoverBase
                                 implements CoverWithUI, ITickable, IWorkbenchHolder {

    /** BFS 库存扫描的最大搜索方块数量 */
    private static final int MAX_SCAN_RANGE = 24;
    /** BFS 库存扫描定期执行间隔（tick），用于检测远处库存变化 */
    private static final int SCAN_INTERVAL = 20;

    private final ItemStackHandler craftingGrid = new SingleItemStackHandler(9);
    private final ItemStackHandler internalInventory = new ItemStackHandler(18);
    private final ItemStackHandler toolInventory = new ToolItemStackHandler(9);
    private final CraftingRecipeMemory recipeMemory = new CraftingRecipeMemory(
            CraftingRecipeMemory.TEMP_RECIPE_SLOTS + CraftingRecipeMemory.LOCKED_RECIPE_SLOTS, this.craftingGrid);
    /** 周围可访问的库存，客户端为占位实现（槽位数由服务端同步） */
    private ItemHandlerList connectedInventory = new ItemHandlerList(Collections.emptyList());
    private ItemHandlerList combinedInventory;
    /** 标记缓存的 connectedInventory/combinedInventory 是否需要重建 */
    private boolean inventoryCacheDirty = true;
    private CraftingRecipeLogic recipeLogic = null;
    /** One-shot server warmup to move lazy UI init cost out of first right-click. */
    private boolean uiWarmupDone = false;
    private int itemsCrafted = 0;
    private int connectedSizeEpoch = 0;
    private int activeClientViewports = 0;

    public CoverCraftingTable(@NotNull CoverDefinition definition, @NotNull CoverableView coverableView,
                              @NotNull EnumFacing attachedSide) {
        super(definition, coverableView, attachedSide);
        rebuildInventoryList();
    }

    @Override
    public boolean canAttach(@NotNull CoverableView coverable, @NotNull EnumFacing side) {
        return true;
    }

    @Override
    public boolean allowsCopyPasteTool() {
        // 复制/粘贴会连同合成网格与内部库存一起复制，禁止以免刷物品
        return false;
    }

    @Override
    public void renderCover(@NotNull CCRenderState renderState, @NotNull Matrix4 translation,
                            IVertexOperation[] pipeline, @NotNull Cuboid6 plateBox, @NotNull BlockRenderLayer layer) {
        Textures.CRAFTING.renderSided(getAttachedSide(), plateBox, renderState, pipeline, translation);
    }

    @Override
    public void onRemoval() {
        this.activeClientViewports = 0;
        dropInventoryContents(craftingGrid);
        dropInventoryContents(internalInventory);
        dropInventoryContents(toolInventory);
    }

    @Override
    public @NotNull EnumActionResult onRightClick(@NotNull EntityPlayer player, @NotNull EnumHand hand,
                                                  @NotNull CuboidRayTraceResult hitResult) {
        if (!getWorld().isRemote) {
            openUI((EntityPlayerMP) player);
        }
        return EnumActionResult.SUCCESS;
    }

    @Override
    public @NotNull EnumActionResult onScrewdriverClick(@NotNull EntityPlayer player, @NotNull EnumHand hand,
                                                        @NotNull CuboidRayTraceResult hitResult) {
        if (!getWorld().isRemote) {
            openUI((EntityPlayerMP) player);
        }
        return EnumActionResult.SUCCESS;
    }

    @Override
    public void update() {
        if (getWorld().isRemote) return;

        if (!uiWarmupDone) {
            // Warm up expensive lazy state once on server tick to reduce first-open UI latency.
            getAvailableHandlers();
            initializeRecipeLogic(false);
            uiWarmupDone = true;
        }

        // 定期重扫描，使用坐标哈希错开执行时机
        long time = getWorld().getTotalWorldTime();
        if (time % SCAN_INTERVAL == IWorkbenchHolder.scanTickOffset(getPos().hashCode(), SCAN_INTERVAL) ||
                QuantumWorkbenchInventory.needsRescan(connectedInventory)) {
            refreshConnectedInventoryAndSync();
        }
    }

    private void refreshConnectedInventoryAndSync() {
        int oldSlots = connectedInventory.getSlots();
        rebuildInventoryCache();
        int newSlots = connectedInventory.getSlots();
        if (newSlots != oldSlots) {
            this.connectedSizeEpoch++;
            writeCustomData(GregtechDataCodes.UPDATE_CLIENT_HANDLER, buf -> buf.writeVarInt(newSlots));
        }
    }

    @Override
    public ModularPanel buildUI(SidedPosGuiData guiData, PanelSyncManager guiSyncManager, UISettings settings) {
        return WorkbenchUI.build(this, guiSyncManager, settings);
    }

    // ==================== IWorkbenchHolder ====================

    @Override
    public @NotNull CraftingRecipeLogic getCraftingRecipeLogic() {
        initializeRecipeLogic(true);
        return this.recipeLogic;
    }

    @Override
    public CraftingRecipeMemory getRecipeMemory() {
        return recipeMemory;
    }

    @Override
    public ItemStackHandler getCraftingGrid() {
        return craftingGrid;
    }

    @Override
    public ItemStackHandler getInternalInventory() {
        return internalInventory;
    }

    @Override
    public ItemStackHandler getToolInventory() {
        return toolInventory;
    }

    @Override
    public ItemHandlerList getConnectedInventory() {
        return connectedInventory;
    }

    @Override
    public ItemHandlerList getAvailableHandlers() {
        if (!getWorld().isRemote && inventoryCacheDirty) {
            rebuildInventoryCache();
        } else if (QuantumWorkbenchInventory.needsRescan(connectedInventory)) {
            refreshConnectedInventoryAndSync();
        }
        return this.combinedInventory;
    }

    @Override
    public void refreshInventoryCache() {
        this.inventoryCacheDirty = true;
        getAvailableHandlers();
    }

    @Override
    public boolean refreshConnectedInventoryForClick() {
        World world = getWorld();
        BlockPos pos = getPos();
        if (world == null || world.isRemote || pos == null || !world.isBlockLoaded(pos)) {
            return false;
        }
        TileEntity tile = world.getTileEntity(pos);
        if (tile == null || tile.isInvalid()) {
            return false;
        }
        CoverHolder current = tile.getCapability(GregtechTileCapabilities.CAPABILITY_COVER_HOLDER, getAttachedSide());
        if (current == null || current.getCoverAtSide(getAttachedSide()) != this) {
            return false;
        }
        refreshConnectedInventoryAndSync();
        return true;
    }

    @Override
    public int getConnectedInventorySizeEpoch() {
        return this.connectedSizeEpoch;
    }

    @Override
    public void beginClientViewportSync() {
        this.activeClientViewports++;
    }

    @Override
    public void endClientViewportSync() {
        this.activeClientViewports = Math.max(0, this.activeClientViewports - 1);
    }

    @Override
    public int getItemsCrafted() {
        return this.itemsCrafted;
    }

    @Override
    public void setItemsCrafted(int itemsCrafted) {
        this.itemsCrafted = itemsCrafted;
    }

    @Override
    public ItemStack getWorkbenchIcon() {
        return getPickItem();
    }

    @Override
    public String getWorkbenchPanelName() {
        return getDefinition().getResourceLocation().getPath();
    }

    @Override
    public String getWorkbenchTitleKey() {
        return "metaitem.cover.crafting.name";
    }

    // ==================== logic / inventory ====================

    private void initializeRecipeLogic(boolean syncClientHandlerSize) {
        Preconditions.checkState(getWorld() != null, "getCraftingRecipeLogic called too early");
        if (this.recipeLogic == null) {
            this.recipeLogic = new CraftingRecipeLogic(getWorld(), getAvailableHandlers(), getCraftingGrid());
            this.recipeLogic.setRecipeMemory(this.recipeMemory);
            if (syncClientHandlerSize && !getWorld().isRemote) {
                writeCustomData(GregtechDataCodes.UPDATE_CLIENT_HANDLER,
                        buf -> buf.writeVarInt(this.connectedInventory.getSlots()));
            }
        }
    }

    /** 用当前的三个库存重建合并库存列表 */
    private void rebuildInventoryList() {
        this.combinedInventory = new ItemHandlerList(Arrays.asList(
                this.internalInventory,
                this.toolInventory,
                this.connectedInventory));
    }

    /** 重建库存缓存（BFS + ItemHandlerList 构造），仅在结构变化时调用。 */
    private void rebuildInventoryCache() {
        this.inventoryCacheDirty = false;
        World world = getWorld();
        if (world.isRemote) {
            // 客户端只使用服务端同步过来的槽位数
            rebuildInventoryList();
            return;
        }

        this.connectedInventory = IWorkbenchHolder.scanConnectedInventories(world, getPos(), MAX_SCAN_RANGE);
        rebuildInventoryList();
        this.recipeLogicUpdateInventory();
    }

    private void recipeLogicUpdateInventory() {
        if (this.recipeLogic != null) {
            this.recipeLogic.updateInventory(this.combinedInventory);
        }
    }

    @Override
    public void resizeClientConnectedInventory(int slotCount) {
        int normalized = Math.max(0, slotCount);
        if (this.connectedInventory != null
                && this.connectedInventory.getSlots() == normalized
                && this.combinedInventory != null) {
            return;
        }
        this.connectedInventory = new ItemHandlerList(Collections.singletonList(new ItemStackHandler(normalized)));
        rebuildInventoryList();
        recipeLogicUpdateInventory();
    }

    /** 读取服务端同步过来的周围库存槽位数 */
    private void readHandler(PacketBuffer buf) {
        int slotCount = buf.readVarInt();
        if (this.activeClientViewports > 0) {
            return;
        }
        resizeClientConnectedInventory(slotCount);
    }

    // ==================== sync ====================

    @Override
    public void writeInitialSyncData(@NotNull PacketBuffer buf) {
        super.writeInitialSyncData(buf);
        buf.writeInt(this.itemsCrafted);
        for (int i = 0; i < craftingGrid.getSlots(); i++) {
            NetworkUtils.writeItemStack(buf, craftingGrid.getStackInSlot(i));
        }
        this.recipeMemory.writeInitialSyncData(buf);
        // 使用已缓存的 connectedInventory，避免重复 BFS
        getAvailableHandlers();
        buf.writeVarInt(this.connectedInventory.getSlots());
    }

    @Override
    public void readInitialSyncData(@NotNull PacketBuffer buf) {
        super.readInitialSyncData(buf);
        this.itemsCrafted = buf.readInt();
        for (int i = 0; i < craftingGrid.getSlots(); i++) {
            craftingGrid.setStackInSlot(i, NetworkUtils.readItemStack(buf));
        }
        this.recipeMemory.receiveInitialSyncData(buf);
        readHandler(buf);
    }

    @Override
    public void readCustomData(int discriminator, @NotNull PacketBuffer buf) {
        super.readCustomData(discriminator, buf);
        if (discriminator == GregtechDataCodes.UPDATE_CLIENT_HANDLER) {
            readHandler(buf);
        }
    }

    // ==================== nbt ====================

    @Override
    public void writeToNBT(@NotNull NBTTagCompound tagCompound) {
        super.writeToNBT(tagCompound);
        tagCompound.setTag("CraftingGridInventory", craftingGrid.serializeNBT());
        tagCompound.setTag("ToolInventory", toolInventory.serializeNBT());
        tagCompound.setTag("InternalInventory", internalInventory.serializeNBT());
        tagCompound.setInteger("ItemsCrafted", itemsCrafted);
        tagCompound.setTag("RecipeMemory", recipeMemory.serializeNBT());
    }

    @Override
    public void readFromNBT(@NotNull NBTTagCompound tagCompound) {
        super.readFromNBT(tagCompound);
        this.craftingGrid.deserializeNBT(tagCompound.getCompoundTag("CraftingGridInventory"));
        this.toolInventory.deserializeNBT(tagCompound.getCompoundTag("ToolInventory"));
        this.internalInventory.deserializeNBT(tagCompound.getCompoundTag("InternalInventory"));
        this.itemsCrafted = tagCompound.getInteger("ItemsCrafted");
        this.recipeMemory.deserializeNBT(tagCompound.getCompoundTag("RecipeMemory"));
        this.uiWarmupDone = false;
        this.inventoryCacheDirty = true;
    }
}
