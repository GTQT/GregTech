package gregtech.api.pipenet.longdist;

import gregtech.api.items.toolitem.ToolClasses;
import gregtech.api.util.world.ChunkUnloadChecks;
import gregtech.common.creativetab.GTCreativeTabs;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class BlockLongDistancePipe extends Block implements ILDNetworkPart {

    interface PlacementAccess {

        boolean isChunkAvailable(BlockPos pos);

        @Nullable
        ILDNetworkPart getNetworkPart(BlockPos pos);

        @Nullable
        ILDEndpoint getEndpoint(BlockPos pos);

        @Nullable
        LongDistanceNetwork getNetwork(BlockPos pos);

        @NotNull
        LongDistanceNetwork createNetwork(LongDistancePipeType type);
    }

    private final LongDistancePipeType pipeType;

    public BlockLongDistancePipe(LongDistancePipeType pipeType) {
        super(Material.IRON);
        this.pipeType = pipeType;
        setTranslationKey("long_distance_" + pipeType.getName() + "_pipeline");
        setCreativeTab(GTCreativeTabs.TAB_GREGTECH);
        setHarvestLevel(ToolClasses.WRENCH, 1);
        setHardness(2f);
        setResistance(10f);
    }

    @Override
    public void onBlockPlacedBy(@NotNull World worldIn, @NotNull BlockPos pos, @NotNull IBlockState state,
                                @NotNull EntityLivingBase placer, @NotNull ItemStack stack) {
        super.onBlockPlacedBy(worldIn, pos, state, placer, stack);
        if (worldIn.isRemote) return;
        placePipe(this.pipeType, pos, new PlacementAccess() {

            @Override
            public boolean isChunkAvailable(BlockPos neighborPos) {
                return ChunkUnloadChecks.isBlockActiveAndLoaded(worldIn, neighborPos) &&
                        worldIn.isChunkGeneratedAt(neighborPos.getX() >> 4, neighborPos.getZ() >> 4);
            }

            @Override
            public @Nullable ILDNetworkPart getNetworkPart(BlockPos neighborPos) {
                IBlockState neighborState = worldIn.getBlockState(neighborPos);
                return ILDNetworkPart.tryGet(worldIn, neighborPos, neighborState);
            }

            @Override
            public @Nullable ILDEndpoint getEndpoint(BlockPos neighborPos) {
                return ILDEndpoint.tryGet(worldIn, neighborPos);
            }

            @Override
            public @Nullable LongDistanceNetwork getNetwork(BlockPos neighborPos) {
                return LongDistanceNetwork.get(worldIn, neighborPos);
            }

            @Override
            public @NotNull LongDistanceNetwork createNetwork(LongDistancePipeType type) {
                return type.createNetwork(worldIn);
            }
        });
    }

    static void placePipe(LongDistancePipeType pipeType, BlockPos pos, PlacementAccess access) {
        List<LongDistanceNetwork> networks = new ArrayList<>();
        List<ILDEndpoint> endpoints = new ArrayList<>();
        List<ILDEndpoint> conflicts = new ArrayList<>();
        boolean rebuild = false;
        BlockPos.PooledMutableBlockPos offsetPos = BlockPos.PooledMutableBlockPos.retain();
        try {
            for (EnumFacing facing : EnumFacing.VALUES) {
                offsetPos.setPos(pos).move(facing);
                if (!access.isChunkAvailable(offsetPos)) {
                    LongDistanceNetwork saved = access.getNetwork(offsetPos);
                    if (saved != null && saved.getPipeType() == pipeType && saved.isPipeAt(offsetPos) &&
                            !networks.contains(saved)) {
                        networks.add(saved);
                    }
                    continue;
                }
                ILDNetworkPart networkPart = access.getNetworkPart(offsetPos);
                if (!pipeType.isValidPart(networkPart)) {
                    continue;
                }
                ILDEndpoint endpoint = access.getEndpoint(offsetPos);
                if (endpoint != null) {
                    if (endpoint.getFrontFacing().getAxis() != facing.getAxis()) {
                        continue;
                    }
                    if (hasPipe(pipeType, access, offsetPos.offset(facing))) {
                        conflicts.add(endpoint);
                        continue;
                    }
                    endpoints.add(endpoint);
                }
                LongDistanceNetwork network = access.getNetwork(offsetPos);
                if (network == null) {
                    rebuild = true;
                    continue;
                }
                if (!network.getPipeType().isValidPart(networkPart)) {
                    throw new IllegalStateException("NetworkPart " + networkPart + " pipeType " +
                            networkPart.getPipeType() + " is not valid for network type " + network.getPipeType());
                }
                if ((endpoint == null || network.getTotalSize() == 1) && !networks.contains(network)) {
                    networks.add(network);
                }
            }
        } finally {
            offsetPos.release();
        }
        if (rebuild) {
            access.createNetwork(pipeType).recalculateNetwork(Collections.singleton(pos));
        } else {
            LongDistanceNetwork main = networks.isEmpty() ? access.createNetwork(pipeType) : networks.get(0);
            main.onPlacePipe(pos);
            for (int i = 1; i < networks.size(); i++) {
                main.mergePipeNet(networks.get(i));
            }
        }
        for (ILDEndpoint endpoint : conflicts) {
            endpoint.invalidateLink();
            LongDistanceNetwork network = access.getNetwork(endpoint.pos());
            if (network != null) {
                network.detachEndpointFromSavedTopology(endpoint);
            }
            if (endpoint.getIoType() != ILDEndpoint.IOType.NONE) {
                endpoint.setIoType(ILDEndpoint.IOType.NONE);
                endpoint.markAsDirty();
            }
        }
        for (ILDEndpoint endpoint : endpoints) {
            EnumFacing front = endpoint.getFrontFacing();
            endpoint.onNeighborChanged(pos.equals(endpoint.pos().offset(front)) ? front : front.getOpposite());
        }
    }

    private static boolean hasPipe(LongDistancePipeType pipeType, PlacementAccess access, BlockPos pos) {
        if (access.isChunkAvailable(pos)) {
            ILDNetworkPart part = access.getNetworkPart(pos);
            return !(part instanceof ILDEndpoint) && pipeType.isValidPart(part);
        }
        LongDistanceNetwork saved = access.getNetwork(pos);
        return saved != null && saved.getPipeType() == pipeType && saved.isPipeAt(pos);
    }

    @Override
    public void breakBlock(@NotNull World worldIn, @NotNull BlockPos pos, @NotNull IBlockState state) {
        super.breakBlock(worldIn, pos, state);
        if (worldIn.isRemote) return;
        LongDistanceNetwork network = LongDistanceNetwork.get(worldIn, pos);
        if (network != null) {
            network.onRemovePipe(pos);
        }
    }

    @Override
    public void getSubBlocks(@NotNull CreativeTabs itemIn, @NotNull NonNullList<ItemStack> items) {
        if (itemIn == GTCreativeTabs.TAB_GREGTECH) {
            items.add(new ItemStack(this));
        }
    }

    @Override
    public boolean canCreatureSpawn(@NotNull IBlockState state, @NotNull IBlockAccess world, @NotNull BlockPos pos,
                                    @NotNull EntityLiving.SpawnPlacementType type) {
        return false;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(@NotNull ItemStack stack, @Nullable World worldIn, @NotNull List<String> tooltip,
                               @NotNull ITooltipFlag flagIn) {
        super.addInformation(stack, worldIn, tooltip, flagIn);
        tooltip.add(I18n.format("gregtech.block.tooltip.no_mob_spawning"));
    }

    public @NotNull LongDistancePipeType getPipeType() {
        return pipeType;
    }
}
