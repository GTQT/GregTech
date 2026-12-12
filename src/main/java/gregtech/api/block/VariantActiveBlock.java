package gregtech.api.block;

import gregtech.api.util.Mods;
import gregtech.client.model.ActiveVariantBlockBakedModel;
import gregtech.client.utils.BloomEffectUtil;
import gregtech.common.ConfigHolder;

import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.item.Item;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.common.property.ExtendedBlockState;
import net.minecraftforge.common.property.IExtendedBlockState;
import net.minecraftforge.common.property.IUnlistedProperty;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.HashMultiset;
import com.google.common.collect.Multiset;
import com.google.common.collect.SetMultimap;
import it.unimi.dsi.fastutil.ints.Int2ObjectArrayMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import org.jetbrains.annotations.NotNull;
import team.chisel.ctm.client.state.CTMExtendedState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.stream.Collectors;

public abstract class VariantActiveBlock<T extends IStringSerializable & Comparable<T>> extends VariantBlock<T> {

    private static final Int2ObjectMap<ActiveCasings> ACTIVE_CASINGS = new Int2ObjectOpenHashMap<>();
    private static final ReadWriteLock ACTIVE_BLOCKS_LOCK = new ReentrantReadWriteLock();

    private static final class ActiveCasings {

        // Index by the controller's chunk, since its casings can extend into other chunks.
        final Long2ObjectOpenHashMap<SetMultimap<BlockPos, BlockPos>> byChunk = new Long2ObjectOpenHashMap<>();
        final Multiset<BlockPos> ownersPerCasing = HashMultiset.create();

        boolean set(BlockPos controller, BlockPos casing, boolean active) {
            long chunk = ChunkPos.asLong(controller.getX() >> 4, controller.getZ() >> 4);
            SetMultimap<BlockPos, BlockPos> positions = byChunk.get(chunk);
            if (active) {
                if (positions == null) {
                    positions = HashMultimap.create();
                    byChunk.put(chunk, positions);
                }
                BlockPos key = casing.toImmutable();
                return positions.put(controller.toImmutable(), key) && ownersPerCasing.add(key, 1) == 0;
            }
            if (positions == null || !positions.remove(controller, casing)) return false;
            if (positions.isEmpty()) byChunk.remove(chunk);
            return ownersPerCasing.remove(casing, 1) == 1;
        }

        List<BlockPos> removeChunk(long chunk) {
            SetMultimap<BlockPos, BlockPos> positions = byChunk.remove(chunk);
            if (positions == null) return Collections.emptyList();
            List<BlockPos> extinguished = new ArrayList<>();
            for (BlockPos pos : positions.values()) {
                if (ownersPerCasing.remove(pos, 1) == 1) extinguished.add(pos);
            }
            return extinguished;
        }
    }

    public static final PropertyBool ACTIVE_DEPRECATED = PropertyBool.create("active");
    public static final UnlistedBooleanProperty ACTIVE = new UnlistedBooleanProperty("active");

    public static boolean isBlockActive(int dimension, BlockPos pos) {
        ACTIVE_BLOCKS_LOCK.readLock().lock();
        try {
            ActiveCasings casings = ACTIVE_CASINGS.get(dimension);
            return casings != null && casings.ownersPerCasing.contains(pos);
        } finally {
            ACTIVE_BLOCKS_LOCK.readLock().unlock();
        }
    }

    public static void setBlockActive(int dimension, BlockPos pos, boolean active) {
        setBlockActive(dimension, pos, active, pos);
    }

    public static void setBlockActive(int dimension, BlockPos pos, boolean active, BlockPos controller) {
        updateBlockActive(dimension, pos, active, controller);
    }

    /** Returns true only when the first controller lights the casing or the last one turns it off. */
    public static boolean updateBlockActive(int dimension, BlockPos pos, boolean active, BlockPos controller) {
        ACTIVE_BLOCKS_LOCK.writeLock().lock();
        try {
            ActiveCasings casings = ACTIVE_CASINGS.get(dimension);
            if (casings == null) {
                if (!active) return false;
                casings = new ActiveCasings();
                ACTIVE_CASINGS.put(dimension, casings);
            }
            boolean changed = casings.set(controller, pos, active);
            if (casings.byChunk.isEmpty()) ACTIVE_CASINGS.remove(dimension);
            return changed;
        } finally {
            ACTIVE_BLOCKS_LOCK.writeLock().unlock();
        }
    }

