package gregtech.common.metatileentities;

import gregtech.api.items.itemhandlers.InaccessibleItemStackHandler;
import gregtech.api.items.toolitem.ToolClasses;
import gregtech.api.metatileentity.IFastRenderMetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.util.GTLog;
import gregtech.client.renderer.texture.custom.ClipboardRenderer;
import gregtech.common.mui.clipboard.ClipboardData;
import gregtech.common.mui.clipboard.ClipboardEditor;
import gregtech.common.mui.clipboard.ClipboardLayout;

import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import codechicken.lib.raytracer.CuboidRayTraceResult;
import codechicken.lib.raytracer.IndexedCuboid6;
import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import io.netty.handler.codec.DecoderException;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.List;
import java.util.Objects;

import static gregtech.api.capability.GregtechDataCodes.INIT_CLIPBOARD_NBT;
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
    private boolean didSetFacing;
    private long clipboardRevision;
    private @Nullable ClipboardData.Page renderedPage;

    public MetaTileEntityClipboard(ResourceLocation metaTileEntityId) {
        super(metaTileEntityId);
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
        ClipboardRenderer.renderPage(x, y, z, getFrontFacing(), this);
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
    public boolean usesMui2() {
        return true;
    }

    @Override
    public ModularPanel buildUI(PosGuiData guiData, PanelSyncManager syncManager, UISettings settings) {
        return ClipboardEditor.placed(this, guiData, syncManager, settings);
    }

    @Override
    public void attachTabs(@NotNull ModularPanel panel, @NotNull PosGuiData guiData,
                           @NotNull PanelSyncManager syncManager) {}

    @Override
    public void initSidePanel(@NotNull PosGuiData guiData, @NotNull PanelSyncManager syncManager,
                              @NotNull ModularPanel mainPanel) {}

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
        ((InaccessibleItemStackHandler) itemInventory).setStackInSlot(0, stack.copy());
        clipboardChanged();
    }

    public void initializeClipboard(ItemStack stack) {
        setClipboard(stack);
    }

    public long clipboardRevision() {
        return clipboardRevision;
    }

    @SideOnly(Side.CLIENT)
    public ClipboardData.Page getRenderedPage() {
        if (renderedPage == null) renderedPage = ClipboardData.page(getClipboard());
        return renderedPage;
    }

    public void clipboardChanged() {
        renderedPage = null;
        clipboardRevision++;
        World world = getWorld();
        if (world == null || world.isRemote) return;
        markDirty();
        writeCustomData(INIT_CLIPBOARD_NBT, buf -> buf.writeCompoundTag(getClipboard().getTagCompound()));
    }

    public boolean canEdit(EntityPlayer player) {
        World world = getWorld();
        if (world == null || world.isRemote || player.world != world || !player.isEntityAlive() ||
                player.isSpectator() || !isValid() || !canBeModifiedBy(player)) return false;
        BlockPos pos = getPos();
        return world.isBlockLoaded(pos, false) && world.getTileEntity(pos) == getHolder() &&
                player.getDistanceSqToCenter(pos) <= 64 && world.isBlockModifiable(player, pos) &&
                player.canPlayerEdit(pos, getFrontFacing().getOpposite(), player.getHeldItemMainhand()) &&
                CLIPBOARD.isItemEqual(getClipboard());
    }

    @Override
    public void getDrops(@NotNull List<@NotNull ItemStack> dropsList, @Nullable EntityPlayer harvester) {
        dropsList.clear();
        dropsList.add(getClipboard().copy());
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
        if (playerIn.world.isRemote) return true;
        if (!canEdit(playerIn)) return false;
        if (!playerIn.isSneaking()) return tryOpenMachineUI(playerIn);
        breakClipboard();
        return true;
    }

    @Override
    public boolean onWrenchClick(EntityPlayer playerIn, EnumHand hand, EnumFacing wrenchSide,
                                 CuboidRayTraceResult hitResult) {
        return false;
    }

    private void breakClipboard() {
        World world = getWorld();
        BlockPos pos = getPos();
        ItemStack drop = getClipboard().copy();
        if (isValid() && world.setBlockToAir(pos)) Block.spawnAsEntity(world, pos, drop);
    }

    @Override
    public void onNeighborChanged() {
        if (!getWorld().isRemote && didSetFacing) {
            BlockPos pos = getPos().offset(getFrontFacing());
            IBlockState state = getWorld().getBlockState(pos);
            if (state.getBlock().isAir(state, getWorld(), pos) ||
                    !state.isSideSolid(getWorld(), pos, getFrontFacing().getOpposite())) {
                breakClipboard();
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

    @Override
    @SideOnly(Side.CLIENT)
    @SuppressWarnings({ "rawtypes", "unchecked" })
    public Pair getParticleTexture() {
        return Pair.of(CLIPBOARD_RENDERER.getParticleTexture(), 0xFFFFFF);
    }

    @Override
    public void onLeftClick(EntityPlayer player, EnumFacing facing, CuboidRayTraceResult hitResult) {
        if (!canEdit(player) || facing != getFrontFacing().getOpposite() || !facing.getAxis().isHorizontal()) return;
        Vec3d start = player.getPositionEyes(1.0f);
        double reach = player.getEntityAttribute(EntityPlayer.REACH_DISTANCE).getAttributeValue();
        Vec3d end = start.add(player.getLook(1.0f).scale(reach));
        BlockPos pos = getPos();
        RayTraceResult visible = getWorld().rayTraceBlocks(start, end, false, false, false);
        if (visible == null || !pos.equals(visible.getBlockPos()) || visible.sideHit != facing) return;
        AxisAlignedBB paper = ClipboardLayout.paper(getFrontFacing()).offset(pos);
        RayTraceResult hit = paper.calculateIntercept(start, end);
        if (hit == null || hit.sideHit != facing || start.squareDistanceTo(hit.hitVec) > reach * reach) return;
        int action = ClipboardLayout.hit(facing, hit.hitVec.x - pos.getX(), hit.hitVec.y - pos.getY(),
                hit.hitVec.z - pos.getZ());
        if (action == ClipboardLayout.MISS) return;

        ItemStack stack = getClipboard();
        ClipboardData.Page page = ClipboardData.page(stack);
        boolean changed;
        if (action < ClipboardLayout.ROWS) {
            changed = ClipboardData.setButton(stack, page.index(), action, (page.button(action) + 1) & 3);
        } else {
            int step = player.isSneaking() ? 10 : 1;
            changed = ClipboardData.changePage(stack, page.index(), action == ClipboardLayout.NEXT ? step : -step);
        }
        if (changed) clipboardChanged();
    }

    @Override
    public boolean isValidFrontFacing(EnumFacing facing) {
        return false;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound data) {
        super.writeToNBT(data);
        ClipboardData.writeClipboardNBT(data, getClipboard());
        return data;
    }

    @Override
    public void readFromNBT(NBTTagCompound data) {
        super.readFromNBT(data);
        getClipboard().setTagCompound(ClipboardData.readClipboardNBT(data));
        renderedPage = null;
        didSetFacing = getFrontFacing().getAxis().isHorizontal();
    }

    public void setClipboardNBT(NBTTagCompound data) {
        ItemStack stack = getClipboard();
        NBTTagCompound previous = copyNbt(stack.getTagCompound());
        applyClipboardNBT(stack, data);
        if (hasClipboardNbtChanged(previous, stack.getTagCompound())) clipboardChanged();
    }

    public static void applyClipboardNBT(@NotNull ItemStack clipboard, @Nullable NBTTagCompound source) {
        ClipboardData.applyClipboardNBT(clipboard, source);
    }

    public static boolean hasClipboardNbtChanged(@Nullable NBTTagCompound previous,
                                                 @Nullable NBTTagCompound current) {
        return !Objects.equals(previous, current);
    }

    public static @Nullable NBTTagCompound copyNbt(@Nullable NBTTagCompound tag) {
        return tag == null ? null : tag.copy();
    }

    public static @NotNull NBTTagCompound sanitizeClipboardNBT(@Nullable NBTTagCompound source) {
        return ClipboardData.sanitizeClipboardNBT(source);
    }

    @Override
    public void writeInitialSyncData(PacketBuffer buf) {
        super.writeInitialSyncData(buf);
        NBTTagCompound tag = getClipboard().getTagCompound();
        buf.writeCompoundTag(tag == null ? new NBTTagCompound() : tag);
    }

    @Override
    public void receiveInitialSyncData(PacketBuffer buf) {
        super.receiveInitialSyncData(buf);
        readClipboardSync(buf);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void receiveCustomData(int dataId, PacketBuffer buf) {
        super.receiveCustomData(dataId, buf);
        if (dataId == INIT_CLIPBOARD_NBT) {
            readClipboardSync(buf);
            scheduleRenderUpdate();
        }
    }

    private void readClipboardSync(PacketBuffer buf) {
        try {
            getClipboard().setTagCompound(buf.readCompoundTag());
            renderedPage = null;
        } catch (IOException | DecoderException ex) {
            GTLog.logger.error("Could not read clipboard at {}", getPos(), ex);
        }
    }

    @Override
    public void getSubItems(CreativeTabs creativeTab, NonNullList<ItemStack> subItems) { // JEI shouldn't show this
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {}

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
        return getClipboard().copy();
    }

    @NotNull
    @Override
    public SoundType getSoundType() {
        return SoundType.WOOD;
    }
}
