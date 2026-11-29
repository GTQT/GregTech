package gregtech.api.recipes.ingredients.nbtmatch;

import gregtech.api.util.GTLog;

import net.minecraft.nbt.NBTBase;

import java.util.List;
import java.util.Objects;

public class ListNBTCondition extends NBTCondition {

    public static ListNBTCondition create(NBTTagType listTagType, String nbtKey, List<NBTBase> value) {
        return new ListNBTCondition(listTagType, nbtKey, value);
    }

    public final NBTTagType listTagType;

    protected ListNBTCondition(NBTTagType listTagType, String nbtKey, Object value) {
        super(NBTTagType.LIST, nbtKey, value);
        this.listTagType = listTagType;
        if (listTagType == null) {
            GTLog.logger.error("ListNBTCondition must not have null parameters.", new Throwable());
        }
    }

    @Override
    public String toString() {
        return nbtKey + " (type " + listTagType + ") :" + value;
    }

    @Override
    public int hashCode() {
        return 31 * super.hashCode() + Objects.hashCode(listTagType);
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) {
            return true;
        }
        if (obj == null || getClass() != obj.getClass()) {
            return false;
        }
        ListNBTCondition o = (ListNBTCondition) obj;
        return super.equals(o) && this.listTagType == o.listTagType;
    }
}