    /** Returns only casings that lost their last active controller. Refresh them outside the render lock. */
    public static List<BlockPos> clearControllersInChunk(int dimension, int chunkX, int chunkZ) {
        ACTIVE_BLOCKS_LOCK.writeLock().lock();
        try {
            ActiveCasings casings = ACTIVE_CASINGS.get(dimension);
            if (casings == null) return Collections.emptyList();
            List<BlockPos> changed = casings.removeChunk(ChunkPos.asLong(chunkX, chunkZ));
            if (casings.byChunk.isEmpty()) ACTIVE_CASINGS.remove(dimension);
            return changed;
        } finally {
            ACTIVE_BLOCKS_LOCK.writeLock().unlock();
        }
    }

    public static void clearActiveBlocks(int dimension) {
        ACTIVE_BLOCKS_LOCK.writeLock().lock();
        try {
            ACTIVE_CASINGS.remove(dimension);
        } finally {
            ACTIVE_BLOCKS_LOCK.writeLock().unlock();
        }
    }

    public VariantActiveBlock(Material materialIn) {
        super(materialIn);
    }

    @Override
    public IBlockState getState(T variant) {
        return super.getState(variant).withProperty(ACTIVE_DEPRECATED, false);
    }

    @Override
    @SuppressWarnings("deprecation")
    protected boolean canSilkHarvest() {
        return false;
    }

    @NotNull
    @Override
    public BlockRenderLayer getRenderLayer() {
        return getRenderLayer(VALUES[0]);
    }

    @NotNull
    public BlockRenderLayer getRenderLayer(T value) {
        return BlockRenderLayer.CUTOUT;
    }

    @Override
    public boolean canRenderInLayer(@NotNull IBlockState state, @NotNull BlockRenderLayer layer) {
        return layer == getRenderLayer(getState(state)) ||
                layer == BloomEffectUtil.getEffectiveBloomLayer(isBloomEnabled(getState(state)));
    }

    @NotNull
    @Override
    public IBlockState getStateFromMeta(int meta) {
        return super.getStateFromMeta(meta).withProperty(ACTIVE_DEPRECATED, false);
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        // Active state is render-only and is restored through getExtendedState();
        // storing it in metadata limits active variant blocks to 8 variants.
        return super.getMetaFromState(state);
    }

    @NotNull
    @Override
    protected BlockStateContainer createBlockState() {
        super.createBlockState();
        return new ExtendedBlockState(this,
                new IProperty[] { VARIANT, ACTIVE_DEPRECATED },
                new IUnlistedProperty[] { ACTIVE });
    }

    @NotNull
    @Override
    public IExtendedBlockState getExtendedState(@NotNull IBlockState state, @NotNull IBlockAccess world,
                                                @NotNull BlockPos pos) {
        IExtendedBlockState ext = ((IExtendedBlockState) state)
                .withProperty(ACTIVE, Minecraft.getMinecraft().world != null &&
                        isBlockActive(Minecraft.getMinecraft().world.provider.getDimension(), pos));

        if (Mods.CTM.isModLoaded()) {
            // if the Connected Textures Mod is loaded we wrap our IExtendedBlockState with their wrapper,
            // so that the CTM renderer can render the block properly.
            return new CTMExtendedState(ext, world, pos);
        }
        return ext;
    }

    @SideOnly(Side.CLIENT)
    public void onModelRegister() {
        Int2ObjectMap<ModelResourceLocation> models = new Int2ObjectArrayMap<>();
        for (T value : VALUES) {
            int index = VARIANT.getIndexOf(value);
            ModelResourceLocation inactiveModel = model(false, value);
            ModelResourceLocation activeModel = model(true, value);

            ActiveVariantBlockBakedModel model = new ActiveVariantBlockBakedModel(inactiveModel, activeModel,
                    () -> isBloomEnabled(value));
            models.put(index, model.getModelLocation());

            Item item = Item.getItemFromBlock(this);
            ModelLoader.setCustomModelResourceLocation(item, index, inactiveModel);
            ModelLoader.registerItemVariants(item, activeModel);
        }
        ModelLoader.setCustomStateMapper(this,
                b -> b.getBlockState().getValidStates().stream().collect(Collectors.toMap(
                        s -> s,
                        s -> models.get(s.getValue(VARIANT)))));
    }

    private ModelResourceLocation model(boolean active, T variant) {
        return new ModelResourceLocation(
                Objects.requireNonNull(getRegistryName()),
                "active=" + active + ",variant=" + variant.getName());
    }

    @SideOnly(Side.CLIENT)
    public boolean isBloomEnabled(T value) {
        return ConfigHolder.client.machinesEmissiveTextures;
    }
}
