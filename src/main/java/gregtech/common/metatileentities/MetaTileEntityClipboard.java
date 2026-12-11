package gregtech.common.metatileentities;

import gregtech.api.gui.ModularUI;
import gregtech.api.gui.Widget;
import gregtech.api.gui.impl.FakeModularGui;
import gregtech.api.items.gui.PlayerInventoryHolder;
import gregtech.api.items.itemhandlers.InaccessibleItemStackHandler;
import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.items.metaitem.stats.IItemBehaviour;
import gregtech.api.items.toolitem.ToolClasses;
import gregtech.api.metatileentity.IFastRenderMetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntityUIFactory;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.util.GTLog;
import gregtech.api.util.GregFakePlayer;
import gregtech.client.renderer.texture.custom.ClipboardRenderer;
import gregtech.common.gui.impl.FakeModularUIContainerClipboard;
import gregtech.common.items.behaviors.ClipboardBehavior;

import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import codechicken.lib.raytracer.CuboidRayTraceResult;
import codechicken.lib.raytracer.IndexedCuboid6;
import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import codechicken.lib.vec.Vector3;
import io.netty.handler.codec.DecoderException;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import static codechicken.lib.raytracer.RayTracer.*;
import static gregtech.api.capability.GregtechDataCodes.*;
import static gregtech.client.renderer.texture.Textures.CLIPBOARD_RENDERER;
import static gregtech.common.items.MetaItems.CLIPBOARD;

public class MetaTileEntityClipboard extends MetaTileEntity implements IFastRenderMetaTileEntity {

    public static final float scale = 1;
    private static final AxisAlignedBB CLIPBOARD_AABB_NORTH = new AxisAlignedBB(2.75 / 16.0, 0, 0, 13.25 / 16.0,
            16 / 16.0, 0.4 / 16.0);
    private static final AxisAlignedBB CLIPBOARD_AABB_SOUTH = new AxisAlignedBB(13.25 / 16.0, 0, 16 / 16.0, 2.75 / 16.0,
            16 / 16.0, 15.6 / 16.0);
    private static final AxisAlignedBB CLIPBOARD_AABB_WEST = new AxisAlignedBB(0, 0, 13.25 / 16.0, 0.4 / 16.0,
            16 / 16.0, 2.75 / 16.0);
    private static final AxisAlignedBB CLIPBOARD_AABB_EAST = new AxisAlignedBB(16 / 16.0, 0, 2.75 / 16.0, 15.6 / 16.0,
            16 / 16.0, 13.25 / 16.0);
    private static final AxisAlignedBB PAGE_AABB_NORTH = new AxisAlignedBB(3 / 16.0, 0.25 / 16.0, 0.25 / 16.0,
            13 / 16.0, 14.25 / 16.0, 0.3 / 16.0);
    private static final AxisAlignedBB PAGE_AABB_SOUTH = new AxisAlignedBB(13 / 16.0, 0.25 / 16.0, 15.75 / 16.0,
            3 / 16.0, 14.25 / 16.0, 15.7 / 16.0);
    private static final AxisAlignedBB PAGE_AABB_WEST = new AxisAlignedBB(0.25 / 16.0, 0.25 / 16.0, 13 / 16.0,
            0.3 / 16.0, 14.25 / 16.0, 3 / 16.0);
    private static final AxisAlignedBB PAGE_AABB_EAST = new AxisAlignedBB(15.75 / 16.0, 0.25 / 16.0, 3 / 16.0,
            15.7 / 16.0, 14.25 / 16.0, 13 / 16.0);
    private static final NBTBase NO_CLIPBOARD_SIG = new NBTTagInt(0);
    @SideOnly(Side.CLIENT)
    public FakeModularGui guiCache;
    public FakeModularUIContainerClipboard guiContainerCache;
    private boolean didSetFacing = false;
    private @Nullable NBTTagCompound lastSyncedClipboardNBT;

    public MetaTileEntityClipboard(ResourceLocation metaTileEntityId) {
        super(metaTileEntityId);
    }

