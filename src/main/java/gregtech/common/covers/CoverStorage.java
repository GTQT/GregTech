package gregtech.common.covers;

import gregtech.api.cover.CoverBase;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverWithUI;
import gregtech.api.cover.CoverableView;
import gregtech.api.mui.GTGuis;
import gregtech.api.util.GTLog;
import gregtech.client.renderer.texture.Textures;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.items.ItemStackHandler;

import codechicken.lib.raytracer.CuboidRayTraceResult;
import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Cuboid6;
import codechicken.lib.vec.Matrix4;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.factory.SidedPosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.layout.Grid;
import com.cleanroommc.modularui.widgets.slot.ItemSlot;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public class CoverStorage extends CoverBase implements CoverWithUI {

    private final ItemStackHandler storageHandler;
    int inventorySize;

    public CoverStorage(@NotNull CoverDefinition definition, @NotNull CoverableView coverableView,
                        @NotNull EnumFacing attachedSide, int inventorySize) {
        super(definition, coverableView, attachedSide);
        this.inventorySize = inventorySize;
        storageHandler = new ItemStackHandler(inventorySize) {

            @Override
            protected void onContentsChanged(int slot) {
                markDirty();
            }
        };
    }

    ItemStackHandler getStorageHandler() {
        return storageHandler;
    }

    @Override
    public boolean canAttach(@NotNull CoverableView coverable, @NotNull EnumFacing side) {
        return true;
    }

    @Override
    public boolean allowsCopyPasteTool() {
        // 复制/粘贴会连同内部物品一起复制，禁止以免刷物品
        return false;
    }

    @Override
    public void renderCover(@NotNull CCRenderState renderState, @NotNull Matrix4 translation,
                            IVertexOperation[] pipeline, @NotNull Cuboid6 plateBox, @NotNull BlockRenderLayer layer) {
        Textures.STORAGE.renderSided(getAttachedSide(), plateBox, renderState, pipeline, translation);
    }

    @Override
    public void onRemoval() {
        dropInventoryContents(storageHandler);
    }

    @Override
    public @NotNull EnumActionResult onRightClick(@NotNull EntityPlayer player, @NotNull EnumHand hand,
                                                  @NotNull CuboidRayTraceResult hitResult) {
        if (!getCoverableView().getWorld().isRemote) {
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
    public ModularPanel buildUI(SidedPosGuiData guiData, PanelSyncManager guiSyncManager, UISettings settings) {
        guiSyncManager.registerSlotGroup("item_inv", 9);

        int rows = inventorySize / 9;
        List<List<IWidget>> widgets = new ArrayList<>();
        for (int i = 0; i < rows; i++) {
            widgets.add(new ArrayList<>());
            for (int j = 0; j < 9; j++) {
                int index = i * 9 + j;
                widgets.get(i).add(new ItemSlot().slot(new ModularSlot(storageHandler, index)
                        .slotGroup("item_inv")));
            }
        }
        return GTGuis.createPanel(this, 9 * 18 + 14, 18 + 4 * 18 + 5 + 14 + 18 * rows)
                .child(IKey.str("存储覆盖板").asWidget().pos(5, 5))
                .bindPlayerInventory()
                .child(new Grid()
                        .top(18).left(7).right(7).height(rows * 18)
                        .minElementMargin(0, 0)
                        .minColWidth(18).minRowHeight(18)
                        .matrix(widgets));
    }

    @Override
    public void writeToNBT(@NotNull NBTTagCompound tagCompound) {
        super.writeToNBT(tagCompound);
        tagCompound.setTag("Storage", this.storageHandler.serializeNBT());
    }

    @Override
    public void readFromNBT(@NotNull NBTTagCompound tagCompound) {
        super.readFromNBT(tagCompound);
        NBTTagCompound storageTag = tagCompound.getCompoundTag("Storage");
        if (storageTag.hasKey("Size", Constants.NBT.TAG_INT) &&
                storageTag.getInteger("Size") != inventorySize) {
            GTLog.logger.error("CoverStorage at {} loaded mismatched size {} (expected {}); clamping slots",
                    getPos(), storageTag.getInteger("Size"), inventorySize);
            NBTTagCompound normalized = new NBTTagCompound();
            normalized.setInteger("Size", inventorySize);
            NBTTagList items = storageTag.getTagList("Items", Constants.NBT.TAG_COMPOUND);
            NBTTagList kept = new NBTTagList();
            for (int i = 0; i < items.tagCount(); i++) {
                NBTTagCompound slotTag = items.getCompoundTagAt(i);
                int slot = slotTag.getInteger("Slot");
                if (slot >= 0 && slot < inventorySize) {
                    kept.appendTag(slotTag.copy());
                }
            }
            normalized.setTag("Items", kept);
            this.storageHandler.deserializeNBT(normalized);
        } else {
            this.storageHandler.deserializeNBT(storageTag);
        }
    }
}
