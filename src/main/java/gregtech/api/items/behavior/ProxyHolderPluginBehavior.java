package gregtech.api.items.behavior;

import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.util.LocalizationUtils;

import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;

import java.util.List;
import java.util.Objects;

public abstract class ProxyHolderPluginBehavior extends MonitorPluginBaseBehavior {

    protected IGregTechTileEntity holder;
    private BlockPos pos;

    @Override
    public void update() {
        if (pos != null) refreshHolder();
    }

    @Override
    public void addInformation(ItemStack itemStack, List<String> lines) {
        super.addInformation(itemStack, lines);
        lines.add(LocalizationUtils.format("metaitem.plugin.proxy.tooltips.1"));
    }

    public void onHolderPosUpdated(BlockPos pos) {
        if (Objects.equals(this.pos, pos)) return;
        this.pos = pos;
        refreshHolder();
    }

    private void refreshHolder() {
        IGregTechTileEntity lastHolder = holder;
        holder = this.screen.getHolderFromPos(pos);
        if (lastHolder != holder) onHolderChanged(lastHolder);
    }

    protected abstract void onHolderChanged(IGregTechTileEntity lastHolder);

    public IGregTechTileEntity getHolder() {
        return holder;
    }
}
