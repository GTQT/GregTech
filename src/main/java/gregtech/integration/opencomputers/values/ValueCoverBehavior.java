package gregtech.integration.opencomputers.values;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.cover.Cover;
import gregtech.api.cover.CoverableView;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.FMLCommonHandler;

import li.cil.oc.api.machine.Arguments;
import li.cil.oc.api.machine.Callback;
import li.cil.oc.api.machine.Context;
import li.cil.oc.api.prefab.AbstractValue;

import java.util.Objects;

public class ValueCoverBehavior extends AbstractValue {

    private CoverValueNbtHelper.CoverRef ref;

    public final Object[] NULL_COVER = new Object[] { null, "Found no cover, this is an invalid object." };

    protected ValueCoverBehavior(Cover cover, EnumFacing side, String coverName) {
        this.ref = CoverValueNbtHelper.createRef(
                cover.getPos(), cover.getWorld().provider.getDimension(), side, coverName);
    }

    public ValueCoverBehavior(Cover coverBehavior, EnumFacing side) {
        this(coverBehavior, side, "gt_coverBehavior");
    }

    protected Cover getCover() {
        if (ref == null || ref.pos == null || ref.side == null) {
            return null;
        }
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server == null) {
            return null;
        }
        World world = server.getWorld(ref.dim);
        if (world == null || !world.isBlockLoaded(ref.pos)) {
            return null;
        }
        TileEntity te = world.getTileEntity(ref.pos);
        if (te instanceof IGregTechTileEntity) {
            CoverableView coverable = te.getCapability(GregtechTileCapabilities.CAPABILITY_COVER_HOLDER, null);
            if (coverable != null) {
                return coverable.getCoverAtSide(ref.side);
            }
        }
        return null;
    }

    @Callback(doc = "function():number --  Returns the side of the cover.")
    public Object[] getSide(final Context context, final Arguments args) {
        if (ref == null || ref.side == null) {
            return NULL_COVER;
        }
        return new Object[] { ref.side.ordinal() };
    }

    @Callback(doc = "function():string --  Returns the type name of the cover.")
    public Object[] getTypeName(final Context context, final Arguments args) {
        return new Object[] { ref != null ? ref.coverName : null };
    }

    @Callback(doc = "function():number --  Gets redstone signal output.")
    public final Object[] getRedstoneSignalOutput(final Context context, final Arguments args) {
        Cover cover = getCover();
        if (cover == null) {
            return NULL_COVER;
        }

        return new Object[] { cover.getRedstoneSignalOutput() };
    }

    @Callback(doc = "function():number --  Gets redstone signal input.")
    public final Object[] getRedstoneSignalInput(final Context context, final Arguments args) {
        Cover cover = getCover();
        if (cover == null) {
            return NULL_COVER;
        }

        return new Object[] { cover.getCoverableView().getInputRedstoneSignal(cover.getAttachedSide(), true) };
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof ValueCoverBehavior other)) return false;
        return Objects.equals(ref, other.ref);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(ref);
    }

    @Override
    public Object[] call(Context context, Arguments arguments) {
        return new Object[0];
    }

    @Override
    public void load(NBTTagCompound nbt) {
        ref = CoverValueNbtHelper.readCoverRef(nbt);
    }

    @Override
    public void save(NBTTagCompound nbt) {
        CoverValueNbtHelper.writeCoverRef(nbt, ref);
    }
}