    private static double[] handleRayTraceResult(CuboidRayTraceResult rayTraceResult, EnumFacing spin) {
        double x, y;
        double dX = rayTraceResult.sideHit.getAxis() == EnumFacing.Axis.X ?
                rayTraceResult.hitVec.z - rayTraceResult.getBlockPos().getZ() :
                rayTraceResult.hitVec.x - rayTraceResult.getBlockPos().getX();
        double dY = rayTraceResult.sideHit.getAxis() == EnumFacing.Axis.Y ?
                rayTraceResult.hitVec.z - rayTraceResult.getBlockPos().getZ() :
                rayTraceResult.hitVec.y - rayTraceResult.getBlockPos().getY();
        if (spin == EnumFacing.NORTH) {
            x = 1 - dX;
        } else if (spin == EnumFacing.SOUTH) {
            x = dX;
        } else if (spin == EnumFacing.EAST) {
            x = 1 - dX;
            if (rayTraceResult.sideHit.getXOffset() < 0 || rayTraceResult.sideHit.getZOffset() > 0) {
                x = 1 - x;
            }
        } else {
            x = 1 - dX;
            if (rayTraceResult.sideHit.getXOffset() < 0 || rayTraceResult.sideHit.getZOffset() > 0) {
                x = 1 - x;
            }
        }

        y = 1 - dY; // Since y values are quite weird here

        // Scale these to be 0 - 1
        x -= 3.0 / 16;
        y -= 1.75 / 16;
        x /= 14.0 / 16;
        y /= 14.0 / 16;

        return new double[] { x, y };
    }

    @Override
    public void update() {
        super.update();
        if (guiContainerCache == null) {
            createFakeGui();
            scheduleRenderUpdate();
        }
        if (getWorld() != null && !getWorld().isRemote) {
            syncClipboardIfNbtChanged();
        }
        if (getWorld().isRemote) updateClientGui();
        if (guiContainerCache != null)
            guiContainerCache.detectAndSendChanges();
    }

    @SideOnly(Side.CLIENT)
    private void updateClientGui() {
        if (guiCache != null) guiCache.updateScreen();
    }

    @SideOnly(Side.CLIENT)
    private void createClientGui(ModularUI ui, FakeModularUIContainerClipboard container) {
        guiCache = new FakeModularGui(ui, container);
    }

