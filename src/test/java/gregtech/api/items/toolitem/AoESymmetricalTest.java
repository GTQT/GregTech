package gregtech.api.items.toolitem.aoe;

import gregtech.api.items.toolitem.ToolHelper;

import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AoESymmetricalTest {

    @Test
    void ofRejectsNegativeDimensionsAndReusesNoneSingleton() {
        assertSame(AoESymmetrical.none(), AoESymmetrical.of(0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> AoESymmetrical.of(-1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> AoESymmetrical.of(0, -1, 0));
        assertThrows(IllegalArgumentException.class, () -> AoESymmetrical.of(0, 0, -1));
        AoESymmetrical def = AoESymmetrical.of(1, 2, 3);
        assertEquals(1, def.column);
        assertEquals(2, def.row);
        assertEquals(3, def.layer);
    }

    @Test
    void readMaxClampsNegativeValuesAndReturnsNoneWhenZero() {
        NBTTagCompound tag = new NBTTagCompound();
        assertSame(AoESymmetrical.none(), AoESymmetrical.readMax(tag));
        tag.setInteger(ToolHelper.MAX_AOE_COLUMN_KEY, -5);
        tag.setInteger(ToolHelper.MAX_AOE_ROW_KEY, 0);
        tag.setInteger(ToolHelper.MAX_AOE_LAYER_KEY, -2);
        assertSame(AoESymmetrical.none(), AoESymmetrical.readMax(tag));
        tag.setInteger(ToolHelper.MAX_AOE_COLUMN_KEY, 4);
        tag.setInteger(ToolHelper.MAX_AOE_ROW_KEY, 2);
        tag.setInteger(ToolHelper.MAX_AOE_LAYER_KEY, 1);
        AoESymmetrical max = AoESymmetrical.readMax(tag);
        assertEquals(4, max.column);
        assertEquals(2, max.row);
        assertEquals(1, max.layer);
    }

    @Test
    void readClampsAgainstMaxAndHandlesNullDefault() {
        AoESymmetrical max = AoESymmetrical.of(2, 3, 1);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger(ToolHelper.AOE_COLUMN_KEY, 9);
        tag.setInteger(ToolHelper.AOE_ROW_KEY, -4);
        AoESymmetrical read = AoESymmetrical.read(tag, max);
        assertEquals(2, read.column);
        assertEquals(0, read.row);
        assertEquals(1, read.layer);
        assertEquals(2, tag.getInteger(ToolHelper.AOE_COLUMN_KEY));
        assertEquals(0, tag.getInteger(ToolHelper.AOE_ROW_KEY));
        assertEquals(1, tag.getInteger(ToolHelper.AOE_LAYER_KEY));
        assertSame(AoESymmetrical.none(), AoESymmetrical.read(new NBTTagCompound(), null));
    }

    @Test
    void setIncreaseAndDecreaseClampWithoutOverflow() {
        AoESymmetrical max = AoESymmetrical.of(2, 2, 1);
        NBTTagCompound tag = new NBTTagCompound();
        assertEquals(2, AoESymmetrical.getColumn(tag, max));
        assertEquals(2, AoESymmetrical.getRow(tag, max));
        assertEquals(1, AoESymmetrical.getLayer(tag, max));
        tag.setInteger(ToolHelper.AOE_COLUMN_KEY, Integer.MAX_VALUE);
        AoESymmetrical.increaseColumn(tag, max);
        assertEquals(2, AoESymmetrical.getColumn(tag, max));
        AoESymmetrical.setRow(tag, 0, max);
        AoESymmetrical.decreaseRow(tag, max);
        assertEquals(0, AoESymmetrical.getRow(tag, max));
        AoESymmetrical.decreaseLayer(tag, max);
        assertEquals(0, AoESymmetrical.getLayer(tag, max));
        AoESymmetrical.increaseLayer(tag, max);
        assertEquals(1, AoESymmetrical.getLayer(tag, max));
        AoESymmetrical.increaseRow(tag, max);
        assertEquals(1, AoESymmetrical.getRow(tag, max));
        AoESymmetrical.decreaseColumn(tag, max);
        assertEquals(1, AoESymmetrical.getColumn(tag, max));
    }

    @Test
    void singleAxisDimensionsPreserveValuesAndReadClampsExplicitLayer() {
        AoESymmetrical rowOnly = AoESymmetrical.of(0, 2, 0);
        AoESymmetrical layerOnly = AoESymmetrical.of(0, 0, 1);
        assertEquals(2, rowOnly.row);
        assertEquals(1, layerOnly.layer);

        NBTTagCompound rowMaxTag = new NBTTagCompound();
        rowMaxTag.setInteger(ToolHelper.MAX_AOE_ROW_KEY, 2);
        assertEquals(2, AoESymmetrical.readMax(rowMaxTag).row);
        NBTTagCompound layerMaxTag = new NBTTagCompound();
        layerMaxTag.setInteger(ToolHelper.MAX_AOE_LAYER_KEY, 1);
        assertEquals(1, AoESymmetrical.readMax(layerMaxTag).layer);

        NBTTagCompound readTag = new NBTTagCompound();
        readTag.setInteger(ToolHelper.AOE_LAYER_KEY, 5);
        AoESymmetrical readLayer = AoESymmetrical.read(readTag, layerOnly);
        assertEquals(0, readLayer.column);
        assertEquals(0, readLayer.row);
        assertEquals(1, readLayer.layer);
        assertEquals(1, readTag.getInteger(ToolHelper.AOE_LAYER_KEY));
        assertEquals(2, AoESymmetrical.read(new NBTTagCompound(), rowOnly).row);
        assertSame(AoESymmetrical.none(), AoESymmetrical.read(readZeroTag(), rowOnly));
    }

    private static NBTTagCompound readZeroTag() {
        NBTTagCompound zero = new NBTTagCompound();
        zero.setInteger(ToolHelper.AOE_COLUMN_KEY, 0);
        zero.setInteger(ToolHelper.AOE_ROW_KEY, 0);
        zero.setInteger(ToolHelper.AOE_LAYER_KEY, 0);
        return zero;
    }
}
