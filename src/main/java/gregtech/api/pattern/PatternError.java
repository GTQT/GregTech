package gregtech.api.pattern;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.util.BlockInfo;

import com.cleanroommc.modularui.api.drawable.IKey;

import net.minecraft.block.state.IBlockState;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class PatternError {

    protected BlockWorldState worldState;
    @Nullable
    private World snapshotWorld;
    @Nullable
    private BlockPos snapshotPos;
    @Nullable
    private StructureElementPreviewEntry snapshotPreviewEntry;
    @Nullable
    private IBlockState snapshotBlockState;
    @Nullable
    private TileEntity snapshotTileEntity;

    public void setWorldState(@Nullable BlockWorldState worldState) {
        this.worldState = worldState;
        if (worldState == null) {
            this.snapshotWorld = null;
            this.snapshotPos = null;
            this.snapshotPreviewEntry = null;
            this.snapshotBlockState = null;
            this.snapshotTileEntity = null;
            return;
        }
        this.snapshotWorld = worldState.getWorld();
        this.snapshotPos = worldState.pos == null ? null : worldState.pos.toImmutable();
        this.snapshotPreviewEntry = worldState.getPreviewEntry();
        if (snapshotWorld != null && snapshotPos != null && !snapshotWorld.isBlockLoaded(snapshotPos, false)) {
            this.snapshotBlockState = null;
            this.snapshotTileEntity = null;
            return;
        }
        if (worldState.getCachedBlockState() != null) {
            this.snapshotBlockState = worldState.getCachedBlockState();
        } else if (worldState.getBlockAccess() != null && this.snapshotPos != null) {
            this.snapshotBlockState = worldState.getBlockState();
        } else {
            this.snapshotBlockState = null;
        }
        if (worldState.tileEntityInitialized) {
            this.snapshotTileEntity = worldState.tileEntity;
        } else if (worldState.getBlockAccess() != null && this.snapshotPos != null) {
            this.snapshotTileEntity = worldState.getTileEntity();
        } else {
            this.snapshotTileEntity = null;
        }
    }

    @Nullable
    public World getWorld() {
        return snapshotWorld;
    }

    @Nullable
    public BlockPos getPos() {
        return snapshotPos;
    }

    @Nullable
    public BlockWorldState getWorldState() {
        return worldState;
    }

    @Nullable
    public StructureElementPreviewEntry getPreviewEntry() {
        return snapshotPreviewEntry;
    }

    @Nullable
    public IBlockState getSnapshotBlockState() {
        return snapshotBlockState;
    }

    @Nullable
    public TileEntity getSnapshotTileEntity() {
        return snapshotTileEntity;
    }

    @NotNull
    public List<List<ItemStack>> getCandidates() {
        if (snapshotPreviewEntry != null && !snapshotPreviewEntry.getPreview().isEmpty()) {
            List<List<ItemStack>> previewCandidates = candidatesFromPreview(snapshotPreviewEntry.getPreview());
            if (!previewCandidates.isEmpty()) {
                return previewCandidates;
            }
        }
        return Collections.emptyList();
    }

    private static List<List<ItemStack>> candidatesFromPreview(@NotNull StructureElementPreview preview) {
        List<List<ItemStack>> candidates = new ArrayList<>();
        for (StructureElementPreview.CandidateGroup common : preview.getCommon()) {
            addCandidateGroup(candidates, common);
        }
        for (StructureElementPreview.CandidateGroup limited : preview.getLimited()) {
            addCandidateGroup(candidates, limited);
        }
        return candidates;
    }

    private static void addCandidateGroup(@NotNull List<List<ItemStack>> candidates,
                                          @NotNull StructureElementPreview.CandidateGroup group) {
        List<ItemStack> itemCandidates = new ArrayList<>();
        for (BlockInfo info : group.getCandidates()) {
            ItemStack stack = itemStackFrom(info);
            if (!stack.isEmpty()) {
                itemCandidates.add(stack);
            }
        }
        if (!itemCandidates.isEmpty()) {
            candidates.add(itemCandidates);
        }
    }

    @NotNull
    private static ItemStack itemStackFrom(@Nullable BlockInfo info) {
        if (info == null || info.getBlockState() == null || info.getBlockState().getBlock() == null) {
            return ItemStack.EMPTY;
        }
        if (info.getTileEntity() instanceof IGregTechTileEntity) {
            MetaTileEntity metaTileEntity = ((IGregTechTileEntity) info.getTileEntity()).getMetaTileEntity();
            if (metaTileEntity != null) {
                return metaTileEntity.getStackForm();
            }
        }
        return new ItemStack(Item.getItemFromBlock(info.getBlockState().getBlock()), 1,
                info.getBlockState().getBlock().damageDropped(info.getBlockState()));
    }

    @SideOnly(Side.CLIENT)
    public String getErrorInfo() {
        List<List<ItemStack>> candidates = getCandidates();
        StringBuilder builder = new StringBuilder();
        for (List<ItemStack> candidate : candidates) {
            if (!candidate.isEmpty()) {
                builder.append(candidate.get(0).getDisplayName());
                builder.append(", ");
            }
        }
        builder.append("...");
        return IKey.lang("gregtech.multiblock.pattern.error", builder.toString(), getPosString(getPos())).toString();
    }

    @NotNull
    public String getPosString(@Nullable BlockPos pos) {
        return pos == null ? "" : "[X:" + pos.getX() + " Y:" + pos.getY() + " Z:" + pos.getZ() + "]";
    }
}
