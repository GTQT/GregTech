package gregtech.api.pipenet;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;

import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

final class TestWorldPipeNet extends WorldPipeNet<String, TestWorldPipeNet.TestPipeNet> {

    Predicate<String> attachFilter = data -> true;
    BiPredicate<String, String> contactFilter = (a, b) -> true;
    int worldSetCount;

    TestWorldPipeNet() {
        super("test_pipe_net");
    }

    @Override
    protected TestPipeNet createNetInstance() {
        return new TestPipeNet(this);
    }

    @Override
    protected void onWorldSet() {
        super.onWorldSet();
        worldSetCount++;
    }

    void attachWorld(World world) {
        setWorldAndInit(world);
    }

    List<TestPipeNet> nets() {
        return pipeNets;
    }

    Map<ChunkPos, List<TestPipeNet>> chunkIndex() {
        return pipeNetsByChunk;
    }

    static final class TestPipeNet extends PipeNet<String> {

        private final TestWorldPipeNet owner;
        int pipeConnUpdates;
        int neighbourUpdates;
        int chunkUnloads;
        int nodeConnUpdates;

        TestPipeNet(TestWorldPipeNet owner) {
            super(owner);
            this.owner = owner;
        }

        @Override
        protected void onNodeConnectionsUpdate() {
            super.onNodeConnectionsUpdate();
            nodeConnUpdates++;
        }

        @Override
        public void onPipeConnectionsUpdate() {
            super.onPipeConnectionsUpdate();
            pipeConnUpdates++;
        }

        @Override
        public void onNeighbourUpdate(BlockPos fromPos) {
            super.onNeighbourUpdate(fromPos);
            neighbourUpdates++;
        }

        @Override
        public void onChunkUnload() {
            super.onChunkUnload();
            chunkUnloads++;
        }

        @Override
        protected boolean canAttachNode(String nodeData) {
            return super.canAttachNode(nodeData) && owner.attachFilter.test(nodeData);
        }

        @Override
        protected boolean areNodesCustomContactable(String first, String second, PipeNet<String> secondNodePipeNet) {
            return super.areNodesCustomContactable(first, second, secondNodePipeNet) &&
                    owner.contactFilter.test(first, second);
        }

        @Override
        protected void writeNodeData(String nodeData, NBTTagCompound tagCompound) {
            tagCompound.setString("val", nodeData);
        }

        @Override
        protected String readNodeData(NBTTagCompound tagCompound) {
            return tagCompound.getString("val");
        }
    }
}
