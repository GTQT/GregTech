package gregtech.common.pipelike.itempipe.net;

import gregtech.api.pipenet.Node;
import gregtech.api.pipenet.PipeNet;
import gregtech.api.pipenet.WorldPipeNet;
import gregtech.api.unification.material.properties.ItemPipeProperties;
import gregtech.api.util.FacingPos;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ItemPipeNet extends PipeNet<ItemPipeProperties> {

    private final Map<FacingPos, List<ItemRoutePath>> NET_DATA = new HashMap<>();

    public ItemPipeNet(WorldPipeNet<ItemPipeProperties, ? extends PipeNet<ItemPipeProperties>> world) {
        super(world);
    }

    public List<ItemRoutePath> getNetData(BlockPos pipePos, EnumFacing facing) {
        FacingPos source = new FacingPos(pipePos, facing);
        List<ItemRoutePath> data = NET_DATA.get(source);
        if (data == null) {
            ItemNetWalker walker = ItemNetWalker.findRoutes(getWorldData(), pipePos, facing);
            if (walker == null || walker.isFailed()) {
                // walker failed, don't cache so it tries again on next insertion
                return Collections.emptyList();
            }
            data = walker.inventories;
            data.sort(Comparator.comparingInt(inv -> inv.getProperties().getPriority()));
            if (!walker.hasUnloadedNeighbor()) NET_DATA.put(source, data);
        }
        return data;
    }

    @Override
    public void onNeighbourUpdate(BlockPos fromPos) {
        NET_DATA.clear();
    }

    @Override
    public void onPipeConnectionsUpdate() {
        NET_DATA.clear();
    }

    @Override
    public void onChunkUnload() {
        NET_DATA.clear();
    }

    @Override
    protected void transferNodeData(Map<BlockPos, Node<ItemPipeProperties>> transferredNodes,
                                    PipeNet<ItemPipeProperties> parentNet) {
        super.transferNodeData(transferredNodes, parentNet);
        NET_DATA.clear();
        ((ItemPipeNet) parentNet).NET_DATA.clear();
    }

    @Override
    protected void writeNodeData(ItemPipeProperties nodeData, NBTTagCompound tagCompound) {
        tagCompound.setInteger("Resistance", nodeData.getPriority());
        tagCompound.setFloat("Rate", nodeData.getTransferRate());
    }

    @Override
    protected ItemPipeProperties readNodeData(NBTTagCompound tagCompound) {
        int priority = tagCompound.hasKey("Resistance") ? tagCompound.getInteger("Resistance") :
                tagCompound.getInteger("Range");
        return new ItemPipeProperties(priority, tagCompound.getFloat("Rate"));
    }
}
