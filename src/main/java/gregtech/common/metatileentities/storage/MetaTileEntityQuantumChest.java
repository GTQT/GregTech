package gregtech.common.metatileentities.storage;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.ISlotModifiableHandler;
import gregtech.api.cover.CoverRayTracer;
import gregtech.api.items.itemhandlers.GTItemStackHandler;
import gregtech.api.metatileentity.IFastRenderMetaTileEntity;
import gregtech.api.metatileentity.ITieredMetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntityUIFactory;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.util.GTTransferUtils;
import gregtech.api.util.GTUtility;
import gregtech.api.util.NetworkUtil;
import gregtech.api.util.TextFormattingUtil;
import gregtech.client.renderer.texture.Textures;
import gregtech.client.renderer.texture.custom.QuantumStorageRenderer;
import gregtech.common.mui.widget.FakeItemSlot;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.Constants.NBT;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;

import codechicken.lib.raytracer.CuboidRayTraceResult;
import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.ColourMultiplier;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.SyncHandler;
import com.google.common.primitives.Ints;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.List;

import static gregtech.api.capability.GregtechDataCodes.LOCK_FILL;
import static gregtech.api.capability.GregtechDataCodes.UPDATE_ITEM;
import static gregtech.api.capability.GregtechDataCodes.UPDATE_ITEM_COUNT;

