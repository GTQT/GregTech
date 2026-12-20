package gregtech.api.pattern;

import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureElementPreview;

import com.cleanroommc.modularui.api.drawable.IKey;

import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class PatternError {

    protected BlockWorldState worldState;
    @Nullable
    private World snapshotWorld;
    @Nullable
    private BlockPos snapshotPos;
    @Nullable
    private StructureElementPreviewEntry snapshotPreviewEntry;
    @Nullable
    private IStructureElement<?> snapshotElement;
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
            this.snapshotElement = null;
            this.snapshotBlockState = null;
            this.snapshotTileEntity = null;
            return;
        }
        this.snapshotWorld = worldState.getWorld();
        this.snapshotPos = worldState.pos == null ? null : worldState.pos.toImmutable();
        this.snapshotPreviewEntry = worldState.previewEntry;
        this.snapshotElement = worldState.element;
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
        if (snapshotPreviewEntry == null && snapshotElement != null) {
            snapshotPreviewEntry = StructureElementPreviewEntry.fromElement(snapshotElement);
        }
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
    private Stream<StructureElementPreview.CandidateGroup> candidateGroups() {
        StructureElementPreview preview;
        if (snapshotPreviewEntry != null) {
            preview = snapshotPreviewEntry.getPreview();
        } else if (snapshotElement != null) {
            preview = snapshotElement.getPreview();
        } else {
            return Stream.empty();
        }
        return Stream.concat(preview.getCommon().stream(), preview.getLimited().stream());
    }

    @NotNull
    public List<List<ItemStack>> getCandidates() {
        return candidateGroups()
                .filter(group -> group != null && group.getItemCandidates() != null)
                .map(group -> group.getItemCandidates()
                        .filter(stack -> stack != null && !stack.isEmpty())
                        .collect(Collectors.toList()))
                .filter(group -> !group.isEmpty())
                .collect(Collectors.toList());
    }

    @NotNull
    public List<ItemStack> getRepresentatives() {
        List<ItemStack> result = new ArrayList<>();
        candidateGroups()
                .filter(group -> group != null && group.getItemCandidates() != null)
                .forEach(group -> group.getItemCandidates()
                        .filter(stack -> stack != null && !stack.isEmpty())
                        .limit(1)
                        .forEach(result::add));
        return result;
    }

    @SideOnly(Side.CLIENT)
    public String getErrorInfo() {
        List<String> names = new ArrayList<>();
        for (ItemStack candidate : getRepresentatives()) {
            names.add(candidate.getDisplayName());
        }
        String joined = StructureFailureReportHelper.formatRepresentativeList(names);
        return IKey.lang("gregtech.multiblock.pattern.error", joined, getPosString(getPos())).toString();
    }

    @NotNull
    public String getPosString(@Nullable BlockPos pos) {
        return StructureFailureReportHelper.formatPosString(pos);
    }
}