    @Override
    public int getLightOpacity() {
        return 0;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderMetaTileEntityFast(CCRenderState renderState, Matrix4 translation, float partialTicks) {
        ClipboardRenderer.renderBoard(renderState, translation.copy(), new IVertexOperation[] {}, getFrontFacing(),
                this, partialTicks);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderMetaTileEntity(double x, double y, double z, float partialTicks) {
        if (this.getClipboard() != null)
            ClipboardRenderer.renderGUI(x, y, z, this.getFrontFacing(), this, partialTicks);
    }

    public AxisAlignedBB getRenderBoundingBox() {
        return new AxisAlignedBB(getPos().add(-1, 0, -1), getPos().add(2, 2, 2));
    }

    @Override
    public <T> T getCapability(Capability<T> capability, EnumFacing side) {
        return null;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
        return new MetaTileEntityClipboard(metaTileEntityId);
    }

    @Override
    public ModularUI createUI(EntityPlayer entityPlayer) {
        if (getClipboard().isItemEqual(CLIPBOARD.getStackForm())) {
            List<IItemBehaviour> behaviours = ((MetaItem<?>) getClipboard().getItem()).getBehaviours(getClipboard());
            Optional<IItemBehaviour> clipboardBehaviour = behaviours.stream()
                    .filter((x) -> x instanceof ClipboardBehavior).findFirst();
            if (!clipboardBehaviour.isPresent())
                return null;
            if (clipboardBehaviour.get() instanceof ClipboardBehavior) {
                PlayerInventoryHolder holder = new PlayerInventoryHolder(new GregFakePlayer(entityPlayer.world),
                        EnumHand.MAIN_HAND); // We can't have this actually set the player's hand
                holder.setCustomValidityCheck(this::isValid).setCurrentItem(this.getClipboard());
                if (entityPlayer instanceof GregFakePlayer) { // This is how to tell if this is being called in-world or
                    // not
                    return ClipboardBehavior.createMTEUI(holder, entityPlayer);
                } else {
                    return ((ClipboardBehavior) clipboardBehaviour.get()).createUI(holder, entityPlayer);
                }
            }
        }
        return null;
    }

    public void createFakeGui() {
        // Basically just the original function from the PluginBehavior, but with a lot of now useless stuff stripped
        // out.
        try {
            GregFakePlayer fakePlayer = new GregFakePlayer(this.getWorld());
            fakePlayer.setHeldItem(EnumHand.MAIN_HAND, this.getClipboard());
            ModularUI ui = this.createUI(fakePlayer);

            ModularUI.Builder builder = new ModularUI.Builder(ui.backgroundPath, ui.getWidth(), ui.getHeight());
            builder.shouldColor(false);

            List<Widget> widgets = new ArrayList<>(ui.guiWidgets.values());

            for (Widget widget : widgets) {
                builder.widget(widget);
            }
            ui = builder.build(ui.holder, ui.entityPlayer);
            FakeModularUIContainerClipboard fakeModularUIContainer = new FakeModularUIContainerClipboard(ui, this);
            this.guiContainerCache = fakeModularUIContainer;
            if (getWorld() != null) {
                if (getWorld().isRemote) {
                    createClientGui(ui, fakeModularUIContainer);
                } else {
                    this.writeCustomData(CREATE_FAKE_UI);
                }
            }
        } catch (Exception e) {
            GTLog.logger.error(e);
        }
    }

    @Override
    protected void initializeInventory() {
        super.initializeInventory();
        this.itemInventory = new InaccessibleItemStackHandler(this);
    }

    public ItemStack getClipboard() {
        if (this.itemInventory.getStackInSlot(0) == ItemStack.EMPTY) {
            ((InaccessibleItemStackHandler) this.itemInventory).setStackInSlot(0, CLIPBOARD.getStackForm());
        }
        return this.itemInventory.getStackInSlot(0);
    }

    public void setClipboard(ItemStack stack) {
        ((InaccessibleItemStackHandler) this.itemInventory).setStackInSlot(0, stack.copy());
    }

    public void initializeClipboard(ItemStack stack) {
        ((InaccessibleItemStackHandler) this.itemInventory).setStackInSlot(0, stack.copy());
        this.lastSyncedClipboardNBT = copyNbt(stack.getTagCompound());
        writeCustomData(INIT_CLIPBOARD_NBT, buf -> {
            buf.writeCompoundTag(stack.getTagCompound());
        });
    }

    @Override
    public void getDrops(@NotNull List<@NotNull ItemStack> dropsList, @Nullable EntityPlayer harvester) {
        dropsList.clear();
        dropsList.add(this.getClipboard());
    }

    @Override
    public float getBlockHardness() {
        return 100;
    }

    @Override
    public int getHarvestLevel() {
        return 4;
    }

    @Override
    public boolean onRightClick(EntityPlayer playerIn, EnumHand hand, EnumFacing facing,
                                CuboidRayTraceResult hitResult) {
        if (!playerIn.isSneaking()) {
            if (getWorld() != null && !getWorld().isRemote) {
                MetaTileEntityUIFactory.INSTANCE.openUI(getHolder(), (EntityPlayerMP) playerIn);
            }
        } else {
            breakClipboard(playerIn);
        }
        return true;
    }

    @Override
    public boolean onWrenchClick(EntityPlayer playerIn, EnumHand hand, EnumFacing wrenchSide,
                                 CuboidRayTraceResult hitResult) {
        return false;
    }

    private void breakClipboard(@Nullable EntityPlayer player) {
        if (!getWorld().isRemote) {
            BlockPos pos = this.getPos(); // Saving this for later so it doesn't get mangled
            World world = this.getWorld(); // Same here

            List<ItemStack> drops = new ArrayList<>();
            getDrops(drops, player);

            Block.spawnAsEntity(getWorld(), pos, drops.get(0));
            this.dropAllCovers();
            this.onRemoval();

            world.setBlockState(pos, Blocks.AIR.getDefaultState(), 3);
        }
    }

    @Override
    public void onNeighborChanged() {
        if (!getWorld().isRemote && didSetFacing) {
            BlockPos pos = getPos().offset(getFrontFacing());
            IBlockState state = getWorld().getBlockState(pos);
            if (state.getBlock().isAir(state, getWorld(), pos) ||
                    !state.isSideSolid(getWorld(), pos, getFrontFacing())) {
                breakClipboard(null);
            }
        }
    }

    @Override
    public void setFrontFacing(EnumFacing frontFacing) {
        super.setFrontFacing(frontFacing);
        this.didSetFacing = true;
    }

    @Override
    public String getHarvestTool() {
        return ToolClasses.AXE;
    }

    @Override
    public void addCollisionBoundingBox(List<IndexedCuboid6> collisionList) {
        AxisAlignedBB aabb;
        switch (this.getFrontFacing()) {
            case SOUTH:
                aabb = CLIPBOARD_AABB_SOUTH;
                break;
            case WEST:
                aabb = CLIPBOARD_AABB_WEST;
                break;
            case EAST:
                aabb = CLIPBOARD_AABB_EAST;
                break;
            default:
                aabb = CLIPBOARD_AABB_NORTH;
        }
        collisionList.add(new IndexedCuboid6(null, aabb));
    }

    public IndexedCuboid6 getPageCuboid() {
        AxisAlignedBB aabb;
        switch (this.getFrontFacing()) {
            case SOUTH:
                aabb = PAGE_AABB_SOUTH;
                break;
            case WEST:
                aabb = PAGE_AABB_WEST;
                break;
            case EAST:
                aabb = PAGE_AABB_EAST;
                break;
            default:
                aabb = PAGE_AABB_NORTH;
        }
        return new IndexedCuboid6(null, aabb);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Pair<TextureAtlasSprite, Integer> getParticleTexture() {
        return Pair.of(CLIPBOARD_RENDERER.getParticleTexture(), 0xFFFFFF);
    }

    @Nullable
    public Pair<Double, Double> checkLookingAt(EntityPlayer player) {
        if (this.getWorld() != null && player != null) {
            Vec3d startVec = getStartVec(player);
            Vec3d endVec = getEndVec(player);
            CuboidRayTraceResult rayTraceResult = rayTrace(this.getPos(), new Vector3(startVec), new Vector3(endVec),
                    getPageCuboid());
            if (rayTraceResult != null && rayTraceResult.sideHit == this.getFrontFacing().getOpposite()) {
                TileEntity tileEntity = this.getWorld().getTileEntity(rayTraceResult.getBlockPos());
                if (tileEntity instanceof IGregTechTileEntity &&
                        ((IGregTechTileEntity) tileEntity).getMetaTileEntity() instanceof MetaTileEntityClipboard) {
                    double[] pos = handleRayTraceResult(rayTraceResult, this.getFrontFacing().getOpposite());
                    if (pos[0] >= 0 && pos[0] <= 1 && pos[1] >= 0 && pos[1] <= 1)
                        return Pair.of(pos[0], pos[1]);
                }
            }
        }
        return null;
    }

    @Override
    public boolean isValidFrontFacing(EnumFacing facing) {
        return false;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound data) {
        super.writeToNBT(data);
        if (this.getClipboard() != null && this.getClipboard().getTagCompound() != null)
            data.setTag("clipboardNBT", this.getClipboard().getTagCompound());
        else
            data.setTag("clipboardNBT", NO_CLIPBOARD_SIG);
        return data;
    }

    @Override
    public void readFromNBT(NBTTagCompound data) {
        super.readFromNBT(data);
        NBTBase clipboardNBT = data.getTag("clipboardNBT");
        if (clipboardNBT != NO_CLIPBOARD_SIG && clipboardNBT instanceof NBTTagCompound) {
            ItemStack clipboard = this.getClipboard();
            clipboard.setTagCompound((NBTTagCompound) clipboardNBT);
            this.setClipboard(clipboard);
            this.lastSyncedClipboardNBT = copyNbt(this.getClipboard().getTagCompound());
        }
    }

    public void setClipboardNBT(NBTTagCompound data) {
        applyClipboardNBT(this.getClipboard(), data);
        this.markDirty();
        syncClipboardNBTToWatchers();
    }

    public static void applyClipboardNBT(@NotNull ItemStack clipboard, @Nullable NBTTagCompound source) {
        NBTTagCompound sanitized = sanitizeClipboardNBT(source);
        NBTTagCompound target = clipboard.getTagCompound();
        if (target == null) {
            clipboard.setTagCompound(sanitized);
        } else {
            target.removeTag("PageIndex");
            target.removeTag("TotalPages");
            for (int i = 0; i < ClipboardBehavior.MAX_PAGES; i++) {
                target.removeTag("Page" + i);
            }
            target.merge(sanitized);
        }
    }

    public static boolean hasClipboardNbtChanged(@Nullable NBTTagCompound previous,
                                                 @Nullable NBTTagCompound current) {
        return !Objects.equals(previous, current);
    }

    public static @Nullable NBTTagCompound copyNbt(@Nullable NBTTagCompound tag) {
        return tag == null ? null : tag.copy();
    }

    private boolean syncClipboardIfNbtChanged() {
        NBTTagCompound current = this.getClipboard().getTagCompound();
        if (!hasClipboardNbtChanged(this.lastSyncedClipboardNBT, current)) {
            return false;
        }
        this.markDirty();
        syncClipboardNBTToWatchers();
        return true;
    }

    private void syncClipboardNBTToWatchers() {
        NBTTagCompound tag = this.getClipboard().getTagCompound();
        this.lastSyncedClipboardNBT = copyNbt(tag);
        if (this.getWorld() != null && !this.getWorld().isRemote) {
            this.writeCustomData(INIT_CLIPBOARD_NBT, buf -> buf.writeCompoundTag(tag));
        }
    }

    public static @NotNull NBTTagCompound sanitizeClipboardNBT(@Nullable NBTTagCompound source) {
        NBTTagCompound clean = new NBTTagCompound();
        if (source == null) {
            return clean;
        }
        int pageIndex = Math.max(0, Math.min(ClipboardBehavior.MAX_PAGES - 1, source.getInteger("PageIndex")));
        clean.setShort("PageIndex", (short) pageIndex);
        int totalPages = Math.max(0, Math.min(ClipboardBehavior.MAX_PAGES, source.getInteger("TotalPages")));
        clean.setShort("TotalPages", (short) totalPages);
        for (int i = 0; i < ClipboardBehavior.MAX_PAGES; i++) {
            String pageKey = "Page" + i;
            if (!source.hasKey(pageKey, Constants.NBT.TAG_COMPOUND)) {
                continue;
            }
            NBTTagCompound srcPage = source.getCompoundTag(pageKey);
            NBTTagCompound cleanPage = new NBTTagCompound();
            cleanPage.setShort("ButStat", srcPage.getShort("ButStat"));
            cleanPage.setString("Title", clampText(srcPage.getString("Title"), 25));
            for (int t = 0; t < 8; t++) {
                String taskKey = "Task" + t;
                cleanPage.setString(taskKey, clampText(srcPage.getString(taskKey), 23));
            }
            clean.setTag(pageKey, cleanPage);
        }
        return clean;
    }

    private static String clampText(String value, int maxLen) {
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }

    @Override
    public void writeInitialSyncData(PacketBuffer buf) {
        super.writeInitialSyncData(buf);
        if (this.getClipboard() != null && this.getClipboard().getTagCompound() != null)
            buf.writeCompoundTag(this.getClipboard().getTagCompound());
        else {
            buf.writeCompoundTag(new NBTTagCompound());
        }
    }

    @Override
    public void receiveInitialSyncData(PacketBuffer buf) {
        super.receiveInitialSyncData(buf);
        try {
            NBTTagCompound clipboardNBT = buf.readCompoundTag();
            if (clipboardNBT != null && !clipboardNBT.equals(new NBTTagCompound())) {
                ItemStack clipboard = this.getClipboard();
                clipboard.setTagCompound(clipboardNBT);
                this.setClipboard(clipboard);
            }
        } catch (Exception e) {
            GTLog.logger.error("Could not initialize Clipboard from InitialSyncData buffer", e);
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void receiveCustomData(int dataId, PacketBuffer buf) {
        super.receiveCustomData(dataId, buf);
        if (dataId >= UPDATE_UI) {
            int windowID = buf.readVarInt();
            int widgetID = buf.readVarInt();
            if (guiCache != null)
                guiCache.handleWidgetUpdate(windowID, widgetID, buf);
            this.scheduleRenderUpdate();
        } else if (dataId == CREATE_FAKE_UI) {
            createFakeGui();
            this.scheduleRenderUpdate();
        } else if (dataId == MOUSE_POSITION) {
            int mouseX = buf.readVarInt();
            int mouseY = buf.readVarInt();
            int actorEntityId = buf.readVarInt();
            if (isLocalClientPlayer(actorEntityId) && guiCache != null && guiContainerCache != null) {
                guiCache.mouseClicked(mouseX, mouseY, 0); // Left mouse button
            }
            this.scheduleRenderUpdate();
        } else if (dataId == INIT_CLIPBOARD_NBT) {
            try {
                NBTTagCompound clipboardNBT = buf.readCompoundTag();
                if (clipboardNBT != null && !NO_CLIPBOARD_SIG.equals(clipboardNBT)) {
                    ItemStack clipboard = this.getClipboard();
                    clipboard.setTagCompound(clipboardNBT);
                    this.setClipboard(clipboard);
                    createFakeGui();
                    this.scheduleRenderUpdate();
                }
            } catch (IOException | DecoderException e) {
                GTLog.logger.error("Could not read Clipboard Init NBT from CustomData buffer", e);
            }
        }
    }

    @SideOnly(Side.CLIENT)
    private static boolean isLocalClientPlayer(int entityId) {
        return Minecraft.getMinecraft().player != null && Minecraft.getMinecraft().player.getEntityId() == entityId;
    }

    @Override
    public void getSubItems(CreativeTabs creativeTab, NonNullList<ItemStack> subItems) { // JEI shouldn't show this
    }

    @Override
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {}

    public void readUIAction(EntityPlayerMP player, int id, PacketBuffer buf) {
        if (id == 1) {
            if (this.guiContainerCache != null) {
                guiContainerCache.handleClientAction(buf);
                this.markDirty();
                syncClipboardNBTToWatchers();
            }
        }
    }

    @Override
    public void onLeftClick(EntityPlayer player, EnumFacing facing, CuboidRayTraceResult hitResult) {
        if (this.getWorld().isRemote) return;
        Pair<Double, Double> clickCoords = this.checkLookingAt(player);
        if (clickCoords == null) return;
        int width = 178; // These should always be correct.
        int height = 230;
        double scale = 1.0 / Math.max(width, height);
        int mouseX = (int) ((clickCoords.getLeft() / scale));
        int mouseY = (int) ((clickCoords.getRight() / scale));
        if (0 <= mouseX && mouseX <= width && 0 <= mouseY && mouseY <= height) {
            this.writeCustomData(MOUSE_POSITION, buf -> {
                buf.writeVarInt(mouseX);
                buf.writeVarInt(mouseY);
                buf.writeVarInt(player.getEntityId());
            });
        }
    }

    @Override
    public boolean canPlaceCoverOnSide(@NotNull EnumFacing side) {
        return false;
    }

    @Override
    public boolean acceptsCovers() {
        return false;
    }

    @Override
    public boolean canRenderMachineGrid(@NotNull ItemStack mainHandStack, @NotNull ItemStack offHandStack) {
        return false;
    }

    @Override
    public boolean showToolUsages() {
        return false;
    }

    @Override
    public ItemStack getPickItem(EntityPlayer player) {
        return this.getClipboard();
    }

    @NotNull
    @Override
    public SoundType getSoundType() {
        return SoundType.WOOD;
    }
}
