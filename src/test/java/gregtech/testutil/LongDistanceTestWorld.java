package gregtech.testutil;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.pipenet.longdist.LongDistanceNetwork;
import gregtech.api.pipenet.longdist.LongDistancePipeType;
import gregtech.api.util.world.DummyChunkProvider;
import gregtech.api.util.world.DummySaveHandler;
import gregtech.common.ConfigHolder;
import gregtech.common.metatileentities.storage.MetaTileEntityLongDistanceEndpoint;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldInfo;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.mockito.Mockito;

import java.util.HashSet;
import java.util.Set;

public final class LongDistanceTestWorld extends World {

    public final Set<Long> loadedChunks = new HashSet<>();
    public final Set<Long> forbiddenTileEntityChunks = new HashSet<>();
    public boolean forbidGetTileEntity;
    public int loadDataCalls;

    public LongDistanceTestWorld(boolean forbidGetTileEntity) {
        super(new DummySaveHandler(), new WorldInfo(new NBTTagCompound()),
                new WorldProviderSurface(), new Profiler(), false);
        this.forbidGetTileEntity = forbidGetTileEntity;
        this.mapStorage = new MapStorage(null);
        this.chunkProvider = new DummyChunkProvider(this);
    }

    public Chunk chunkAt(BlockPos pos, boolean markLoaded) {
        int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
        Chunk chunk = this.chunkProvider.provideChunk(cx, cz);
        if (markLoaded && !chunk.isLoaded()) {
            chunk.onLoad();
        }
        this.loadedChunks.add(ChunkPos.asLong(cx, cz));
        return chunk;
    }

    public void putTile(BlockPos pos, TileEntity tile, boolean markLoaded) {
        tile.setWorld(this);
        tile.setPos(pos);
        chunkAt(pos, markLoaded).getTileEntityMap().put(pos, tile);
    }

    public Holder placeMte(BlockPos pos, MetaTileEntity mte, boolean markLoaded) {
        Holder holder = new Holder();
        holder.setWorld(this);
        holder.setPos(pos);
        holder.replace(mte);
        chunkAt(pos, markLoaded).getTileEntityMap().put(pos, holder);
        return holder;
    }

    public Holder wirePair(LongDistancePipeType type, BlockPos posIn, MetaTileEntityLongDistanceEndpoint epIn,
                           BlockPos posOut, MetaTileEntityLongDistanceEndpoint epOut) {
        LongDistanceNetwork net = type.createNetwork(this);
        for (int x = posIn.getX() + 1; x < posOut.getX(); x++) {
            net.onPlacePipe(new BlockPos(x, posIn.getY(), posIn.getZ()));
        }
        placeMte(posIn, epIn, true);
        epIn.setFrontFacing(EnumFacing.WEST);
        Holder holderOut = placeMte(posOut, epOut, true);
        epOut.setFrontFacing(EnumFacing.WEST);
        return holderOut;
    }

    @Override
    protected DummyChunkProvider createChunkProvider() {
        return new DummyChunkProvider(this);
    }

    @Override
    protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) {
        return this.loadedChunks.contains(ChunkPos.asLong(x, z));
    }

    public void forbidGetTileEntityInChunk(BlockPos pos) {
        this.forbiddenTileEntityChunks.add(ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4));
    }

    @Nullable
    @Override
    public WorldSavedData loadData(@NotNull Class<? extends WorldSavedData> clazz, @NotNull String dataID) {
        this.loadDataCalls++;
        return super.loadData(clazz, dataID);
    }

    @Override
    public TileEntity getTileEntity(@NotNull BlockPos pos) {
        if (this.forbidGetTileEntity ||
                this.forbiddenTileEntityChunks.contains(ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4))) {
            throw new AssertionError("World.getTileEntity must not be called for " + pos);
        }
        return super.getTileEntity(pos);
    }

    public static final class Holder extends MetaTileEntityHolder {

        public void replace(MetaTileEntity machine) {
            setRawMetaTileEntity(machine);
        }
    }

    public static final class CapTile<T> extends TileEntity {

        private final Capability<T> cap;
        private final T instance;

        public CapTile(Capability<T> cap, T instance) {
            this.cap = cap;
            this.instance = instance;
        }

        @Override
        public boolean hasCapability(@NotNull Capability<?> c, @Nullable EnumFacing f) {
            return c == this.cap;
        }

        @Override
        public @Nullable <C> C getCapability(@NotNull Capability<C> c, @Nullable EnumFacing f) {
            return c == this.cap ? this.cap.cast(this.instance) : null;
        }
    }

    public static final class OneShotTickTile extends TileEntity implements ITickable {

        private final Runnable action;
        private boolean ran;

        public OneShotTickTile(World world, BlockPos pos, Runnable action) {
            setWorld(world);
            setPos(pos);
            this.action = action;
        }

        @Override
        public void update() {
            if (!this.ran) {
                this.ran = true;
                this.action.run();
            }
        }
    }

    public static final class CapabilityScope implements AutoCloseable {

        private final Capability<IItemHandler> prevItemCap = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
        private final Capability<IFluidHandler> prevFluidCap = CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY;
        private final int prevItemMin = ConfigHolder.machines.ldItemPipeMinDistance;
        private final int prevFluidMin = ConfigHolder.machines.ldFluidPipeMinDistance;

        @SuppressWarnings("unchecked")
        public CapabilityScope() {
            if (CapabilityItemHandler.ITEM_HANDLER_CAPABILITY == null) {
                CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
            }
            if (CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY == null) {
                CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
            }
            ConfigHolder.machines.ldItemPipeMinDistance = 0;
            ConfigHolder.machines.ldFluidPipeMinDistance = 0;
        }

        @Override
        public void close() {
            CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = this.prevItemCap;
            CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = this.prevFluidCap;
            ConfigHolder.machines.ldItemPipeMinDistance = this.prevItemMin;
            ConfigHolder.machines.ldFluidPipeMinDistance = this.prevFluidMin;
        }
    }
}
