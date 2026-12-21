package gregtech.integration.opencomputers.values;

import gregtech.api.util.GTLog;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.util.Constants;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

final class CoverValueNbtHelper {

    private CoverValueNbtHelper() {}

    @NotNull
    static CoverRef createRef(@Nullable BlockPos pos, int dim, @Nullable EnumFacing side, @Nullable String coverName) {
        return new CoverRef(pos == null ? null : pos.toImmutable(), dim, side, coverName);
    }

    static void writeCoverRef(@NotNull NBTTagCompound nbt, @Nullable CoverRef ref) {
        if (ref == null) {
            return;
        }
        if (ref.pos != null) {
            nbt.setTag("pos", NBTUtil.createPosTag(ref.pos));
        }
        nbt.setInteger("dim", ref.dim);
        if (ref.side != null) {
            nbt.setInteger("side", ref.side.ordinal());
        }
        if (ref.coverName != null) {
            nbt.setString("name", ref.coverName);
        }
    }

    @NotNull
    static CoverRef readCoverRef(@NotNull NBTTagCompound nbt) {
        int dim = nbt.getInteger("dim");
        BlockPos pos = nbt.hasKey("pos", Constants.NBT.TAG_COMPOUND) ?
                NBTUtil.getPosFromTag(nbt.getCompoundTag("pos")).toImmutable() : null;
        EnumFacing side = nbt.hasKey("side", Constants.NBT.TAG_ANY_NUMERIC) ?
                parseSide(nbt.getInteger("side")) : null;
        String coverName = nbt.hasKey("name", Constants.NBT.TAG_STRING) ? nbt.getString("name") : null;
        return new CoverRef(pos, dim, side, coverName);
    }

    @Nullable
    static EnumFacing parseSide(int sideOrdinal) {
        EnumFacing[] values = EnumFacing.VALUES;
        if (sideOrdinal < 0 || sideOrdinal >= values.length) {
            GTLog.logger.error("Invalid EnumFacing ordinal {} while loading OpenComputers ValueCoverBehavior NBT",
                    sideOrdinal);
            return null;
        }
        return values[sideOrdinal];
    }

    static final class CoverRef {

        final BlockPos pos;
        final int dim;
        final EnumFacing side;
        final String coverName;

        CoverRef(@Nullable BlockPos pos, int dim, @Nullable EnumFacing side, @Nullable String coverName) {
            this.pos = pos;
            this.dim = dim;
            this.side = side;
            this.coverName = coverName;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof CoverRef other)) return false;
            return dim == other.dim &&
                    Objects.equals(pos, other.pos) &&
                    side == other.side &&
                    Objects.equals(coverName, other.coverName);
        }

        @Override
        public int hashCode() {
            return Objects.hash(pos, dim, side, coverName);
        }
    }
}
