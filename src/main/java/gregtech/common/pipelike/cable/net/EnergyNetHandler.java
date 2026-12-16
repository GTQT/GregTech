package gregtech.common.pipelike.cable.net;

import gregtech.api.capability.IEnergyContainer;
import gregtech.api.util.GTLog;
import gregtech.api.util.GTUtility;
import gregtech.common.pipelike.cable.tile.CableThermalMath;
import gregtech.common.pipelike.cable.tile.TileEntityCable;

import net.minecraft.util.EnumFacing;

import com.google.common.math.LongMath;

import java.util.Objects;

public class EnergyNetHandler implements IEnergyContainer {

    private EnergyNet net;
    private boolean transfer;
    private final TileEntityCable cable;
    private final EnumFacing facing;

    public EnergyNetHandler(EnergyNet net, TileEntityCable cable, EnumFacing facing) {
        this.net = Objects.requireNonNull(net);
        this.cable = Objects.requireNonNull(cable);
        this.facing = facing;
    }

    public void updateNetwork(EnergyNet net) {
        this.net = net;
    }

    public EnergyNet getNet() {
        return net;
    }

    @Override
    public long getInputPerSec() {
        return net != null ? net.getEnergyFluxInputPerSec() : 0L;
    }

    @Override
    public long getOutputPerSec() {
        return net != null ? net.getEnergyFluxOutputPerSec() : 0L;
    }

    @Override
    public long getEnergyCanBeInserted() {
        return transfer ? 0 : getEnergyCapacity();
    }

    @Override
    public long acceptEnergyFromNetwork(EnumFacing side, long voltage, long amperage) {
        if (net == null || transfer || voltage <= 0 || amperage <= 0) return 0;
        if (side == null) {
            if (facing == null) return 0;
            side = facing;
        }

        long amperesUsed = 0L;
        long energySupplied = 0L;  // 源侧付出：amps × 全电压
        long energyDelivered = 0L; // 实际送达：amps × 扣除沿途压降后的电压
        for (EnergyRoutePath path : net.getNetData(cable.getPos())) {
            if (path.getMaxLoss() >= voltage) {
                // Will lose all the energy with this path, so don't use it
                continue;
            }

            if (GTUtility.arePosEqual(cable.getPos(), path.getTargetPipePos()) && side == path.getTargetFacing()) {
                // Do not insert into source handler
                continue;
            }

            IEnergyContainer dest = path.getHandler();
            if (dest == null) continue;

            EnumFacing facing = path.getTargetFacing().getOpposite();
            if (!dest.inputsEnergy(facing) || dest.getEnergyCanBeInserted() <= 0) continue;

            long pathVoltage = voltage - path.getMaxLoss();
            boolean cableBroken = false;
            for (TileEntityCable cable : path.getPath()) {
                if (cable.getMaxVoltage() < voltage) {
                    int heat = CableThermalMath.computeOverVoltageHeat(
                            GTUtility.getTierByVoltage(voltage),
                            GTUtility.getTierByVoltage(cable.getMaxVoltage()));
                    cable.applyHeat(heat);

                    cableBroken = cable.isInvalid();
                    if (cableBroken) {
                        // a cable burned away (or insulation melted)
                        break;
                    }

                    // limit transfer to cables max and void rest
                    pathVoltage = Math.min(cable.getMaxVoltage(), pathVoltage);
                }
            }

            if (cableBroken) continue;

            long offeredAmps = amperage - amperesUsed;
            long amps;
            transfer = true;
            try {
                amps = dest.acceptEnergyFromNetwork(facing, pathVoltage, offeredAmps);
            } finally {
                transfer = false;
            }
            if (amps < 0 || amps > offeredAmps) {
                GTLog.logger.error("Energy container {} returned {} A from a {} A cable transfer at {}",
                        dest.getClass().getName(), amps, offeredAmps, path.getTargetPipePos());
                amps = Math.max(0L, Math.min(amps, offeredAmps));
            }
            if (amps == 0) continue;

            amperesUsed += amps;
            energySupplied = LongMath.saturatedAdd(energySupplied, LongMath.saturatedMultiply(amps, voltage));
            energyDelivered = LongMath.saturatedAdd(energyDelivered, LongMath.saturatedMultiply(amps, pathVoltage));
            long voltageTraveled = voltage;
            for (TileEntityCable cable : path.getPath()) {
                voltageTraveled -= cable.getNodeData().getLossPerBlock();
                if (voltageTraveled <= 0) break;

                if (!cable.isInvalid()) {
                    cable.incrementAmperage(amps, voltageTraveled);
                }
            }

            if (amperesUsed >= amperage) break;
        }

        net.addEnergyFluxPerSec(energySupplied, energyDelivered);
        return amperesUsed;
    }

    @Override
    public long getInputAmperage() {
        return cable.getNodeData().getAmperage();
    }

    @Override
    public long getInputVoltage() {
        return cable.getNodeData().getVoltage();
    }

    @Override
    public long getEnergyCapacity() {
        return LongMath.saturatedMultiply(getInputVoltage(), getInputAmperage());
    }

    @Override
    public long changeEnergy(long energyToAdd) {
        GTLog.logger.fatal("Do not use changeEnergy() for cables! Use acceptEnergyFromNetwork()");
        return acceptEnergyFromNetwork(facing == null ? EnumFacing.UP : facing,
                energyToAdd / getInputAmperage(),
                energyToAdd / getInputVoltage()) * getInputVoltage();
    }

    @Override
    public long insertEnergy(long maxInsert) {
        return 0L;
    }

    @Override
    public long extractEnergy(long maxExtract) {
        return 0L;
    }

    @Override
    public boolean outputsEnergy(EnumFacing side) {
        return true;
    }

    @Override
    public boolean inputsEnergy(EnumFacing side) {
        return true;
    }

    @Override
    public long getEnergyStored() {
        return 0;
    }

    @Override
    public boolean isOneProbeHidden() {
        return true;
    }
}
