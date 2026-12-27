package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.api.capability.impl.NotifiableFluidTank;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.util.TaskScheduler;

import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;

import org.jetbrains.annotations.Nullable;

final class DirtyTrackingFluidTank extends NotifiableFluidTank {

    private final MetaTileEntity owner;

    DirtyTrackingFluidTank(int capacity, MetaTileEntity owner, @Nullable MetaTileEntity entityToNotify,
                           boolean isExport) {
        super(capacity, entityToNotify, isExport);
        this.owner = owner;
    }

    @Override
    public int fillInternal(FluidStack resource, boolean doFill) {
        int accepted = super.fillInternal(resource, doFill);
        if (doFill && accepted > 0) markTransferDirty(owner);
        return accepted;
    }

    @Override
    @Nullable
    public FluidStack drainInternal(int maxDrain, boolean doDrain) {
        FluidStack drained = super.drainInternal(maxDrain, doDrain);
        if (doDrain && drained != null && drained.amount > 0) markTransferDirty(owner);
        return drained;
    }

    static void markTransferDirty(MetaTileEntity owner) {
        World world = owner.getWorld();
        if (world != null && (world.isRemote || TaskScheduler.isPreviewWorld(world.getClass()))) return;
        owner.markDirty();
    }
}
