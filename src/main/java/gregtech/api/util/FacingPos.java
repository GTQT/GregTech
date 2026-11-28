package gregtech.api.util;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import java.util.Objects;

public class FacingPos {

    private final BlockPos pos;
    private final EnumFacing facing;
    private final int hashCode;

    public FacingPos(BlockPos pos, EnumFacing facing) {
        this.pos = pos != null ? pos.toImmutable() : null;
        this.facing = facing;
        this.hashCode = 31 * (this.pos == null ? 0 : this.pos.hashCode()) + (facing == null ? 0 : facing.hashCode());
    }

    public EnumFacing getFacing() {
        return facing;
    }

    public BlockPos getPos() {
        return pos;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        FacingPos facingPos = (FacingPos) o;
        return Objects.equals(pos, facingPos.pos) && facing == facingPos.facing;
    }

    @Override
    public int hashCode() {
        return hashCode;
    }
}