public class MetaTileEntityQuantumChest extends MetaTileEntityQuantumStorage<IItemHandler>
        implements ITieredMetaTileEntity, IFastRenderMetaTileEntity {

    private static final String NBT_ITEMSTACK = "ItemStack";
    private static final String NBT_PARTIALSTACK = "PartialStack";
    private static final String NBT_ITEMCOUNT = "ItemAmount";
    protected final long maxStoredItems;
    private final int tier;
    /** The ItemStack that the Quantum Chest is storing */
    protected ItemStack virtualItemStack = ItemStack.EMPTY;
    protected long itemsStoredInside = 0L;
    protected IItemHandler outputItemInventory;
    protected ItemStack previousStack;
    protected ItemStack lockedStack = ItemStack.EMPTY;
    protected long previousStackSize;
    protected boolean voiding;
    private QuantumWorkbenchInventory.Chest combinedInventory;
    private PendingChange pendingChange;
    private int coolDown = 0;

    public MetaTileEntityQuantumChest(ResourceLocation metaTileEntityId, int tier, long maxStoredItems) {
        super(metaTileEntityId);
        this.tier = tier;
        this.maxStoredItems = maxStoredItems;
    }

    protected static boolean areItemStackIdentical(ItemStack first, ItemStack second) {
        return ItemStack.areItemsEqual(first, second) &&
                ItemStack.areItemStackTagsEqual(first, second);
    }

    boolean matchesLock(ItemStack stack) {
        return !locked || areItemStackIdentical(lockedStack, stack);
    }

    boolean acceptsExport(ItemStack stack) {
        return matchesLock(stack) && (itemsStoredInside == 0 || virtualItemStack.isEmpty() ||
                areItemStackIdentical(virtualItemStack, stack));
    }

    public long getMaxStoredItems() {
        return maxStoredItems;
    }

    public IItemHandler getOutputItemInventory() {
        return outputItemInventory;
    }

    public long getPreviousStackSize() {
        return previousStackSize;
    }

    public int getCoolDown() {
        return coolDown;
    }

    @Override
    public int getTier() {
        return tier;
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
        return new MetaTileEntityQuantumChest(metaTileEntityId, tier, maxStoredItems);
    }

    @Override
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {
        Textures.QUANTUM_STORAGE_RENDERER.renderMachine(renderState, translation,
                ArrayUtils.add(pipeline,
                        new ColourMultiplier(GTUtility.convertRGBtoOpaqueRGBA_CL(getPaintingColorForRendering()))),
                this);
        Textures.QUANTUM_CHEST_OVERLAY.renderSided(EnumFacing.UP, renderState, translation, pipeline);
        var outputFacing = getOutputFacing();
        if (outputFacing != null) {
            Textures.PIPE_OUT_OVERLAY.renderSided(outputFacing, renderState, translation, pipeline);
            if (isAutoOutputItems()) {
                Textures.ITEM_OUTPUT_OVERLAY.renderSided(outputFacing, renderState, translation, pipeline);
            }
        }
        renderIndicatorOverlay(renderState, translation, pipeline);
    }

    @Override
    public void renderMetaTileEntity(double x, double y, double z, float partialTicks) {
        QuantumStorageRenderer.renderChestStack(x, y, z, this, virtualItemStack, itemsStoredInside, partialTicks);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Pair<TextureAtlasSprite, Integer> getParticleTexture() {
        return Pair.of(Textures.VOLTAGE_CASINGS[tier].getParticleSprite(), getPaintingColorForRendering());
    }

    public void refreshCoolDown() {
        this.coolDown = 5;
    }

    @Override
    public void update() {
        super.update();
        EnumFacing currentOutputFacing = getOutputFacing();
        if (!getWorld().isRemote && isQuantumOnline()) {
            if (this.coolDown > 0) {
                this.coolDown--;
            }
            if (shouldTransferImport()) {
                if (!importItems.getStackInSlot(0).isEmpty()) {
                    // Fill the physical slot before the virtual slot can void any matching excess.
                    GTTransferUtils.moveInventoryItems(importItems, exportItems);
                    GTTransferUtils.moveInventoryItems(importItems, itemInventory);
                }
            }
            if (shouldTransferExport()) {
                ItemStack outputStack = exportItems.getStackInSlot(0);
                int maxStackSize = virtualItemStack.getMaxStackSize();
                if (outputStack.isEmpty() || (areItemStackIdentical(virtualItemStack, outputStack) &&
                        outputStack.getCount() < maxStackSize)) {
                    GTTransferUtils.moveInventoryItems(itemInventory, exportItems);

                    markDirty();
                }
            }

            if (isAutoOutputItems()) {
                pushItemsIntoNearbyHandlers(currentOutputFacing);
            }

            if (previousStack == null || !areItemStackIdentical(previousStack, virtualItemStack)) {
                writeCustomData(UPDATE_ITEM, buf -> {
                    virtualItemStack.setCount(1);
                    NetworkUtil.writeItemStack(buf, this.virtualItemStack);
                });
                previousStack = virtualItemStack;
            }
            if (previousStackSize != itemsStoredInside) {
                writeCustomData(UPDATE_ITEM_COUNT, buf -> buf.writeLong(itemsStoredInside));
                previousStackSize = itemsStoredInside;
            }
        }
    }

    @Override
    public void addInformation(ItemStack stack, @Nullable World player, @NotNull List<String> tooltip,
                               boolean advanced) {
        super.addInformation(stack, player, tooltip, advanced);
        tooltip.add(I18n.format("gregtech.universal.tooltip.item_storage_total", maxStoredItems));

        long count = getStoredItemCountFromNBT(stack);
        int exportCount = getExportItemCountFromNBT(stack);
        String translationKey = getExportItemNameFromNBT(stack);

        if (translationKey != null) {
            tooltip.add(I18n.format("gregtech.universal.tooltip.item_stored",
                    I18n.format(translationKey), count, exportCount));
        }
    }

    /**
     * 从物品栈的NBT数据中获取存储的物品数量
     *
     * @param stack 包含量子箱数据的物品栈
     * @return 存储的物品总数，如果无数据则返回0
     */
    public long getStoredItemCountFromNBT(ItemStack stack) {
        NBTTagCompound compound = stack.getTagCompound();
        if (compound != null && compound.hasKey(NBT_ITEMSTACK)) {
            return compound.getLong(NBT_ITEMCOUNT);
        }
        return 0L;
    }

    /**
     * 从物品栈的NBT数据中获取导出槽位的物品数量
     *
     * @param stack 包含量子箱数据的物品栈
     * @return 导出槽位中的物品数量，如果无数据则返回0
     */
    public int getExportItemCountFromNBT(ItemStack stack) {
        NBTTagCompound compound = stack.getTagCompound();
        if (compound != null && compound.hasKey(NBT_PARTIALSTACK)) {
            ItemStack tempStack = new ItemStack(compound.getCompoundTag(NBT_PARTIALSTACK));
            return tempStack.getCount();
        }
        return 0;
    }

    /**
     * 从物品栈的NBT数据中获取导出槽位物品的显示名称
     *
     * @param stack 包含量子箱数据的物品栈
     * @return 导出物品的显示名称，如果无数据则返回null
     */
    @Nullable
    public String getExportItemNameFromNBT(ItemStack stack) {
        NBTTagCompound compound = stack.getTagCompound();
        if (compound != null && compound.hasKey(NBT_PARTIALSTACK)) {
            ItemStack tempStack = new ItemStack(compound.getCompoundTag(NBT_PARTIALSTACK));
            return tempStack.getDisplayName();
        }
        return null;
    }

    @Override
    public void addToolUsages(ItemStack stack, @Nullable World world, List<String> tooltip, boolean advanced) {
        tooltip.add(I18n.format("gregtech.tool_action.screwdriver.auto_output_covers"));
        tooltip.add(I18n.format("gregtech.tool_action.wrench.set_facing"));
        super.addToolUsages(stack, world, tooltip, advanced);
    }

    @Override
    protected void initializeInventory() {
        super.initializeInventory();
        this.itemInventory = new QuantumChestItemHandler();
        this.combinedInventory = new QuantumWorkbenchInventory.Chest(this, exportItems, itemInventory);
        this.outputItemInventory = new QuantumWorkbenchInventory.Output(this, combinedInventory);
    }

    // Only the workbench's final replay is provisional. A rollback restores local state, never inserts
    // through an output face. Keep the long count, including quantities hidden by Forge's int-sized view.
    final class PendingChange {

        private final ItemStack export = exportItems.getStackInSlot(0).copy();
        private final ItemStack virtual = virtualItemStack;
        private final long stored = itemsStoredInside;
        boolean applying;

        void finish(boolean commit) {
            if (pendingChange != this) throw new IllegalStateException("Inactive quantum chest transaction");
            pendingChange = null;
            if (!commit) {
                ((GuardedChestStackHandler) exportItems).setStoredUnchecked(0, export);
                virtualItemStack = virtual;
                itemsStoredInside = stored;
                return;
            }
            boolean changed = stored != itemsStoredInside || !ItemStack.areItemStacksEqual(virtual, virtualItemStack);
            if (changed) ((QuantumChestItemHandler) itemInventory).updateClient();
            if (changed || !ItemStack.areItemStacksEqual(export, exportItems.getStackInSlot(0))) markDirty();
        }
    }

    @Nullable
    PendingChange beginChange() {
        if (pendingChange != null || !isQuantumOnline()) return null;
        return pendingChange = new PendingChange();
    }

    private boolean canWriteInventory() {
        return isQuantumOnline() && (pendingChange == null || pendingChange.applying);
    }

    protected boolean shouldTransferImport() {
        return importItems.getSlots() > 0 && maxStoredItems > 0 && (itemsStoredInside < maxStoredItems || isVoiding());
    }

    protected boolean shouldTransferExport() {
        return this.exportItems.getSlots() > 0 && itemsStoredInside > 0 && !virtualItemStack.isEmpty();
    }

    @Override
    protected IItemHandlerModifiable createImportItemHandler() {
        return new GuardedChestStackHandler() {

            @NotNull
            @Override
            public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                if (!isQuantumOnline() || !isItemValid(slot, stack)) return stack;
                return ItemHandlerHelper.insertItem(getCombinedInventory(), stack, simulate);
            }

            @Override
            public boolean isItemValid(int slot, @NotNull ItemStack stack) {
                if (!isQuantumOnline()) return false;
                NBTTagCompound compound = stack.getTagCompound();
                ItemStack outStack = getExportItems().getStackInSlot(0);
                boolean outStackMatch = outStack.isEmpty() || areItemStackIdentical(stack, outStack);
                if (compound == null) return true;
                return outStackMatch && !(compound.hasKey(NBT_ITEMSTACK, NBT.TAG_COMPOUND) ||
                        compound.hasKey("Fluid", NBT.TAG_COMPOUND));
            }
        };
    }

    @Override
    protected IItemHandlerModifiable createExportItemHandler() {
        return new GuardedChestStackHandler();
    }

    private class GuardedChestStackHandler extends GTItemStackHandler implements ISlotModifiableHandler {

        GuardedChestStackHandler() {
            super(MetaTileEntityQuantumChest.this, 1);
        }

        ItemStack extractStoredUnchecked(int slot, int amount, boolean simulate) {
            return super.extractItem(slot, amount, simulate);
        }

        void setStoredUnchecked(int slot, @NotNull ItemStack stack) {
            validateSlotIndex(slot);
            this.stacks.set(slot, stack);
        }

        @Override public @NotNull ItemStack getStackInSlot(int slot) { return isQuantumOnline() ? super.getStackInSlot(slot) : ItemStack.EMPTY; }
        @Override public void setStackInSlot(int slot, @NotNull ItemStack stack) { if (canWriteInventory()) super.setStackInSlot(slot, stack); }
        @Override
        public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return canWriteInventory() && acceptsExport(stack) ? super.insertItem(slot, stack, simulate) : stack;
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            // Route permissions are independent of occupancy. A transaction may have emptied the other slot.
            return isSlotModifiable(slot) && matchesLock(stack);
        }

        // Raw validity checks permission only. Auto-transfer must still simulate insertItem against live stock.
        @Override
        public int checkEmptiedSlotValidity(int slot, @NotNull ItemStack stack) {
            if (!isSlotModifiable(slot)) return 0;
            if (this != exportItems) return -1;
            return acceptsExport(stack) ? 1 : 0;
        }

        @Override public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) { return canWriteInventory() ? super.extractItem(slot, amount, simulate) : ItemStack.EMPTY; }
        @Override public void onContentsChanged(int slot) { if (pendingChange == null) super.onContentsChanged(slot); }
        @Override public boolean isSlotModifiable(int slot) { return slot == 0 && canWriteInventory(); }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound data) {
        NBTTagCompound tagCompound = super.writeToNBT(data);
        if (!isQuantumOnline()) {
            if (importItems instanceof GTItemStackHandler handler) {
                tagCompound.setTag("ImportInventory", handler.serializeNBT().getTagList("Items", NBT.TAG_COMPOUND));
            }
            if (exportItems instanceof GTItemStackHandler handler) {
                tagCompound.setTag("ExportInventory", handler.serializeNBT().getTagList("Items", NBT.TAG_COMPOUND));
            }
        }
        if (!virtualItemStack.isEmpty() && itemsStoredInside > 0L) {
            tagCompound.setTag(NBT_ITEMSTACK, virtualItemStack.writeToNBT(new NBTTagCompound()));
            tagCompound.setLong(NBT_ITEMCOUNT, itemsStoredInside);
        }
        if (locked && !lockedStack.isEmpty())
            data.setTag("LockedStack", lockedStack.serializeNBT());
        return tagCompound;
    }

    @Override
    public void readFromNBT(NBTTagCompound data) {
        super.readFromNBT(data);
        if (data.hasKey("ItemStack", NBT.TAG_COMPOUND)) {
            this.virtualItemStack = new ItemStack(data.getCompoundTag("ItemStack"));
            if (!virtualItemStack.isEmpty()) {
                this.itemsStoredInside = data.getLong(NBT_ITEMCOUNT);
            }
        }
        this.lockedStack = locked ? new ItemStack(data.getCompoundTag("LockedStack")) : ItemStack.EMPTY;
        // Older saves may lack a lock type when stock is only in a physical slot.
        if (locked && lockedStack.isEmpty()) lockedStack = storedItemForLock();
    }

    @Override
    public void initFromItemStackData(NBTTagCompound itemStack) {
        super.initFromItemStackData(itemStack);
        if (itemStack.hasKey(NBT_ITEMSTACK, NBT.TAG_COMPOUND)) {
            this.virtualItemStack = new ItemStack(itemStack.getCompoundTag(NBT_ITEMSTACK));
            if (!this.virtualItemStack.isEmpty()) {
                this.itemsStoredInside = itemStack.getLong(NBT_ITEMCOUNT);
            }
        }
        if (itemStack.hasKey(NBT_PARTIALSTACK, NBT.TAG_COMPOUND)) {
            exportItems.setStackInSlot(0, new ItemStack(itemStack.getCompoundTag(NBT_PARTIALSTACK)));
        }

        if (itemStack.getBoolean(IS_VOIDING)) {
            setVoiding(true);
        }
    }

    @Override
    public void writeItemStackData(NBTTagCompound itemStack) {
        super.writeItemStackData(itemStack);
        if (!this.virtualItemStack.isEmpty()) {
            itemStack.setTag(NBT_ITEMSTACK, this.virtualItemStack.writeToNBT(new NBTTagCompound()));
            itemStack.setLong(NBT_ITEMCOUNT, itemsStoredInside);
        }
        ItemStack partialStack = exportItems instanceof GuardedChestStackHandler guarded ?
                guarded.extractStoredUnchecked(0, 64, false) :
                exportItems.extractItem(0, 64, false);
        if (!partialStack.isEmpty()) {
            itemStack.setTag(NBT_PARTIALSTACK, partialStack.writeToNBT(new NBTTagCompound()));
        }

        if (isVoiding()) {
            itemStack.setBoolean(IS_VOIDING, true);
        }

        this.virtualItemStack = ItemStack.EMPTY;
        this.itemsStoredInside = 0;
        if (exportItems instanceof GuardedChestStackHandler guarded) {
            guarded.setStoredUnchecked(0, ItemStack.EMPTY);
        } else {
            exportItems.setStackInSlot(0, ItemStack.EMPTY);
        }
    }

    @Override
    protected void createWidgets(ModularPanel mainPanel, PanelSyncManager syncManager) {
        mainPanel.child(createQuantumDisplay("gregtech.machine.quantum_chest.items_stored",
                        () -> virtualItemStack.getDisplayName(),
                        textWidget -> !virtualItemStack.isEmpty(),
                        () -> TextFormattingUtil.formatNumbers(itemsStoredInside)))
                .child(new FakeItemSlot(true)
                        .showTooltip(true)
                        .showAmount(false)
                        .background(IDrawable.NONE)
                        .slot(itemInventory, 0)
                        // TODO: lock from ghost item .receiveItemFromClient(this::setLocked)
                        .pos(148, 41));
    }

    @Override
    public boolean onWrenchClick(EntityPlayer playerIn, EnumHand hand, EnumFacing facing,
                                 CuboidRayTraceResult hitResult) {
        if (!playerIn.isSneaking()) {
            if (getOutputFacing() == facing || getFrontFacing() == facing) {
                return false;
            }
            if (!getWorld().isRemote) {
                setOutputFacing(facing);
            }
            return true;
        }
        return super.onWrenchClick(playerIn, hand, facing, hitResult);
    }

    @Override
    public void writeInitialSyncData(@NotNull PacketBuffer buf) {
        super.writeInitialSyncData(buf);
        this.virtualItemStack.setCount(1);
        NetworkUtil.writeItemStack(buf, virtualItemStack);
        NetworkUtil.writeItemStack(buf, lockedStack);
        buf.writeLong(itemsStoredInside);
    }

    @Override
    public void receiveInitialSyncData(@NotNull PacketBuffer buf) {
        super.receiveInitialSyncData(buf);
        this.virtualItemStack = NetworkUtil.readItemStack(buf);
        this.lockedStack = NetworkUtil.readItemStack(buf);
        this.itemsStoredInside = buf.readLong();
    }

    @Override
    public boolean isValidFrontFacing(EnumFacing facing) {
        // use direct outputFacing field instead of getter method because otherwise
        // it will just return SOUTH for null output facing
        return super.isValidFrontFacing(facing) && facing != outputFacing;
    }

    @Override
    public void receiveCustomData(int dataId, @NotNull PacketBuffer buf) {
        if (dataId == LOCK_FILL) {
            // Each custom update has its own buffer. Older chests sent just the flag.
            this.locked = buf.readBoolean();
            this.lockedStack = ItemStack.EMPTY;
            if (locked) lockedStack = buf.isReadable() ? NetworkUtil.readItemStack(buf) : storedItemForLock();
            return;
        }
        super.receiveCustomData(dataId, buf);
        if (dataId == UPDATE_ITEM) {
            this.virtualItemStack = NetworkUtil.readItemStack(buf);
        } else if (dataId == UPDATE_ITEM_COUNT) {
            this.itemsStoredInside = buf.readLong();
        }
    }

    @Override
    public <T> T getCapability(Capability<T> capability, EnumFacing side) {
        if (capability == GregtechTileCapabilities.CAPABILITY_ACTIVE_OUTPUT_SIDE) {
            if (side == getOutputFacing()) {
                return GregtechTileCapabilities.CAPABILITY_ACTIVE_OUTPUT_SIDE.cast(this);
            }
            return null;
        } else if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
            if (!isQuantumOnline()) return null;

            // for TOP
            if (side == null) return CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(combinedInventory);

            // try fix being able to insert through output hole when input on output is disabled
            IItemHandler itemHandler = (side == getOutputFacing() && !isAllowInputFromOutputSideItems()) ?
                    outputItemInventory : combinedInventory;
            if (itemHandler.getSlots() > 0) {
                return CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(itemHandler);
            }
            return null;
        }
        return super.getCapability(capability, side);
    }

    public IItemHandler getCombinedInventory() {
        return this.combinedInventory;
    }

    @Override
    public void setFrontFacing(EnumFacing frontFacing) {
        super.setFrontFacing(frontFacing);
        if (this.outputFacing == null) {
            // set initial output facing as opposite to front
            setOutputFacing(frontFacing.getOpposite());
        }
    }

    @Override
    protected void setLocked(boolean locked) {
        if (this.locked == locked) return;
        updateLock(locked, locked ? storedItemForLock() : ItemStack.EMPTY);
    }

    protected void setLocked(ItemStack stack) {
        boolean lock = !stack.isEmpty();
        if (this.locked == lock && (!lock || areItemStackIdentical(lockedStack, stack))) return;
        updateLock(lock, lock ? ItemHandlerHelper.copyStackWithSize(stack, 1) : ItemStack.EMPTY);
    }

    private void updateLock(boolean locked, ItemStack sample) {
        this.locked = locked;
        this.lockedStack = sample;
        if (getWorld() != null && !getWorld().isRemote) {
            markDirty();
            // Trackers may never see the physical slots. Send the flag and sample together, even for an empty lock.
            writeCustomData(LOCK_FILL, buf -> {
                buf.writeBoolean(locked);
                if (locked) NetworkUtil.writeItemStack(buf, sample);
            });
        }
    }

    private ItemStack storedItemForLock() {
        if (!virtualItemStack.isEmpty()) return virtualItemStack.copy();
        ItemStack output = lockSample(exportItems);
        return output.isEmpty() ? lockSample(importItems) : output;
    }

    private static ItemStack lockSample(IItemHandler handler) {
        // Loading a disconnected chest must also preserve the type without exposing its contents.
        if (handler instanceof GuardedChestStackHandler guarded) {
            return guarded.extractStoredUnchecked(0, 1, true).copy();
        }
        return handler.getStackInSlot(0).copy();
    }

    @Override
    public void clearMachineInventory(@NotNull List<@NotNull ItemStack> itemBuffer) {
        clearInventory(itemBuffer, importItems);
    }

    @Override
    public boolean onScrewdriverClick(EntityPlayer playerIn, EnumHand hand, EnumFacing facing,
                                      CuboidRayTraceResult hitResult) {
        EnumFacing hitFacing = CoverRayTracer.determineGridSideHit(hitResult);
        if (facing == getOutputFacing() || (hitFacing == getOutputFacing() && playerIn.isSneaking())) {
            if (!getWorld().isRemote) {
                if (isAllowInputFromOutputSideItems()) {
                    setAllowInputFromOutputSide(false);
                    playerIn.sendStatusMessage(
                            new TextComponentTranslation("gregtech.machine.basic.input_from_output_side.disallow"),
                            true);
                } else {
                    setAllowInputFromOutputSide(true);
                    playerIn.sendStatusMessage(
                            new TextComponentTranslation("gregtech.machine.basic.input_from_output_side.allow"), true);
                }
            }
            return true;
        }
        return super.onScrewdriverClick(playerIn, hand, facing, hitResult);
    }

    @Override
    public Type getType() {
        return Type.ITEM;
    }

    @Override
    public IItemHandler getTypeValue() {
        return this.combinedInventory;
    }

    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        return new AxisAlignedBB(getPos());
    }

    @Override
    public boolean onRightClick(EntityPlayer playerIn, EnumHand hand, EnumFacing facing,
                                CuboidRayTraceResult hitResult) {
        if (facing == this.getFrontFacing() && getCoverAtSide(facing) == null) {
            if (playerIn.isSneaking() && openGUIOnRightClick()) {
                if (getWorld() != null && !getWorld().isRemote) {
                    MetaTileEntityUIFactory.INSTANCE.openUI(getHolder(), (EntityPlayerMP) playerIn);
                }
                return true;
            }

            IItemHandler qChestInv = this.getCombinedInventory();
            // 如果没有连续点击：放入手持物品
            // 如果连续点击：放入所有与抽屉内容物相同的物品
            if (getCoolDown() > 0) {
                ItemStack candidate = qChestInv.extractItem(0, 1, true);
                if (!candidate.isEmpty()) {
                    refreshCoolDown();
                    // 全部转移就是转移玩家背包
                    var playerInv = new PlayerMainInvWrapper(playerIn.inventory);
                    GTTransferUtils.moveInventoryItems(playerInv, qChestInv);
                    markDirty();
                }
            } else {
                ItemStack sourceStack = playerIn.getHeldItem(hand);
                if (!sourceStack.isEmpty()) {
                    ItemStack candidate = qChestInv.insertItem(1, sourceStack, true);
                    if (sourceStack.getCount() != candidate.getCount()) {
                        refreshCoolDown();
                        ItemStack remining = qChestInv.insertItem(1, sourceStack, false);
                        sourceStack.setCount(remining.getCount());
                        markDirty();
                    }
                }
            }
            return true;
        }

        return super.onRightClick(playerIn, hand, facing, hitResult);
    }

    @Override
    public void onLeftClick(EntityPlayer player, EnumFacing facing, CuboidRayTraceResult hitResult) {
        if (facing == this.getFrontFacing() && getCoverAtSide(facing) == null) {
            ItemStack candidate = getOutputItemInventory().extractItem(0, 1, true);
            // 没有按住shift: 取出超级箱的一个物品
            // 按住shift: 取出超级箱一组(最大)物品
            if (!candidate.isEmpty()) {
                refreshCoolDown();
                ItemStack stack = getOutputItemInventory().extractItem(0,
                        player.isSneaking() ? candidate.getMaxStackSize() : 1, false);
                giveItemToPlayer(player, stack, player.inventory.currentItem,
                        getPos().offset(getFrontFacing()));
                markDirty();
            }
        }

        super.onLeftClick(player, facing, hitResult);
    }

    /**
     * Gives an ItemStack to the player, preferring the given slot, and drops any remainder
     * at the specified position with a pickup sound.
     */
    private static void giveItemToPlayer(EntityPlayer player, @NotNull ItemStack stack, int preferredSlot,
                                         BlockPos dropPos) {
        if (stack.isEmpty()) return;
        stack.setAnimationsToGo(5);

        var inventory = new PlayerMainInvWrapper(player.inventory);
        var world = player.world;

        var remainder = stack;

        // Insert into preferred slot first
        if (preferredSlot >= 0 && preferredSlot < inventory.getSlots()) {
            remainder = inventory.insertItem(preferredSlot, stack, false);
        }

        // Then distribute across the inventory
        if (!remainder.isEmpty()) {
            remainder = ItemHandlerHelper.insertItemStacked(inventory, remainder, false);
        }

        double x = dropPos.getX() + 0.5, y = dropPos.getY() + 0.5, z = dropPos.getZ() + 0.5;

        // Play pickup sound if something was picked up
        if (remainder.isEmpty() || remainder.getCount() != stack.getCount()) {
            world.playSound(null, x, y, z,
                    SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.2F,
                    ((world.rand.nextFloat() - world.rand.nextFloat()) * 0.7F + 1.0F) * 2.0F);
        }

        // Drop remaining items at the chest's front face
        if (!remainder.isEmpty()) {
            var entityItem = new EntityItem(world, x, y, z, remainder);
            entityItem.setPickupDelay(40);
            entityItem.motionX = 0;
            entityItem.motionY = 0;
            entityItem.motionZ = 0;
            world.spawnEntity(entityItem);
        }
    }

    @Override
    public boolean needsSneakToRotate() {
        return true;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public int getLightOpacity() {
        return 0;
    }

    protected class QuantumChestItemHandler extends SyncHandler implements IItemHandler, ISlotModifiableHandler {

        @Override
        public boolean isSlotModifiable(int slot) {
            return false;
        }

        @Override
        public boolean isSlotInsertReversible(int slot) {
            return slot == 0 && isQuantumOnline() && !MetaTileEntityQuantumChest.this.isVoiding();
        }

        @Override
        public int getSlots() {
            return 1;
        }

        @NotNull
        @Override
        public ItemStack getStackInSlot(int slot) {
            if (!isQuantumOnline()) {
                return ItemStack.EMPTY;
            }
            ItemStack itemStack = MetaTileEntityQuantumChest.this.virtualItemStack;
            long itemsStored = MetaTileEntityQuantumChest.this.itemsStoredInside;

            if (itemStack.isEmpty() || itemsStored == 0L) {
                return ItemStack.EMPTY;
            }

            return GTUtility.copy(Ints.saturatedCast(itemsStored), itemStack);
        }

        @Override
        public int getSlotLimit(int slot) {
            return Ints.saturatedCast(MetaTileEntityQuantumChest.this.maxStoredItems);
        }

        @NotNull
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (!canWriteInventory()) {
                return ItemStack.EMPTY;
            }
            int extractedAmount = (int) Math.min(amount, itemsStoredInside);
            if (virtualItemStack.isEmpty() || extractedAmount <= 0) {
                return ItemStack.EMPTY;
            }

            ItemStack extractedStack = virtualItemStack.copy();
            extractedStack.setCount(extractedAmount);

            if (!simulate) {
                MetaTileEntityQuantumChest.this.itemsStoredInside -= extractedAmount;
                if (itemsStoredInside == 0L) {
                    MetaTileEntityQuantumChest.this.virtualItemStack = ItemStack.EMPTY;
                }
                onInventoryChanged();
            }
            return extractedStack;
        }

        @NotNull
        @Override
        public ItemStack insertItem(int slot, @NotNull ItemStack insertedStack, boolean simulate) {
            if (!canWriteInventory()) {
                return insertedStack;
            }
            if (insertedStack.isEmpty()) {
                return ItemStack.EMPTY;
            }

            if (!matchesLock(insertedStack))
                return insertedStack;

            // If there is a virtualized stack and the stack to insert does not match it, do not insert anything
            if (itemsStoredInside > 0L &&
                    !virtualItemStack.isEmpty() &&
                    !areItemStackIdentical(virtualItemStack, insertedStack)) {
                return insertedStack;
            }

            ItemStack exportItems = getExportItems().getStackInSlot(0);

            // if there is an item in the export slot and the inserted stack does not match, do not insert
            if (!exportItems.isEmpty() && !areItemStackIdentical(exportItems, insertedStack)) {
                return insertedStack;
            }

            ItemStack remainingStack = insertedStack.copy();

            // Virtualize the items
            long amountLeftInChest = maxStoredItems - itemsStoredInside;
            int maxPotentialVirtualizedAmount = insertedStack.getCount();

            int actualVirtualizedAmount = (int) Math.min(maxPotentialVirtualizedAmount, amountLeftInChest);

            // if there are any items left over, shrink it by the amount virtualized,
            // which should always be between 0 and the amount left in chest
            remainingStack.shrink(actualVirtualizedAmount);

            if (!simulate) {
                if (actualVirtualizedAmount > 0) {
                    if (virtualItemStack.isEmpty()) {
                        ItemStack virtualStack = insertedStack.copy();

                        // set the virtual stack to 1, since it's mostly for display
                        virtualStack.setCount(1);
                        MetaTileEntityQuantumChest.this.virtualItemStack = virtualStack;
                        MetaTileEntityQuantumChest.this.itemsStoredInside = actualVirtualizedAmount;
                    } else {
                        MetaTileEntityQuantumChest.this.itemsStoredInside += actualVirtualizedAmount;
                    }
                    onInventoryChanged();
                }
            }

            // A workbench commit must see any shortfall, including space lost after simulation.
            if (pendingChange == null && isVoiding() && remainingStack.getCount() > 0) {
                return ItemStack.EMPTY;
            } else {
                return remainingStack;
            }
        }

        private void onInventoryChanged() {
            if (pendingChange != null) return;
            updateClient();
            if (getWorld() != null && !getWorld().isRemote) markDirty();
        }

        protected void updateClient() {
            if (isValid() && !getSyncManager().isClient()) {
                syncToClient(1, buffer -> {
                    buffer.writeLong(itemsStoredInside);
                    buffer.writeItemStack(virtualItemStack);
                });
            }
        }

        @Override
        public void readOnClient(int id, PacketBuffer buf) throws IOException {
            if (id == 1) {
                itemsStoredInside = buf.readLong();
                virtualItemStack = buf.readItemStack();
            }
        }

        @Override
        public void readOnServer(int id, PacketBuffer buf) throws IOException {}
    }
}
