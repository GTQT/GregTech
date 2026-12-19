package gregtech.common.covers;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.util.FluidStackHashStrategy;
import gregtech.api.util.GTLog;
import gregtech.api.util.GTTransferUtils;
import gregtech.api.util.GTUtility;
import gregtech.client.renderer.texture.Textures;
import gregtech.client.renderer.texture.cube.SimpleSidedCubeRenderer;
import gregtech.common.covers.filter.FluidFilterContainer;
import gregtech.common.covers.filter.SimpleFluidFilter;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.factory.GuiData;
import com.cleanroommc.modularui.factory.SidedPosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.utils.Color;
import com.cleanroommc.modularui.value.sync.EnumSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.StringSyncValue;
import com.cleanroommc.modularui.widgets.layout.Flow;
import com.cleanroommc.modularui.widgets.textfield.TextFieldWidget;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongOpenCustomHashMap;
import org.jetbrains.annotations.NotNull;

import java.util.function.Predicate;

public class CoverFluidRegulator extends CoverPump {

    protected TransferMode transferMode = TransferMode.TRANSFER_ANY;
    private boolean transferWindowHalted;

    public CoverFluidRegulator(@NotNull CoverDefinition definition, @NotNull CoverableView coverableView,
                               @NotNull EnumFacing attachedSide, int tier, int mbPerTick) {
        super(definition, coverableView, attachedSide, tier, mbPerTick);
        this.fluidFilterContainer = new FluidFilterContainer(this);
    }

    @Override
    public void update() {
        long timer = getOffsetTimer();
        if (isWorkingAllowed && !transferWindowHalted && fluidLeftToTransferLastSecond > 0) {
            this.fluidLeftToTransferLastSecond -= doTransferFluids(fluidLeftToTransferLastSecond);
        }
        if (timer % 20 == 0) {
            this.fluidLeftToTransferLastSecond = transferRate;
            this.transferWindowHalted = false;
        }
    }

    @Override
    protected int doTransferFluidsInternal(IFluidHandler myFluidHandler, IFluidHandler fluidHandler,
                                           int transferLimit) {
        IFluidHandler sourceHandler;
        IFluidHandler destHandler;

        if (pumpMode == PumpMode.IMPORT) {
            sourceHandler = fluidHandler;
            destHandler = myFluidHandler;
        } else if (pumpMode == PumpMode.EXPORT) {
            sourceHandler = myFluidHandler;
            destHandler = fluidHandler;
        } else {
            return 0;
        }
        return switch (transferMode) {
            case TRANSFER_ANY -> {
                GTTransferUtils.FluidTransferResult result = GTTransferUtils.transferFluidsDetailed(
                        sourceHandler, destHandler, transferLimit, fluidFilterContainer::test);
                if (result.status == GTTransferUtils.FluidTransferStatus.ABORTED) {
                    this.transferWindowHalted = true;
                }
                yield result.transferred;
            }
            case TRANSFER_EXACT -> doTransferExact(transferLimit, sourceHandler, destHandler,
                    fluidFilterContainer::test, this.fluidFilterContainer.getTransferSize());
            case KEEP_EXACT -> doKeepExact(transferLimit, sourceHandler, destHandler,
                    fluidFilterContainer::test,
                    this.fluidFilterContainer.getTransferSize(), true);
            case RETAIN_EXACT -> doKeepExact(transferLimit, sourceHandler, destHandler,
                    fluidFilterContainer::test,
                    this.fluidFilterContainer.getTransferSize(), false);
        };
    }

