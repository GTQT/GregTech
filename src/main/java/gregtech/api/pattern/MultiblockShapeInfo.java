package gregtech.api.pattern;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.util.BlockInfo;
import gregtech.api.util.RelativeDirection;

import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

import static gregtech.api.util.RelativeDirection.DOWN;
import static gregtech.api.util.RelativeDirection.FRONT;
import static gregtech.api.util.RelativeDirection.RIGHT;

public class MultiblockShapeInfo {

    /** {@code [x][y][z]} */
    private final BlockInfo[][][] blocks;

    public MultiblockShapeInfo(BlockInfo[][][] blocks) {
        this.blocks = blocks;
    }

    /**
     * @return the blocks in an array of format: {@code [x][y][z]}
     */
    public BlockInfo[][][] getBlocks() {
        return blocks;
    }

    public static Builder builder() {
        return builder(RIGHT, DOWN, FRONT);
    }

    public static Builder builder(@NotNull RelativeDirection... structureDir) {
        if (structureDir.length != 3) throw new IllegalArgumentException("Must have exactly 3 directions!");
        return new Builder(structureDir[0], structureDir[1], structureDir[2]);
    }

    public static class Builder {

        private final RelativeDirection[] structureDir = new RelativeDirection[3];

        private List<String[]> shape = new ArrayList<>();
        private Map<Character, BlockInfo> symbolMap = new HashMap<>();

        // Public construction must go through {@link #builder(RelativeDirection...)} so the
        // axis-validation invariant is enforced in one place.
        Builder(@NotNull RelativeDirection one, @NotNull RelativeDirection two,
                @NotNull RelativeDirection three) {
            this.structureDir[0] = Objects.requireNonNull(one);
            this.structureDir[1] = Objects.requireNonNull(two);
            this.structureDir[2] = Objects.requireNonNull(three);
            StructureShapeGeometryHelper.validateOrthogonalDirections(one, two, three);
        }

        public Builder aisle(String... data) {
            this.shape.add(data);
            return this;
        }

        public Builder where(char symbol, BlockInfo value) {
            this.symbolMap.put(symbol, value == null ? BlockInfo.EMPTY : value);
            return this;
        }

        public Builder where(char symbol, IBlockState blockState) {
            return where(symbol, new BlockInfo(blockState));
        }

        public Builder where(char symbol, IBlockState blockState, TileEntity tileEntity) {
            return where(symbol, new BlockInfo(blockState, tileEntity));
        }

        public Builder where(char symbol, MetaTileEntity tileEntity, EnumFacing frontSide) {
            Objects.requireNonNull(tileEntity, "tileEntity must not be null");
            MetaTileEntityHolder holder = new MetaTileEntityHolder();
            holder.setMetaTileEntity(tileEntity);
            MetaTileEntity stored = holder.getMetaTileEntity();
            if (stored != null) {
                stored.onPlacement();
                stored.setFrontFacing(frontSide);
            }
            return where(symbol, new BlockInfo(tileEntity.getBlock().getDefaultState(), holder));
        }

        /**
         * @param partSupplier Should supply either a MetaTileEntity or an IBlockState.
         */
        public Builder where(char symbol, Supplier<?> partSupplier, EnumFacing frontSideIfTE) {
            Objects.requireNonNull(partSupplier, "partSupplier must not be null");
            Object part = partSupplier.get();
            if (part instanceof IBlockState) {
                return where(symbol, (IBlockState) part);
            } else if (part instanceof MetaTileEntity) {
                return where(symbol, (MetaTileEntity) part, frontSideIfTE);
            } else throw new IllegalArgumentException(
                    "Supplier must supply either a MetaTileEntity or an IBlockState! Actual: "
                            + (part == null ? "null" : part.getClass()));
        }

        @NotNull
        private BlockInfo[][][] bakeArray() {
            int[] dims = StructureShapeGeometryHelper.validateRectangularShape(
                    shape.toArray(new String[0][]));
            final int maxX = dims[0];
            final int maxY = dims[1];
            final int maxZ = dims[2];

            BlockPos end = RelativeDirection.setActualRelativeOffset(maxX, maxY, maxZ, EnumFacing.SOUTH, EnumFacing.UP,
                    true, structureDir);
            int[] addArr = StructureShapeGeometryHelper.computeAdditionOffset(end.getX(), end.getY(), end.getZ());
            int[] boundArr = StructureShapeGeometryHelper.computeBoundExtents(end.getX(), end.getY(), end.getZ());
            BlockPos addition = new BlockPos(addArr[0], addArr[1], addArr[2]);
            BlockInfo[][][] blockInfos = new BlockInfo[boundArr[0]][boundArr[1]][boundArr[2]];
            for (int z = 0; z < maxZ; z++) {
                String[] aisleEntry = shape.get(z);
                for (int y = 0; y < maxY; y++) {
                    String columnEntry = aisleEntry[y];
                    for (int x = 0; x < maxX; x++) {
                        BlockInfo info = symbolMap.getOrDefault(columnEntry.charAt(x), BlockInfo.EMPTY);
                        if (info == null) {
                            info = BlockInfo.EMPTY;
                        }
                        TileEntity tileEntity = info.getTileEntity();
                        if (tileEntity instanceof MetaTileEntityHolder holder) {
                            final MetaTileEntity mte = holder.getMetaTileEntity();
                            if (mte != null) {
                                holder = new MetaTileEntityHolder();
                                holder.setMetaTileEntity(mte);
                                holder.getMetaTileEntity().onPlacement();
                                holder.getMetaTileEntity().setFrontFacing(mte.getFrontFacing());
                                info = new BlockInfo(info.getBlockState(), holder);
                            }
                        } else if (tileEntity != null) {
                            info = new BlockInfo(info.getBlockState(), tileEntity);
                        }
                        BlockPos pos = RelativeDirection.setActualRelativeOffset(x, y, z, EnumFacing.SOUTH,
                                EnumFacing.UP, true, structureDir).add(addition);
                        blockInfos[pos.getX()][pos.getY()][pos.getZ()] = info;
                    }
                }
            }
            return blockInfos;
        }

        public MultiblockShapeInfo build() {
            return new MultiblockShapeInfo(bakeArray());
        }
    }
}
