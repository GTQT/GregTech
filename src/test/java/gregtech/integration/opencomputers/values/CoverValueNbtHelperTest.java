package gregtech.integration.opencomputers.values;

import gregtech.integration.opencomputers.values.CoverValueNbtHelper.CoverRef;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CoverValueNbtHelperTest {

    @Test
    void roundTripNbtPreservesAllFieldsForEveryFacing() {
        for (EnumFacing side : EnumFacing.VALUES) {
            BlockPos.MutableBlockPos mutablePos = new BlockPos.MutableBlockPos(10, 64, -20);
            CoverRef ref = CoverValueNbtHelper.createRef(mutablePos, -1, side, "gt_coverPump");
            mutablePos.setPos(999, 999, 999);

            NBTTagCompound nbt = new NBTTagCompound();
            CoverValueNbtHelper.writeCoverRef(nbt, ref);
            CoverRef loaded = CoverValueNbtHelper.readCoverRef(nbt);

            assertEquals(new BlockPos(10, 64, -20), loaded.pos);
            assertEquals(-1, loaded.dim);
            assertEquals(side, loaded.side);
            assertEquals("gt_coverPump", loaded.coverName);
            assertEquals(ref, loaded);
            assertEquals(ref.hashCode(), loaded.hashCode());
        }
    }

    @Test
    void invalidSideAndMissingFieldsAreHandledSafely() {
        assertNull(CoverValueNbtHelper.parseSide(-1));
        assertNull(CoverValueNbtHelper.parseSide(6));

        NBTTagCompound corrupt = new NBTTagCompound();
        corrupt.setInteger("dim", 1);
        corrupt.setInteger("side", 99);
        corrupt.setString("name", "gt_coverBehavior");
        CoverRef loaded = CoverValueNbtHelper.readCoverRef(corrupt);

        assertNull(loaded.pos);
        assertNull(loaded.side);
        assertEquals(1, loaded.dim);
        assertEquals("gt_coverBehavior", loaded.coverName);

        NBTTagCompound empty = new NBTTagCompound();
        CoverValueNbtHelper.writeCoverRef(empty, null);
        CoverRef nullRef = CoverValueNbtHelper.createRef(null, 2, null, null);
        CoverValueNbtHelper.writeCoverRef(empty, nullRef);
        CoverRef reloaded = CoverValueNbtHelper.readCoverRef(empty);
        assertNull(reloaded.pos);
        assertNull(reloaded.side);
        assertNull(reloaded.coverName);
        assertEquals(2, reloaded.dim);
        assertEquals(nullRef, reloaded);
    }

    @Test
    void coverRefEqualsAndHashCodeDistinguishEveryField() {
        CoverRef base = CoverValueNbtHelper.createRef(new BlockPos(1, 2, 3), 0, EnumFacing.NORTH, "a");

        assertEquals(base, base);
        assertNotEquals(base, "not_a_ref");
        assertNotEquals(base, CoverValueNbtHelper.createRef(new BlockPos(1, 2, 4), 0, EnumFacing.NORTH, "a"));
        assertNotEquals(base, CoverValueNbtHelper.createRef(new BlockPos(1, 2, 3), 1, EnumFacing.NORTH, "a"));
        assertNotEquals(base, CoverValueNbtHelper.createRef(new BlockPos(1, 2, 3), 0, EnumFacing.SOUTH, "a"));
        CoverRef otherName = CoverValueNbtHelper.createRef(new BlockPos(1, 2, 3), 0, EnumFacing.NORTH, "b");
        assertNotEquals(base, otherName);
        assertNotEquals(base.hashCode(), otherName.hashCode());
    }
}
