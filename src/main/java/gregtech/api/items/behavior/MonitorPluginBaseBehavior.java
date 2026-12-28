package gregtech.api.items.behavior;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.items.gui.ItemUIFactory;
import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.items.metaitem.stats.IItemBehaviour;
import gregtech.api.mui.factory.MetaItemGuiFactory;
import gregtech.api.util.IDirtyNotifiable;
import gregtech.api.util.LocalizationUtils;
import gregtech.common.metatileentities.multi.electric.centralmonitor.MetaTileEntityMonitorScreen;
import gregtech.common.mui.monitor.PluginEditor;
import gregtech.common.mui.monitor.PluginSyncHandler;
import gregtech.core.network.packets.PacketPluginSynced;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.cleanroommc.modularui.factory.HandGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

public abstract class MonitorPluginBaseBehavior implements IItemBehaviour, ItemUIFactory, IDirtyNotifiable {

    protected MetaTileEntityMonitorScreen screen;
    private NBTTagCompound nbtTagCompound;

    public static MonitorPluginBaseBehavior getBehavior(ItemStack itemStack) {
        if (itemStack.getItem() instanceof MetaItem<?>) {
            MetaItem<?> item = (MetaItem<?>) itemStack.getItem();
            for (IItemBehaviour behaviour : item.getBehaviours(itemStack)) {
                if (behaviour instanceof MonitorPluginBaseBehavior) {
                    return (MonitorPluginBaseBehavior) behaviour;
                }
            }
        }
        return null;
    }

    public MetaTileEntityMonitorScreen getScreen() {
        return screen;
    }

    public abstract MonitorPluginBaseBehavior createPlugin();

    public void buildConfig(PluginEditor editor) {}

    public void applyConfig(int field, PacketBuffer buffer) {}

    protected static @Nullable String readConfigText(PacketBuffer buffer, int limit) {
        int size = buffer.readableBytes();
        if (size == 0 || size > limit * 4 + 2) return null;
        int index = buffer.readerIndex();
        // At most 800 encoded bytes, so a length prefix cannot need a third byte.
        if (buffer.getByte(index) < 0 && (size < 2 || buffer.getByte(index + 1) < 0)) return null;
        try {
            String text = buffer.readString(limit);
            return buffer.isReadable() ? null : text;
        } catch (DecoderException | IndexOutOfBoundsException malformed) {
            return null;
        }
    }

    @SideOnly(Side.CLIENT)
    public void releaseClientResources() {}

    public boolean hasUI() {
        return false;
    }

    /***
     * Server / Client. Itemstack will be synced to client when init so... yeah normally you don't need to consider nbt
     * init.
     * this will be called when you markDirty.
     * 
     * @param data nbtTag
     */
    public void writeToNBT(NBTTagCompound data) {}

    /***
     * Server / Client. Initialization of Server and Client.
     * 
     * @param data nbtTag
     */
    public void readFromNBT(NBTTagCompound data) {
        this.nbtTagCompound = data;
    }

    /***
     * Server. Same as writeCustomData in MetaTileEntity.
     * 
     * @param id  PacketID
     * @param buf PacketBuffer
     */
    public final void writePluginData(int id, @NotNull Consumer<PacketBuffer> buf) {
        if (screen != null && this.screen.getWorld() != null && !this.screen.getWorld().isRemote) {
            screen.writeCustomData(GregtechDataCodes.UPDATE_PLUGIN_DATA, packetBuffer -> {
                packetBuffer.writeVarInt(id);
                buf.accept(packetBuffer);
            });
        }
    }

    /***
     * Client. Same as receiveCustomData in MetaTileEntity.
     * 
     * @param id  PacketID
     * @param buf PacketBuffer
     */
    public void readPluginData(int id, PacketBuffer buf) {}

    /***
     * Client. Send data to Server.
     * 
     * @param id         PacketID
     * @param dataWriter PacketBuffer
     */
    public final void writePluginAction(int id, @NotNull Consumer<PacketBuffer> dataWriter) {
        PacketBuffer buffer = new PacketBuffer(Unpooled.buffer());
        dataWriter.accept(buffer);
        GregTechAPI.networkHandler.sendToServer(new PacketPluginSynced(
                this.getScreen().getWorld().provider.getDimension(),
                this.getScreen().getPos(),
                id, buffer));
    }

    /***
     * Server. receive data from client
     * 
     * @param player player
     * @param id     PacketID
     * @param buf    PacketBuffer
     */
    public void readPluginAction(EntityPlayerMP player, int id, PacketBuffer buf) {}

    /***
     * Server. Same as writeInitialSyncData in MetaTileEntity.
     * 
     * @param buf PacketBuffer
     */
    public void writeInitialSyncData(PacketBuffer buf) {}

    /***
     * Client. Same as receiveInitialSyncData in MetaTileEntity.
     * 
     * @param buf PacketBuffer
     */
    public void receiveInitialSyncData(PacketBuffer buf) {}

    /***
     * Server / Client (deprecated). Should be called when need to write persistence data to NBT
     */
    public void markAsDirty() {
        if (screen != null) {
            screen.pluginDirty();
        } else if (nbtTagCompound != null) {
            writeToNBT(nbtTagCompound);
        }
    }

    /***
     * Server / Client. Called when player touch the screen.
     * 
     * @param playerIn Player
     * @param hand     Hand
     * @param facing   Facing
     * @param isRight  is Right Click
     * @param x        xPos of the screen (0 ~ 1.0)
     * @param y        yPos of the screen (0 ~ 1.0)
     * @return trigger result
     */
    public boolean onClickLogic(EntityPlayer playerIn, EnumHand hand, EnumFacing facing, boolean isRight, double x,
                                double y) {
        return false;
    }

    /***
     * Server / Client. Called per tick when structure formed.
     */
    public void update() {}

    /***
     * Client. Write rendering here
     */
    @SideOnly(Side.CLIENT)
    public void renderPlugin(float partialTicks, RayTraceResult rayTraceResult) {}

    /***
     * Server / Client. Called when plugin is added or removed from the screen.
     * 
     * @param screen
     * @param valid
     */
    public void onMonitorValid(MetaTileEntityMonitorScreen screen, boolean valid) {
        if (!valid && this.screen != null && this.screen.getWorld() != null && this.screen.getWorld().isRemote) {
            releaseClientResources();
        }
        this.screen = valid ? screen : null;
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        if (hand != EnumHand.MAIN_HAND || !hasUI() || getBehavior(stack) != this) {
            return ActionResult.newResult(EnumActionResult.PASS, stack);
        }
        if (!world.isRemote) MetaItemGuiFactory.open(player, hand);
        return ActionResult.newResult(EnumActionResult.SUCCESS, stack);
    }

    @Override
    public final ModularPanel buildUI(HandGuiData data, PanelSyncManager manager, UISettings settings) {
        return PluginSyncHandler.held(this, data, manager, settings);
    }

    @Override
    public void addInformation(ItemStack itemStack, List<String> lines) {
        lines.add(LocalizationUtils.format("metaitem.plugin.tooltips.1"));
    }
}
