package gregtech.api.items.toolitem.aoe;

import gregtech.api.items.toolitem.ToolHelper;
import gregtech.api.items.toolitem.ToolStatMath;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.Constants;

import com.google.common.base.Preconditions;
import org.jetbrains.annotations.Nullable;

public class AoESymmetrical {

    private static final AoESymmetrical NONE = new AoESymmetrical();

    public static AoESymmetrical readMax(NBTTagCompound tag) {
        int column = 0, row = 0, layer = 0;
        if (tag.hasKey(ToolHelper.MAX_AOE_COLUMN_KEY, Constants.NBT.TAG_INT)) {
            column = ToolStatMath.clampAoE(tag.getInteger(ToolHelper.MAX_AOE_COLUMN_KEY), Integer.MAX_VALUE);
        }
        if (tag.hasKey(ToolHelper.MAX_AOE_ROW_KEY, Constants.NBT.TAG_INT)) {
            row = ToolStatMath.clampAoE(tag.getInteger(ToolHelper.MAX_AOE_ROW_KEY), Integer.MAX_VALUE);
        }
        if (tag.hasKey(ToolHelper.MAX_AOE_LAYER_KEY, Constants.NBT.TAG_INT)) {
            layer = ToolStatMath.clampAoE(tag.getInteger(ToolHelper.MAX_AOE_LAYER_KEY), Integer.MAX_VALUE);
        }
        return column == 0 && row == 0 && layer == 0 ? NONE : new AoESymmetrical(column, row, layer);
    }

    public static AoESymmetrical read(NBTTagCompound tag, @Nullable AoESymmetrical defaultDefinition) {
        int maxCol = defaultDefinition == null ? Integer.MAX_VALUE : defaultDefinition.column;
        int maxRow = defaultDefinition == null ? Integer.MAX_VALUE : defaultDefinition.row;
        int maxLayer = defaultDefinition == null ? Integer.MAX_VALUE : defaultDefinition.layer;
        int column = tag.hasKey(ToolHelper.AOE_COLUMN_KEY, Constants.NBT.TAG_INT) ?
                ToolStatMath.clampAoE(tag.getInteger(ToolHelper.AOE_COLUMN_KEY), maxCol) :
                (defaultDefinition == null ? 0 : defaultDefinition.column);
        int row = tag.hasKey(ToolHelper.AOE_ROW_KEY, Constants.NBT.TAG_INT) ?
                ToolStatMath.clampAoE(tag.getInteger(ToolHelper.AOE_ROW_KEY), maxRow) :
                (defaultDefinition == null ? 0 : defaultDefinition.row);
        int layer = tag.hasKey(ToolHelper.AOE_LAYER_KEY, Constants.NBT.TAG_INT) ?
                ToolStatMath.clampAoE(tag.getInteger(ToolHelper.AOE_LAYER_KEY), maxLayer) :
                (defaultDefinition == null ? 0 : defaultDefinition.layer);
        if (column == 0 && row == 0 && layer == 0) {
            return NONE;
        }
        tag.setInteger(ToolHelper.AOE_COLUMN_KEY, column);
        tag.setInteger(ToolHelper.AOE_ROW_KEY, row);
        tag.setInteger(ToolHelper.AOE_LAYER_KEY, layer);
        return new AoESymmetrical(column, row, layer);
    }

    public static int getColumn(NBTTagCompound tag, AoESymmetrical defaultDefinition) {
        if (tag.hasKey(ToolHelper.AOE_COLUMN_KEY, Constants.NBT.TAG_INT)) {
            return tag.getInteger(ToolHelper.AOE_COLUMN_KEY);
        }
        return defaultDefinition.column;
    }

    public static int getRow(NBTTagCompound tag, AoESymmetrical defaultDefinition) {
        if (tag.hasKey(ToolHelper.AOE_ROW_KEY, Constants.NBT.TAG_INT)) {
            return tag.getInteger(ToolHelper.AOE_ROW_KEY);
        }
        return defaultDefinition.row;
    }

    public static int getLayer(NBTTagCompound tag, AoESymmetrical defaultDefinition) {
        if (tag.hasKey(ToolHelper.AOE_LAYER_KEY, Constants.NBT.TAG_INT)) {
            return tag.getInteger(ToolHelper.AOE_LAYER_KEY);
        }
        return defaultDefinition.layer;
    }

    public static void setColumn(NBTTagCompound tag, int i, AoESymmetrical defaultDefinition) {
        tag.setInteger(ToolHelper.AOE_COLUMN_KEY, ToolStatMath.clampAoE(i, defaultDefinition.column));
    }

    public static void setRow(NBTTagCompound tag, int i, AoESymmetrical defaultDefinition) {
        tag.setInteger(ToolHelper.AOE_ROW_KEY, ToolStatMath.clampAoE(i, defaultDefinition.row));
    }

    public static void setLayer(NBTTagCompound tag, int i, AoESymmetrical defaultDefinition) {
        tag.setInteger(ToolHelper.AOE_LAYER_KEY, ToolStatMath.clampAoE(i, defaultDefinition.layer));
    }

    public static void increaseColumn(NBTTagCompound tag, AoESymmetrical defaultDefinition) {
        int currentColumn = getColumn(tag, defaultDefinition);
        setColumn(tag, ToolStatMath.increaseAoE(currentColumn, 1, defaultDefinition.column), defaultDefinition);
    }

    public static void increaseRow(NBTTagCompound tag, AoESymmetrical defaultDefinition) {
        int currentRow = getRow(tag, defaultDefinition);
        setRow(tag, ToolStatMath.increaseAoE(currentRow, 1, defaultDefinition.row), defaultDefinition);
    }

    public static void increaseLayer(NBTTagCompound tag, AoESymmetrical defaultDefinition) {
        int currentLayer = getLayer(tag, defaultDefinition);
        setLayer(tag, ToolStatMath.increaseAoE(currentLayer, 1, defaultDefinition.layer), defaultDefinition);
    }

    public static void decreaseColumn(NBTTagCompound tag, AoESymmetrical defaultDefinition) {
        int currentColumn = getColumn(tag, defaultDefinition);
        setColumn(tag, ToolStatMath.increaseAoE(currentColumn, -1, defaultDefinition.column), defaultDefinition);
    }

    public static void decreaseRow(NBTTagCompound tag, AoESymmetrical defaultDefinition) {
        int currentRow = getRow(tag, defaultDefinition);
        setRow(tag, ToolStatMath.increaseAoE(currentRow, -1, defaultDefinition.row), defaultDefinition);
    }

    public static void decreaseLayer(NBTTagCompound tag, AoESymmetrical defaultDefinition) {
        int currentLayer = getLayer(tag, defaultDefinition);
        setLayer(tag, ToolStatMath.increaseAoE(currentLayer, -1, defaultDefinition.layer), defaultDefinition);
    }

    public static AoESymmetrical none() {
        return NONE;
    }

    public static AoESymmetrical of(int column, int row, int layer) {
        Preconditions.checkArgument(column >= 0, "Height cannot be negative.");
        Preconditions.checkArgument(row >= 0, "Width cannot be negative.");
        Preconditions.checkArgument(layer >= 0, "Depth cannot be negative.");
        return column == 0 && row == 0 && layer == 0 ? NONE : new AoESymmetrical(column, row, layer);
    }

    public final int column, row, layer;

    private AoESymmetrical() {
        this.column = 0;
        this.row = 0;
        this.layer = 0;
    }

    private AoESymmetrical(int column, int row, int layer) {
        this.column = column;
        this.row = row;
        this.layer = layer;
    }
}
