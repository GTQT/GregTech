package gregtech.api.pipenet.tickable;

import gregtech.api.pipenet.PipeNet;
import gregtech.api.pipenet.WorldPipeNet;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;

import org.apache.commons.lang3.tuple.Pair;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public abstract class TickableWorldPipeNet<NodeDataType, T extends PipeNet<NodeDataType> & ITickable>
                                          extends WorldPipeNet<NodeDataType, T> {

    private final Map<T, List<ChunkPos>> loadedChunksByPipeNet = new HashMap<>();
    private final Set<T> tickingPipeNets = new HashSet<>();
    private final Set<T> removeLater = new HashSet<>();

    public TickableWorldPipeNet(String name) {
        super(name);
    }

    protected boolean isChunkLoaded(ChunkPos chunkPos) {
        World world = getWorld();
        if (!(world instanceof WorldServer)) return false;
        return ((WorldServer) world).getChunkProvider().chunkExists(chunkPos.x, chunkPos.z);
    }

    protected long getCurrentWorldTime() {
        return getWorld().getTotalWorldTime();
    }

    protected abstract int getUpdateRate();

    public void update() {
        flushPendingRemovals();
        if (getCurrentWorldTime() % getUpdateRate() == 0L) {
            tickingPipeNets.forEach(ITickable::update);
        }
        flushPendingRemovals();
    }

    private void flushPendingRemovals() {
        if (!removeLater.isEmpty()) {
            removeLater.forEach(tickingPipeNets::remove);
            removeLater.clear();
        }
    }

    public void onChunkLoaded(Chunk chunk) {
        onChunkLoaded(chunk.getPos());
    }

    protected void onChunkLoaded(ChunkPos chunkPos) {
        List<T> pipeNetsInThisChunk = this.pipeNetsByChunk.get(chunkPos);
        if (pipeNetsInThisChunk == null) return;
        for (T pipeNet : pipeNetsInThisChunk) {
            addLoadedChunk(pipeNet, chunkPos);
        }
    }

    public void onChunkUnloaded(Chunk chunk) {
        onChunkUnloaded(chunk.getPos());
    }

    protected void onChunkUnloaded(ChunkPos chunkPos) {
        List<T> pipeNetsInThisChunk = this.pipeNetsByChunk.get(chunkPos);
        if (pipeNetsInThisChunk == null) return;
        for (T pipeNet : pipeNetsInThisChunk) {
            removeLoadedChunk(pipeNet, chunkPos);
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        this.loadedChunksByPipeNet.clear();
        this.tickingPipeNets.clear();
        this.removeLater.clear();
        super.readFromNBT(nbt);
    }

    @Override
    protected void onWorldSet() {
        super.onWorldSet();
        Map<T, List<ChunkPos>> pipeNetByLoadedChunks = pipeNets.stream()
                .map(pipeNet -> Pair.of(pipeNet, getPipeNetLoadedChunks(pipeNet)))
                .filter(pair -> !pair.getRight().isEmpty())
                .collect(Collectors.toMap(Pair::getLeft, Pair::getRight));
        if (!pipeNetByLoadedChunks.isEmpty()) {
            this.tickingPipeNets.addAll(pipeNetByLoadedChunks.keySet());
            this.removeLater.removeAll(pipeNetByLoadedChunks.keySet());
            this.loadedChunksByPipeNet.putAll(pipeNetByLoadedChunks);
        }
    }

    @Override
    protected void addPipeNet(T pipeNet) {
        super.addPipeNet(pipeNet);
        List<ChunkPos> loadedChunks = getPipeNetLoadedChunks(pipeNet);
        if (!loadedChunks.isEmpty()) {
            this.loadedChunksByPipeNet.put(pipeNet, loadedChunks);
            this.tickingPipeNets.add(pipeNet);
            this.removeLater.remove(pipeNet);
        }
    }

    private List<ChunkPos> getPipeNetLoadedChunks(T pipeNet) {
        return pipeNet.getContainedChunks().stream()
                .filter(this::isChunkLoaded)
                .collect(Collectors.toList());
    }

    @Override
    protected void removePipeNet(T pipeNet) {
        super.removePipeNet(pipeNet);
        if (loadedChunksByPipeNet.containsKey(pipeNet)) {
            removeFromTicking(pipeNet);
        }
    }

    private void removeFromTicking(T pipeNet) {
        this.loadedChunksByPipeNet.remove(pipeNet);
        this.removeLater.add(pipeNet);
    }

    private List<ChunkPos> getOrCreateChunkListForPipeNet(T pipeNet) {
        return this.loadedChunksByPipeNet.computeIfAbsent(pipeNet, k -> new ArrayList<>());
    }

    private void addLoadedChunk(T pipeNet, ChunkPos chunkPos) {
        List<ChunkPos> loadedChunks = getOrCreateChunkListForPipeNet(pipeNet);
        if (loadedChunks.isEmpty()) {
            this.tickingPipeNets.add(pipeNet);
            this.removeLater.remove(pipeNet);
        }
        if (!loadedChunks.contains(chunkPos)) {
            loadedChunks.add(chunkPos);
        }
    }

    private void removeLoadedChunk(T pipeNet, ChunkPos chunkPos) {
        List<ChunkPos> loadedChunks = this.loadedChunksByPipeNet.get(pipeNet);
        if (loadedChunks != null && loadedChunks.remove(chunkPos) && loadedChunks.isEmpty()) {
            removeFromTicking(pipeNet);
        }
    }

    @Override
    protected void addPipeNetToChunk(ChunkPos chunkPos, T pipeNet) {
        super.addPipeNetToChunk(chunkPos, pipeNet);
        if (isChunkLoaded(chunkPos)) {
            addLoadedChunk(pipeNet, chunkPos);
        }
    }

    @Override
    protected void removePipeNetFromChunk(ChunkPos chunkPos, T pipeNet) {
        super.removePipeNetFromChunk(chunkPos, pipeNet);
        removeLoadedChunk(pipeNet, chunkPos);
    }
}
