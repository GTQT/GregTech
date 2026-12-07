package gregtech.common.metatileentities.multi.electric.generator.nuclearReactor;

import gregtech.api.capability.ICoolantHandler;
import gregtech.api.capability.IFuelRodHandler;
import gregtech.api.metatileentity.multiblock.nuclear.fission.FissionReactor;
import gregtech.common.metatileentities.multi.electric.generator.nuclearReactor.MetaTileEntityFissionReactor.LockingState;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.Constants;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

final class FissionLockStateController {

    private static final String KEY_CONTROL_ROD_INSERTION = "controlRodInsertion";
    private static final String KEY_LOCKED = "locked";
    private static final String KEY_TRANSIENT_DATA = "transientData";
    private static final String TRANSIENT_KEY_CONTROL_ROD_INSERTION = "ControlRodInsertion";
    private static final String TRANSIENT_KEY_IS_ON = "IsOn";

    @Nullable
    private FissionReactor fissionReactor;
    @NotNull
    private LockingState lockingState = LockingState.UNLOCKED;
    private double controlRodInsertion = FissionReactor.MIN_CONTROL_ROD_INSERTION;
    @Nullable
    private NBTTagCompound transientData;

    @Nullable
    FissionReactor getFissionReactor() {
        return fissionReactor;
    }

    @NotNull
    LockingState getLockingState() {
        return lockingState;
    }

    double getControlRodInsertion() {
        return controlRodInsertion;
    }

    @Nullable
    NBTTagCompound getTransientData() {
        return transientData;
    }

    boolean isLocked() {
        return lockingState == LockingState.LOCKED;
    }

    boolean isLockedOrPendingLock() {
        return lockingState == LockingState.LOCKED || lockingState == LockingState.SHOULD_LOCK;
    }

    boolean hasPendingTransientData() {
        return transientData != null;
    }

    void setLockingState(@NotNull LockingState newState, @NotNull Consumer<LockingState> syncCallback) {
        if (this.lockingState != newState) {
            syncCallback.accept(newState);
        }
        this.lockingState = newState;
    }

    double setControlRodInsertion(double value, @NotNull Runnable dirtyCallback) {
        double clamped = FissionReactor.clampControlRodInsertion(value);
        this.controlRodInsertion = clamped;
        if (this.fissionReactor != null) {
            this.fissionReactor.updateControlRodInsertion(clamped);
        }
        if (this.transientData != null) {
            this.transientData.setDouble(TRANSIENT_KEY_CONTROL_ROD_INSERTION, clamped);
        }
        dirtyCallback.run();
        return clamped;
    }

    void syncControlRodInsertionFromReactor() {
        if (this.fissionReactor != null) {
            this.controlRodInsertion = this.fissionReactor.controlRodInsertion;
        }
    }

    void onStructureFormed(int innerSize, int innerDepth) {
        if (this.fissionReactor == null) {
            this.fissionReactor = new FissionReactor(innerSize, innerDepth, this.controlRodInsertion);
        }
        if (this.transientData != null && this.lockingState == LockingState.UNLOCKED &&
                !this.transientData.getBoolean(TRANSIENT_KEY_IS_ON)) {
            this.fissionReactor.deserializeNBT(this.transientData);
            this.controlRodInsertion = this.fissionReactor.controlRodInsertion;
            this.transientData = null;
        }
    }

    void clearReactor() {
        this.fissionReactor = null;
    }

    void writeToNBT(@NotNull NBTTagCompound data) {
        data.setDouble(KEY_CONTROL_ROD_INSERTION, this.controlRodInsertion);
        data.setBoolean(KEY_LOCKED, isLockedOrPendingLock());
        if (this.transientData != null) {
            data.setTag(KEY_TRANSIENT_DATA, this.transientData.copy());
        } else if (this.fissionReactor != null) {
            data.setTag(KEY_TRANSIENT_DATA, this.fissionReactor.serializeNBT());
        }
    }