    protected int doTransferExact(int transferLimit, IFluidHandler sourceHandler, IFluidHandler destHandler,
                                  Predicate<FluidStack> fluidFilter, int supplyAmount) {
        if (transferLimit <= 0 || sourceHandler == null || destHandler == null || fluidFilter == null) {
            return 0;
        }
        IFluidTankProperties[] properties;
        try {
            properties = sourceHandler.getTankProperties();
        } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                 IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
            GTLog.logger.error("CoverFluidRegulator {} failed querying tank properties from {}",
                    transferMode, sourceHandler, e);
            this.transferWindowHalted = true;
            return 0;
        }
        if (properties == null) {
            GTLog.logger.error("CoverFluidRegulator {} received null tank properties from {}",
                    transferMode, sourceHandler);
            this.transferWindowHalted = true;
            return 0;
        }
        int fluidLeftToTransfer = transferLimit;
        for (IFluidTankProperties tankProperties : properties) {
            if (tankProperties == null) {
                GTLog.logger.error("CoverFluidRegulator {} encountered null tank property from {}",
                        transferMode, sourceHandler);
                this.transferWindowHalted = true;
                break;
            }
            FluidStack sourceFluid;
            try {
                sourceFluid = tankProperties.getContents();
            } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                     IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
                GTLog.logger.error("CoverFluidRegulator {} failed reading tank contents from {}",
                        transferMode, sourceHandler, e);
                this.transferWindowHalted = true;
                break;
            }
            if (GTUtility.isEmpty(sourceFluid) || !fluidFilter.test(sourceFluid)) continue;
            int currentSupplyAmount = supplyAmount;
            if (this.fluidFilterContainer.hasFilter()) {
                currentSupplyAmount = this.fluidFilterContainer.getFilter().getTransferLimit(sourceFluid, supplyAmount);
            }
            if (currentSupplyAmount <= 0 || fluidLeftToTransfer < currentSupplyAmount) continue;
            GTTransferUtils.FluidTransferResult result = GTTransferUtils.transferExactFluidStackDetailed(
                    sourceHandler, destHandler, copyFluidStackWithAmount(sourceFluid, currentSupplyAmount));
            if (result.status == GTTransferUtils.FluidTransferStatus.SKIPPED) {
                continue;
            }
            fluidLeftToTransfer -= result.transferred;
            if (result.status == GTTransferUtils.FluidTransferStatus.ABORTED) {
                this.transferWindowHalted = true;
                break;
            }
            if (fluidLeftToTransfer <= 0) {
                break;
            }
        }
        return transferLimit - fluidLeftToTransfer;
    }

    /**
     * Performs one tick worth of Keep Exact behavior.
     *
     * @param transferLimit the maximum amount in milliBuckets that may be transferred in one tick
     * @param sourceHandler source(s) to move fluids from
     * @param destHandler   destination(s) to move fluids to
     * @param fluidFilter   a predicate which determines what fluids may be moved
     * @param keepAmount    the desired amount in milliBuckets of a particular fluid in the destination
     * @return the total amount in milliBuckets of all fluids transferred from source to dest by this method
     */
    protected int doKeepExact(final int transferLimit,
                              final IFluidHandler sourceHandler,
                              final IFluidHandler destHandler,
                              final Predicate<FluidStack> fluidFilter,
                              int keepAmount, boolean direction) {
        if (transferLimit <= 0 || sourceHandler == null || destHandler == null || fluidFilter == null)
            return 0;

        final Object2LongMap<FluidStack> sourceFluids = collectDistinctFluidsOrNull(sourceHandler,
                IFluidTankProperties::canDrain, fluidFilter);
        final Object2LongMap<FluidStack> destFluids = collectDistinctFluidsOrNull(destHandler,
                IFluidTankProperties::canFill, fluidFilter);
        if (sourceFluids == null || destFluids == null) {
            this.transferWindowHalted = true;
            return 0;
        }

        int transferred = 0;
        for (FluidStack fluidStack : sourceFluids.keySet()) {
            if (transferred >= transferLimit)
                break;

            int currentKeepAmount = keepAmount;
            if (this.fluidFilterContainer.hasFilter()) {
                currentKeepAmount = this.fluidFilterContainer.getFilter().getTransferLimit(fluidStack, keepAmount);
            }

            // if fluid needs to be moved to meet the Keep Exact value
            long currentAmount = direction ? destFluids.getLong(fluidStack) : sourceFluids.getLong(fluidStack);
            if (direction ? currentAmount < currentKeepAmount : currentAmount > currentKeepAmount) {

                // move the lesser of the remaining transfer limit and the difference in actual vs keep exact amount
                long diff = direction ? ((long) currentKeepAmount - currentAmount) : (currentAmount - currentKeepAmount);
                int amountToMove = (int) Math.min((long) (transferLimit - transferred), diff);

                // Nothing to do here, try the next fluid.
                if (amountToMove <= 0)
                    continue;

                // Simulate a drain of this fluid from the source tanks
                FluidStack drainedResult;
                try {
                    drainedResult = sourceHandler.drain(copyFluidStackWithAmount(fluidStack, amountToMove), false);
                } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                         IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
                    GTLog.logger.error(
                            "CoverFluidRegulator {} simulated drain of {} mB {} from {} to {} threw exception",
                            transferMode, amountToMove, fluidStack.getFluid().getName(), sourceHandler, destHandler, e);
                    this.transferWindowHalted = true;
                    break;
                }

                // Can't drain this fluid. Try the next one.
                if (drainedResult == null || drainedResult.amount <= 0 || !fluidStack.equals(drainedResult))
                    continue;

                // account for the possibility that the drain might give us less than requested
                final int drainable = Math.min(amountToMove, drainedResult.amount);

                // Simulate a fill of the drained amount
                int fillResult;
                try {
                    fillResult = destHandler.fill(copyFluidStackWithAmount(fluidStack, drainable), false);
                } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                         IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
                    GTLog.logger.error(
                            "CoverFluidRegulator {} simulated fill of {} mB {} from {} to {} threw exception",
                            transferMode, drainable, fluidStack.getFluid().getName(), sourceHandler, destHandler, e);
                    this.transferWindowHalted = true;
                    break;
                }

                // Can't fill, try the next fluid.
                if (fillResult <= 0)
                    continue;

                int fluidToMove = Math.min(drainable, fillResult);
                FluidStack drainedActual;
                try {
                    drainedActual = sourceHandler.drain(copyFluidStackWithAmount(fluidStack, fluidToMove), true);
                } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                         IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
                    GTLog.logger.error(
                            "CoverFluidRegulator {} real drain of {} mB {} from {} to {} threw exception",
                            transferMode, fluidToMove, fluidStack.getFluid().getName(), sourceHandler, destHandler, e);
                    this.transferWindowHalted = true;
                    break;
                }

                if (GTUtility.isEmpty(drainedActual)) {
                    GTLog.logger.error(
                            "CoverFluidRegulator {} drain returned empty after simulation succeeded (expected {} mB of {} from {} to {})",
                            transferMode, fluidToMove, fluidStack.getFluid().getName(), sourceHandler, destHandler);
                    this.transferWindowHalted = true;
                    break;
                }

                if (!fluidStack.isFluidEqual(drainedActual)) {
                    int rolledBack = GTTransferUtils.rollbackFluidToSource(sourceHandler, drainedActual,
                            drainedActual.amount);
                    GTLog.logger.error(
                            "CoverFluidRegulator {} drain returned unexpected fluid {} ({} mB) instead of {} ({} mB) from {} to {}; rolled back {} mB",
                            transferMode, drainedActual.getFluid().getName(), drainedActual.amount,
                            fluidStack.getFluid().getName(), fluidToMove, sourceHandler, destHandler, rolledBack);
                    this.transferWindowHalted = true;
                    break;
                }

                int toFill = Math.min(drainedActual.amount, fluidToMove);
                int filledActual;
                try {
                    filledActual = destHandler.fill(copyFluidStackWithAmount(drainedActual, toFill), true);
                } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                         IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
                    GTLog.logger.error(
                            "CoverFluidRegulator {} real fill of {} mB {} from {} to {} threw exception; aborting without rollback",
                            transferMode, toFill, drainedActual.getFluid().getName(), sourceHandler, destHandler, e);
                    this.transferWindowHalted = true;
                    break;
                }
                int effectiveFilled = Math.max(0, Math.min(filledActual, toFill));
                transferred += effectiveFilled;

                int unfilled = drainedActual.amount - effectiveFilled;
                boolean contractBroken = drainedActual.amount != fluidToMove || filledActual != toFill;
                if (unfilled > 0) {
                    int rolledBack = GTTransferUtils.rollbackFluidToSource(sourceHandler, drainedActual, unfilled);
                    GTLog.logger.error(
                            "CoverFluidRegulator {} partial transfer of {} from {} to {}: requested {} mB, drained {} mB, filled {} mB (raw {}), rolled back {} of {} mB",
                            transferMode, drainedActual.getFluid().getName(), sourceHandler, destHandler,
                            fluidToMove, drainedActual.amount, effectiveFilled, filledActual, rolledBack, unfilled);
                    this.transferWindowHalted = true;
                    break;
                }
                if (contractBroken) {
                    GTLog.logger.error(
                            "CoverFluidRegulator {} contract mismatch for {} from {} to {}: requested {} mB, drained {} mB, filled {} mB (raw {})",
                            transferMode, drainedActual.getFluid().getName(), sourceHandler, destHandler,
                            fluidToMove, drainedActual.amount, effectiveFilled, filledActual);
                    this.transferWindowHalted = true;
                    break;
                }
            }
        }

        return transferred;
    }

    /**
     * Copies a FluidStack and sets its amount to the specified value.
     *
     * @param fs     the original fluid stack to copy
     * @param amount the amount to set the copied FluidStack to
     * @return the copied FluidStack with the specified amount
     */
    private static FluidStack copyFluidStackWithAmount(FluidStack fs, int amount) {
        FluidStack fs2 = fs.copy();
        fs2.amount = amount;
        return fs2;
    }

    static Object2LongMap<FluidStack> collectDistinctFluids(IFluidHandler handler,
                                                            Predicate<IFluidTankProperties> tankTypeFilter,
                                                            Predicate<FluidStack> fluidTypeFilter) {
        Object2LongMap<FluidStack> result = collectDistinctFluidsOrNull(handler, tankTypeFilter, fluidTypeFilter);
        return result != null ? result :
                new Object2LongOpenCustomHashMap<>(FluidStackHashStrategy.comparingAllButAmount());
    }

    private static Object2LongMap<FluidStack> collectDistinctFluidsOrNull(IFluidHandler handler,
                                                                          Predicate<IFluidTankProperties> tankTypeFilter,
                                                                          Predicate<FluidStack> fluidTypeFilter) {
        if (handler == null || tankTypeFilter == null || fluidTypeFilter == null) {
            return null;
        }
        IFluidTankProperties[] properties;
        try {
            properties = handler.getTankProperties();
        } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                 IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
            GTLog.logger.error("CoverFluidRegulator failed querying tank properties from {}", handler, e);
            return null;
        }
        if (properties == null) {
            GTLog.logger.error("CoverFluidRegulator received null tank properties from {}", handler);
            return null;
        }
        final Object2LongMap<FluidStack> summedFluids = new Object2LongOpenCustomHashMap<>(
                FluidStackHashStrategy.comparingAllButAmount());
        for (IFluidTankProperties tankProperty : properties) {
            if (tankProperty == null) {
                GTLog.logger.error("CoverFluidRegulator encountered null tank property from {}", handler);
                return null;
            }
            FluidStack contents;
            try {
                if (!tankTypeFilter.test(tankProperty)) continue;
                contents = tankProperty.getContents();
            } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                     IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
                GTLog.logger.error("CoverFluidRegulator failed reading tank properties from {}", handler, e);
                return null;
            }
            if (contents == null || contents.amount <= 0 || !fluidTypeFilter.test(contents)) continue;
            long current = summedFluids.getLong(contents);
            long updated = Long.MAX_VALUE - current < contents.amount ? Long.MAX_VALUE : current + contents.amount;
            if (summedFluids.containsKey(contents)) {
                summedFluids.put(contents, updated);
            } else {
                summedFluids.put(copyFluidStackWithAmount(contents, 1), updated);
            }
        }
        return summedFluids;
    }

    public void setTransferMode(TransferMode transferMode) {
        if (this.transferMode != transferMode) {
            this.transferMode = transferMode;
            this.fluidFilterContainer.setMaxTransferSize(getMaxTransferRate());
            this.markDirty();
        }
    }

    public TransferMode getTransferMode() {
        return transferMode;
    }

    private boolean shouldDisplayAmountSlider() {
        if (transferMode == TransferMode.TRANSFER_ANY) {
            return false;
        }
        return fluidFilterContainer.showGlobalTransferLimitSlider();
    }

    @Override
    public ModularPanel buildUI(SidedPosGuiData guiData, PanelSyncManager guiSyncManager, UISettings settings) {
        return super.buildUI(guiData, guiSyncManager, settings).height(210 + 36);
    }

    @Override
    protected Flow createUI(GuiData data, PanelSyncManager syncManager) {
        var transferMode = new EnumSyncValue<>(TransferMode.class, this::getTransferMode, this::setTransferMode);
        transferMode.updateCacheFromSource(true);
        syncManager.syncValue("transfer_mode", transferMode);

        var bucketMode = new EnumSyncValue<>(BucketMode.class, this::getBucketMode, this::setBucketMode);
        bucketMode.updateCacheFromSource(true);
        syncManager.syncValue("bucket_mode", bucketMode);

        var filterTransferSize = new StringSyncValue(this::getStringTransferRate, this::setStringTransferRate);
        filterTransferSize.updateCacheFromSource(true);

        return super.createUI(data, syncManager)
                .child(new EnumRowBuilder<>(TransferMode.class)
                        .value(transferMode)
                        .lang("cover.generic.transfer_mode")
                        .overlay(GTGuiTextures.FLUID_TRANSFER_MODE_OVERLAY)
                        .build())
                .child(new EnumRowBuilder<>(BucketMode.class)
                        .value(bucketMode)
                        .overlay(IKey.str("kL"), IKey.str("L"))
                        .build()
                        .child(new TextFieldWidget().widthRel(0.5f).right(0)
                                .setEnabledIf(w -> shouldDisplayAmountSlider())
                                .setNumbers(0, Integer.MAX_VALUE)
                                .value(filterTransferSize)
                                .setTextColor(Color.WHITE.darker(1))));
    }

    @Override
    public int getMaxTransferRate() {
        return switch (this.transferMode) {
            case TRANSFER_ANY -> 1;
            case TRANSFER_EXACT -> maxFluidTransferRate;
            case KEEP_EXACT, RETAIN_EXACT -> Integer.MAX_VALUE;
        };
    }

    @Override
    public void writeInitialSyncData(@NotNull PacketBuffer packetBuffer) {
        super.writeInitialSyncData(packetBuffer);
        packetBuffer.writeByte(this.transferMode.ordinal());
    }

    @Override
    public void readInitialSyncData(@NotNull PacketBuffer packetBuffer) {
        super.readInitialSyncData(packetBuffer);
        this.transferMode = TransferMode.VALUES[packetBuffer.readByte()];
        this.fluidFilterContainer.setMaxTransferSize(getMaxTransferRate());
    }

    @Override
    public void writeToNBT(@NotNull NBTTagCompound tagCompound) {
        super.writeToNBT(tagCompound);
        tagCompound.setInteger("TransferMode", transferMode.ordinal());
        tagCompound.setTag("filterv2", new NBTTagCompound());
    }

    @Override
    public void readFromNBT(@NotNull NBTTagCompound tagCompound) {
        this.transferMode = TransferMode.VALUES[tagCompound.getInteger("TransferMode")];
        this.fluidFilterContainer.setMaxTransferSize(getMaxTransferRate());
        super.readFromNBT(tagCompound);
        // legacy NBT tag
        if (!tagCompound.hasKey("filterv2") && tagCompound.hasKey("TransferAmount")) {
            if (this.fluidFilterContainer.getFilter() instanceof SimpleFluidFilter simpleFluidFilter) {
                simpleFluidFilter
                        .configureFilterTanks(tagCompound.getInteger("TransferAmount"));
            }
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    protected @NotNull TextureAtlasSprite getPlateSprite() {
        return Textures.VOLTAGE_CASINGS[this.tier].getSpriteOnSide(SimpleSidedCubeRenderer.RenderSide.SIDE);
    }
}
