package gregtech.testutil;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.util.world.DummyChunkProvider;
import gregtech.api.util.world.DummySaveHandler;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.common.ForgeChunkManager.Ticket;

import com.google.common.collect.ImmutableSetMultimap;
import org.mockito.Mockito;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class QueuedUnloadTestWorld extends World {

    private static final Ticket PERSISTENT_TICKET = Mockito.mock(Ticket.class);

    public final ChunkProviderServer serverChunks;
    public boolean forbidClientWorldGetTileEntity;
    public int lightChecks;
    private final Set<Long> clientLoadedChunks = new HashSet<>();
    private final Map<BlockPos, IBlockState> states = new HashMap<>();
    private ImmutableSetMultimap<ChunkPos, Ticket> persistentChunks = ImmutableSetMultimap.of();

    public QueuedUnloadTestWorld() {
        this(false);
    }

    public QueuedUnloadTestWorld(boolean isRemote) {
        super(new DummySaveHandler(), new WorldInfo(new NBTTagCompound()),
                new WorldProviderSurface(), new Profiler(), isRemote);
        this.mapStorage = new MapStorage(null);
        this.serverChunks = isRemote ? null : new ChunkProviderServer(null, null, null);
        this.chunkProvider = isRemote ? new DummyChunkProvider(this) : this.serverChunks;
    }

    @Override
    protected IChunkProvider createChunkProvider() {
        return chunkProvider;
    }

    @Override
    protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) {
        return isRemote ? clientLoadedChunks.contains(ChunkPos.asLong(x, z)) : serverChunks.chunkExists(x, z);
    }

    @Override
    public TileEntity getTileEntity(BlockPos pos) {
        if (isRemote && forbidClientWorldGetTileEntity) {
            throw new AssertionError("Client getController must not call World.getTileEntity");
        }
        return super.getTileEntity(pos);
    }

    @Override
    public boolean checkLight(BlockPos pos) {
        lightChecks++;
        return super.checkLight(pos);
    }

    @Override
    public IBlockState getBlockState(BlockPos pos) {
        return states.getOrDefault(pos, Blocks.AIR.getDefaultState());
    }

    @Override
    public void notifyBlockUpdate(BlockPos pos, IBlockState oldState, IBlockState newState, int flags) {}

    @Override
    public ImmutableSetMultimap<ChunkPos, Ticket> getPersistentChunks() {
        return persistentChunks;
    }

    public void markPersistent(BlockPos pos) {
        ImmutableSetMultimap.Builder<ChunkPos, Ticket> builder = ImmutableSetMultimap.builder();
        builder.putAll(persistentChunks);
        builder.put(new ChunkPos(pos), PERSISTENT_TICKET);
        persistentChunks = builder.build();
    }

    public Chunk chunkAt(BlockPos pos) {
        int cx = pos.getX() >> 4;
        int cz = pos.getZ() >> 4;
        long key = ChunkPos.asLong(cx, cz);
        if (isRemote) {
            Chunk chunk = chunkProvider.provideChunk(cx, cz);
            if (!chunk.isLoaded()) {
                chunk.onLoad();
            }
            clientLoadedChunks.add(key);
            return chunk;
        }
        Chunk chunk = serverChunks.loadedChunks.get(key);
        if (chunk == null) {
            chunk = new Chunk(this, cx, cz);
            chunk.onLoad();
            serverChunks.loadedChunks.put(key, chunk);
        }
        return chunk;
    }

    public Chunk queueUnload(BlockPos pos) {
        Chunk chunk = chunkAt(pos);
        serverChunks.droppedChunks.add(ChunkPos.asLong(chunk.x, chunk.z));
        chunk.unloadQueued = true;
        return chunk;
    }

    public void clearQueuedUnload(BlockPos pos) {
        Chunk chunk = chunkAt(pos);
        serverChunks.droppedChunks.remove(ChunkPos.asLong(chunk.x, chunk.z));
        chunk.unloadQueued = false;
    }

    public void putState(BlockPos pos, IBlockState state) {
        BlockPos imm = pos.toImmutable();
        states.put(imm, state);
        chunkAt(imm);
    }

    public void putTile(BlockPos pos, TileEntity te) {
        BlockPos imm = pos.toImmutable();
        te.setWorld(this);
        te.setPos(imm);
        states.put(imm, Blocks.STONE.getDefaultState());
        chunkAt(imm).getTileEntityMap().put(imm, te);
    }

    public TestHolder placeMte(BlockPos pos, MetaTileEntity mte) {
        TestHolder holder = new TestHolder();
        putTile(pos, holder);
        holder.replace(mte);
        return holder;
    }

    public static final class TestHolder extends MetaTileEntityHolder {

        public long timer;

        @Override
        public long getOffsetTimer() {
            return timer;
        }

        public void replace(MetaTileEntity machine) {
            setRawMetaTileEntity(machine);
        }
    }
}