    void readFromNBT(@NotNull NBTTagCompound data) {
        this.controlRodInsertion = FissionReactor.clampControlRodInsertion(
                data.getDouble(KEY_CONTROL_ROD_INSERTION));
        if (data.getBoolean(KEY_LOCKED)) {
            if (this.lockingState != LockingState.LOCKED) {
                this.lockingState = LockingState.SHOULD_LOCK;
            }
        } else if (this.lockingState == LockingState.SHOULD_LOCK) {
            this.lockingState = LockingState.UNLOCKED;
        }
        if (data.hasKey(KEY_TRANSIENT_DATA, Constants.NBT.TAG_COMPOUND)) {
            this.transientData = data.getCompoundTag(KEY_TRANSIENT_DATA).copy();
        } else {
            this.transientData = null;
        }
    }

    void applyClientInitialSync(double insertion, boolean locked) {
        this.controlRodInsertion = FissionReactor.clampControlRodInsertion(insertion);
        if (locked) {
            this.lockingState = LockingState.LOCKED;
        } else if (this.lockingState == LockingState.LOCKED || this.lockingState == LockingState.SHOULD_LOCK) {
            this.lockingState = LockingState.UNLOCKED;
        }
    }

    void applyClientSyncedInsertion(double insertion) {
        this.controlRodInsertion = FissionReactor.clampControlRodInsertion(insertion);
    }

    void applyClientLockingState(@NotNull LockingState state) {
        this.lockingState = state;
    }

    boolean lockAndRestore(int innerSize, int innerDepth,
                           @NotNull BooleanSupplier correctnessVerifier,
                           @NotNull Consumer<FissionReactor> componentPopulator,
                           @NotNull Consumer<LockingState> stateSyncer,
                           @NotNull Runnable dirtyCallback) {
        if (this.lockingState == LockingState.LOCKED) {
            return false;
        }
        if (this.fissionReactor == null) {
            this.fissionReactor = new FissionReactor(innerSize, innerDepth, this.controlRodInsertion);
        }
        if (!correctnessVerifier.getAsBoolean()) {
            return false;
        }
        componentPopulator.accept(this.fissionReactor);
        this.fissionReactor.prepareThermalProperties();
        this.fissionReactor.computeGeometry();
        setLockingState(LockingState.LOCKED, stateSyncer);
        if (this.transientData != null) {
            this.fissionReactor.deserializeNBT(this.transientData);
            this.fissionReactor.turnOn();
            this.fissionReactor.updateControlRodInsertion(this.fissionReactor.controlRodInsertion);
            this.controlRodInsertion = this.fissionReactor.controlRodInsertion;
            this.transientData = null;
        }
        dirtyCallback.run();
        return true;
    }

    void abortLockAttempt(@NotNull LockingState failureState,
                          @NotNull Iterable<ICoolantHandler> coolantHandlers,
                          @NotNull Iterable<IFuelRodHandler> fuelHandlers,
                          @NotNull Consumer<LockingState> stateSyncer) {
        releaseHandlersAndTurnOff(coolantHandlers, fuelHandlers);
        setLockingState(failureState, stateSyncer);
    }

    void unlock(@NotNull Iterable<ICoolantHandler> coolantHandlers,
                @NotNull Iterable<IFuelRodHandler> fuelHandlers,
                @NotNull Consumer<LockingState> stateSyncer,
                @NotNull Runnable dirtyCallback) {
        releaseHandlersAndTurnOff(coolantHandlers, fuelHandlers);
        this.transientData = null;
        if (this.lockingState == LockingState.LOCKED || this.lockingState == LockingState.SHOULD_LOCK) {
            setLockingState(LockingState.UNLOCKED, stateSyncer);
        }
        dirtyCallback.run();
    }

    private void releaseHandlersAndTurnOff(@NotNull Iterable<ICoolantHandler> coolantHandlers,
                                           @NotNull Iterable<IFuelRodHandler> fuelHandlers) {
        for (ICoolantHandler handler : coolantHandlers) {
            handler.setLock(false);
        }
        boolean activeReactor = this.fissionReactor != null && this.fissionReactor.isReactorOn();
        for (IFuelRodHandler handler : fuelHandlers) {
            if (activeReactor) {
                handler.resetDepletion(this.fissionReactor.fuelDepletion);
            }
            handler.setLock(false);
        }
        if (this.fissionReactor != null) {
            this.fissionReactor.turnOff();
            this.fissionReactor.resetFuelDepletion();
        }
    }
}
