package gregtech.api.mui.sync;

import gregtech.api.util.FluidTooltipUtil;
import gregtech.api.util.GTLog;
import gregtech.api.util.GTUtility;
import gregtech.api.util.KeyUtil;
import gregtech.common.covers.filter.readers.SimpleFluidFilterReader;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;

import com.cleanroommc.modularui.api.IPacketWriter;
import com.cleanroommc.modularui.api.MCHelper;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.screen.RichTooltip;
import com.cleanroommc.modularui.utils.BooleanConsumer;
import com.cleanroommc.modularui.utils.MouseData;
import com.cleanroommc.modularui.value.sync.SyncHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class GTFluidSyncHandler extends SyncHandler {

    public static final int TRY_CLICK_CONTAINER = 1;
    public static final int UPDATE_TANK = 2;
    public static final int UPDATE_AMOUNT = 3;
    public static final int PHANTOM_SCROLL = 4;
    public static final int LOCK_FLUID = 5;

    private final IFluidTank tank;
    private Consumer<FluidStack> jeiHandler;
    private BooleanConsumer lockHandler;
    private BooleanSupplier isLocked;
    private Supplier<FluidStack> lockedFluid;
    private FluidStack lastFluid;
    private FluidStack phantomFluid;
    private FluidStack lastLockedFluid;
    private boolean lastLocked;
    private boolean canDrainSlot = true;
    private boolean canFillSlot = true;
    private boolean phantom;
    private BooleanSupplier showAmountInTooltip = () -> true;
    private BooleanSupplier showAmountOnSlot = () -> true;
    private BooleanSupplier drawAlwaysFull = () -> true;
    @Nullable
    private Consumer<@Nullable FluidStack> changeConsumer;

    public GTFluidSyncHandler(IFluidTank tank) {
        this.tank = tank;
    }

    @Override
    public void detectAndSendChanges(boolean init) {
        FluidStack current = getFluid();
        rememberPhantomFluid(current);
        if (init || !GTUtility.areFluidStacksEqual(current, lastFluid)) {
            lastFluid = current == null ? null : current.copy();
            sendClientPacket(UPDATE_TANK, buffer -> writeFluidStack(buffer, current));
        } else if (current != null && lastFluid != null && current.amount != lastFluid.amount) {
            lastFluid.amount = current.amount;
            sendClientPacket(UPDATE_AMOUNT, buffer -> buffer.writeInt(current.amount));
        }
        if (!isPhantom() && canLockFluid()) {
            FluidStack currentLocked = getLockedFluid();
            boolean currentIsLocked = this.isLocked.getAsBoolean();
            if (init || currentIsLocked != this.lastLocked ||
                    !GTUtility.areFluidStacksEqual(this.lastLockedFluid, currentLocked)) {
                syncLockStateToClient();
            }
        }
    }

    public void lockFluid(FluidStack stack) {
        if (!canLockFluid()) return;
        if (GTUtility.isEmpty(stack)) {
            if (!GTUtility.isEmpty(getLockedFluid())) {
                this.jeiHandler.accept(null);
            }
            return;
        }
        if (!GTUtility.isEmpty(getLockedFluid())) return;
        FluidStack tankFluid = getFluid();
        if (!GTUtility.isEmpty(tankFluid) && !tankFluid.isFluidEqual(stack)) return;
        this.jeiHandler.accept(GTUtility.copy(1, stack));
    }

    public void lockFluid(boolean locked) {
        if (!canLockFluid()) return;
        this.lockHandler.accept(locked);
    }

    public GTFluidSyncHandler handleLocking(@NotNull Supplier<FluidStack> lockedFluid,
                                            @NotNull Consumer<FluidStack> jeiHandler,
                                            @NotNull BooleanConsumer lockHandler, @NotNull BooleanSupplier isLocked) {
        this.lockedFluid = lockedFluid;
        this.jeiHandler = jeiHandler;
        this.lockHandler = lockHandler;
        this.isLocked = isLocked;
        return this;
    }

    public FluidStack getFluid() {
        return this.tank.getFluid();
    }

    public void setFluid(FluidStack fluid) {
        if (tank instanceof FluidTank fluidTank) {
            fluidTank.setFluid(fluid);
        } else {
            tank.drain(Integer.MAX_VALUE, true);
            if (!GTUtility.isEmpty(fluid)) tank.fill(fluid, true);
        }
        if (canLockFluid() && isLocked.getAsBoolean() && !GTUtility.isEmpty(fluid)) {
            lockFluid(fluid);
        }
        rememberPhantomFluid(fluid);
    }

    private void rememberPhantomFluid(@Nullable FluidStack fluid) {
        if (!isPhantom() || GTUtility.isEmpty(fluid)) {
            return;
        }
        if (GTUtility.isEmpty(this.phantomFluid) || !this.phantomFluid.isFluidEqual(fluid)) {
            this.phantomFluid = fluid.copy();
        }
    }

    public void setAmount(int amount) {
        if (this.tank instanceof SimpleFluidFilterReader.WritableFluidTank writableFluidTank) {
            writableFluidTank.setFluidAmount(amount);
            return;
        }
        FluidStack stack = getFluid();
        if (stack == null) return;
        stack.amount = amount;
    }

    public int getCapacity() {
        return this.tank.getCapacity();
    }

    public GTFluidSyncHandler accessibility(boolean canDrain, boolean canFill) {
        this.canDrainSlot = canDrain;
        this.canFillSlot = canFill;
        return this;
    }

    public boolean canDrainSlot() {
        return this.canDrainSlot;
    }

    public boolean canFillSlot() {
        return this.canFillSlot;
    }

    public GTFluidSyncHandler phantom(boolean phantom) {
        this.phantom = phantom;
        if (phantom) {
            rememberPhantomFluid(this.tank.getFluid());
        }
        return this;
    }

    public boolean isPhantom() {
        return phantom;
    }

    public GTFluidSyncHandler showAmount(boolean inSlot, boolean inTooltip) {
        return showAmount(() -> inSlot, () -> inTooltip);
    }

    public GTFluidSyncHandler showAmount(BooleanSupplier inSlot, BooleanSupplier inTooltip) {
        return showAmountOnSlot(inSlot).showAmountInTooltip(inTooltip);
    }

    public GTFluidSyncHandler showAmountInTooltip(boolean showAmount) {
        return showAmountInTooltip(() -> showAmount);
    }

    public GTFluidSyncHandler showAmountInTooltip(BooleanSupplier showAmount) {
        this.showAmountInTooltip = showAmount;
        return this;
    }

    public boolean showAmountInTooltip() {
        if (!isPhantom() && GTUtility.isEmpty(getFluid()))
            return false;
        return this.showAmountInTooltip.getAsBoolean();
    }

    public GTFluidSyncHandler showAmountOnSlot(boolean showAmount) {
        return showAmountOnSlot(() -> showAmount);
    }

    public GTFluidSyncHandler showAmountOnSlot(BooleanSupplier showAmount) {
        this.showAmountOnSlot = showAmount;
        return this;
    }

    public boolean showAmountOnSlot() {
        if (!isPhantom() && GTUtility.isEmpty(getFluid()))
            return false;
        return this.showAmountOnSlot.getAsBoolean();
    }

    public GTFluidSyncHandler drawAlwaysFull(boolean drawAsFull) {
        this.drawAlwaysFull = () -> drawAsFull;
        return this;
    }

    public GTFluidSyncHandler drawAlwaysFull(BooleanSupplier drawAsFull) {
        this.drawAlwaysFull = drawAsFull;
        return this;
    }

    public boolean drawAlwaysFull() {
        return this.drawAlwaysFull.getAsBoolean();
    }

    public void setChangeConsumer(@Nullable Consumer<@Nullable FluidStack> changeConsumer) {
        this.changeConsumer = changeConsumer;
    }

    protected void onChange(@Nullable FluidStack fluidStack) {
        if (changeConsumer != null) {
            changeConsumer.accept(fluidStack);
        }
    }

    public @NotNull String getFormattedFluidAmount() {
        var tankFluid = this.tank.getFluid();
        return String.format("%,d", tankFluid == null ? 0 : tankFluid.amount);
    }

    public int getFluidAmount() {
        FluidStack tankFluid = tank.getFluid();
        return tankFluid == null ? 0 : tankFluid.amount;
    }

    public @Nullable String getFluidLocalizedName() {
        var tankFluid = this.tank.getFluid();
        if (tankFluid == null)
            tankFluid = getLockedFluid();

        return tankFluid == null ? null : tankFluid.getLocalizedName();
    }

    public @NotNull IKey getFluidNameKey() {
        FluidStack tankFluid = tank.getFluid();
        if (tankFluid == null) {
            tankFluid = getLockedFluid();
        }
        return tankFluid == null ? IKey.EMPTY : KeyUtil.fluid(tankFluid);
    }

    public void handleTooltip(@NotNull RichTooltip tooltip) {
        FluidStack tankFluid = getFluid();
        if (GTUtility.isEmpty(tankFluid)) {
            tankFluid = getLockedFluid();
        }

        if (!GTUtility.isEmpty(tankFluid)) {
            tooltip.addLine(KeyUtil.fluid(tankFluid));

            if (showAmountInTooltip()) {
                tooltip.addLine(IKey.lang("gregtech.fluid.amount", tankFluid.amount, getCapacity()));
            }

            FluidTooltipUtil.handleFluidTooltip(tooltip, tankFluid);

            if (showAmountInTooltip()) {
                FluidTooltipUtil.addIngotMolFluidTooltip(tooltip, tankFluid);
            }

            tooltip.addLine(MCHelper.getFluidModName(tankFluid));

            if (isPhantom() && showAmountInTooltip()) {
                tooltip.addLine(IKey.lang("modularui.fluid.phantom.control"));
            }
        }
    }

    @Override
    public void readOnClient(int id, PacketBuffer buf) {
        switch (id) {
            case UPDATE_TANK -> {
                FluidStack stack = readFluidStack(buf);
                setFluid(stack);
                onChange(stack);
            }
            case UPDATE_AMOUNT -> {
                setAmount(buf.readInt());
                onChange(getFluid());
            }
            case LOCK_FLUID -> {
                boolean locked = buf.readBoolean();
                FluidStack fluid = GTUtility.copy(1, readFluidStack(buf));
                if (!canLockFluid()) return;
                this.lockHandler.accept(locked);
                if (!locked) {
                    if (!GTUtility.isEmpty(getLockedFluid())) {
                        this.jeiHandler.accept(null);
                    }
                } else if (!GTUtility.isEmpty(fluid)) {
                    FluidStack currentLocked = getLockedFluid();
                    if (currentLocked == null || !currentLocked.isFluidStackIdentical(fluid)) {
                        this.jeiHandler.accept(fluid);
                    }
                } else if (!GTUtility.isEmpty(getLockedFluid())) {
                    this.jeiHandler.accept(null);
                    this.lockHandler.accept(true);
                }
                FluidStack stack = getFluid();
                onChange(stack == null ? getLockedFluid() : stack);
            }
        }
    }

    public void handlePhantomScroll(MouseData data) {
        syncToServer(PHANTOM_SCROLL, data::writeToPacket);
    }

    public void handleClick(MouseData data) {
        syncToServer(TRY_CLICK_CONTAINER, data::writeToPacket);
    }

    @Override
    public void readOnServer(int id, PacketBuffer buf) {
        if (id == TRY_CLICK_CONTAINER) {
            var data = MouseData.readPacket(buf);
            if (data.mouseButton < 0 || data.mouseButton > 2) return;
            if (isPhantom()) {
                tryClickPhantom(data);
            } else if (data.mouseButton < 2) {
                if (canLockFluid() && !(canFillSlot() &&
                        !GTUtility.isEmpty(FluidUtil.getFluidContained(getSyncManager().getCursorItem())))) {
                    toggleLockFluid();
                }
                tryClickContainer(data.mouseButton == 0);
            }
        } else if (id == UPDATE_TANK) {
            if (!isPhantom()) return;
            readPhantomTankUpdate(buf);
        } else if (id == PHANTOM_SCROLL) {
            if (!isPhantom()) return;
            tryScrollPhantom(MouseData.readPacket(buf));
        } else if (id == LOCK_FLUID) {
            if (isPhantom() || !canLockFluid()) {
                return;
            }
            DecodedFluidPayload decoded = decodeFluidPayload(buf);
            if (!decoded.valid) {
                return;
            }
            lockFluid(GTUtility.copy(1, decoded.stack));
            syncLockStateToClient();
        }
    }

    private void readPhantomTankUpdate(PacketBuffer buf) {
        DecodedFluidPayload decoded = decodeFluidPayload(buf);
        if (!decoded.valid) {
            return;
        }
        FluidTank fluidTank = tank instanceof FluidTank actualTank ? actualTank : null;
        boolean allowDrain = canDrainSlot() && (fluidTank == null || fluidTank.canDrain());
        if (decoded.stack == null) {
            if (allowDrain) setFluid(null);
            return;
        }
        if (!canFillSlot()) {
            return;
        }
        FluidStack requested = decoded.stack;
        int capacity = getCapacity();
        if (capacity <= 0) return;
        int amount = showAmountOnSlot() ? Math.min(requested.amount, capacity) : 1;
        FluidStack current = getFluid();
        if (!allowDrain && !GTUtility.isEmpty(current) &&
                (!current.isFluidEqual(requested) || amount < current.amount)) {
            return;
        }
        FluidStack selection = new FluidStack(requested, amount);
        if (fluidTank != null && (!fluidTank.canFill() || !fluidTank.canFillFluidType(selection))) return;
        if (!allowDrain && fluidTank == null && !GTUtility.isEmpty(current)) {
            int delta = amount - current.amount;
            if (delta > 0) {
                tank.fill(new FluidStack(requested, delta), true);
            }
            if (canLockFluid() && isLocked.getAsBoolean()) {
                lockFluid(selection);
            }
            rememberPhantomFluid(selection);
            return;
        }
        setFluid(selection);
    }

    public void tryClickPhantom(MouseData data) {
        EntityPlayer player = getSyncManager().getPlayer();
        ItemStack currentStack = player.inventory.getItemStack();
        FluidStack currentFluid = this.tank.getFluid();
        rememberPhantomFluid(currentFluid);
        IFluidHandlerItem fluidHandlerItem = FluidUtil.getFluidHandler(currentStack);

        switch (data.mouseButton) {
            case 0 -> {
                if (currentStack.isEmpty() || fluidHandlerItem == null) {
                    if (this.canDrainSlot()) {
                        this.tank.drain(data.shift ? Integer.MAX_VALUE : 1000, true);
                    }
                } else {
                    FluidStack cellFluid = fluidHandlerItem.drain(Integer.MAX_VALUE, false);
                    if (!GTUtility.areFluidStacksEqual(cellFluid, currentFluid)) {

                        FluidStack fill = null;
                        boolean canSetFill = this.canFillSlot() && (GTUtility.isEmpty(cellFluid) || getCapacity() > 0);
                        // drain existing
                        if (this.canDrainSlot() && canSetFill) {
                            int amt = data.shift ? Integer.MAX_VALUE : 1000;
                            this.tank.drain(amt, true);
                        }

                        // then fill
                        if (canSetFill) {
                            int capacity = getCapacity();
                            if (!GTUtility.isEmpty(cellFluid)) {
                                int fillAmount = this.showAmountOnSlot.getAsBoolean() ?
                                        Math.min(cellFluid.amount, capacity) : 1;
                                fill = GTUtility.copy(fillAmount, cellFluid);
                            }
                            if (fill == null) {
                                if (this.canDrainSlot() && GTUtility.isEmpty(this.tank.getFluid())) {
                                    this.phantomFluid = null;
                                }
                            } else if (this.tank.fill(fill, true) > 0) {
                                rememberPhantomFluid(fill);
                            }
                        }
                    }
                }
            }
            case 1 -> {
                if (this.canFillSlot()) {
                    if (currentFluid != null) {
                        if (this.showAmountOnSlot.getAsBoolean()) {
                            FluidStack toFill = currentFluid.copy();
                            toFill.amount = 1000;
                            this.tank.fill(toFill, true);
                        }
                    } else if (this.phantomFluid != null) {
                        FluidStack toFill = this.phantomFluid.copy();
                        toFill.amount = this.showAmountOnSlot.getAsBoolean() ? 1 : toFill.amount;
                        this.tank.fill(toFill, true);
                    }
                }
            }
            case 2 -> {
                if (currentFluid != null && canDrainSlot())
                    this.tank.drain(data.shift ? Integer.MAX_VALUE : 1000, true);
            }
        }
    }

    public void tryScrollPhantom(MouseData mouseData) {
        FluidStack currentFluid = this.tank.getFluid();
        rememberPhantomFluid(currentFluid);
        FluidTank fluidTank = this.tank instanceof FluidTank actualTank ? actualTank : null;
        boolean allowDrain = canDrainSlot() && (fluidTank == null || fluidTank.canDrain());
        boolean allowFill = canFillSlot() && (fluidTank == null || fluidTank.canFill());
        long adjustment = mouseData.mouseButton;
        if (!this.showAmountOnSlot()) {
            if (adjustment < 0) {
                if (allowDrain) {
                    setFluid(null);
                }
            } else if (adjustment > 0 && allowFill) {
                if (!GTUtility.isEmpty(currentFluid)) {
                    if (currentFluid.amount != 1 && (currentFluid.amount < 1 || allowDrain)) {
                        setAmount(1);
                    }
                } else if (!GTUtility.isEmpty(this.phantomFluid) && getCapacity() > 0) {
                    FluidStack toFill = this.phantomFluid.copy();
                    toFill.amount = 1;
                    if (fluidTank == null || fluidTank.canFillFluidType(toFill)) {
                        this.tank.fill(toFill, true);
                    }
                }
            }
            return;
        }
        if (mouseData.shift) {
            adjustment *= 10;
        }
        if (mouseData.ctrl) {
            adjustment *= 100;
        }
        if (mouseData.alt) {
            adjustment *= 1000;
        }
        int amount = (int) Math.max(-Integer.MAX_VALUE, Math.min(Integer.MAX_VALUE, adjustment));
        if (amount == 0 || (amount > 0 && !allowFill) || (amount < 0 && !allowDrain)) {
            return;
        }
        if (GTUtility.isEmpty(currentFluid)) {
            if (amount > 0 && !GTUtility.isEmpty(this.phantomFluid)) {
                int capacity = getCapacity();
                if (capacity <= 0) {
                    return;
                }
                FluidStack toFill = this.phantomFluid.copy();
                toFill.amount = Math.min(amount, capacity);
                if (fluidTank == null || fluidTank.canFillFluidType(toFill)) {
                    this.tank.fill(toFill, true);
                }
            }
            return;
        }
        if (amount > 0) {
            FluidStack toFill = currentFluid.copy();
            toFill.amount = amount;
            this.tank.fill(toFill, true);
        } else {
            this.tank.drain(-amount, true);
        }
    }

    public ItemStack tryClickContainer(boolean tryFillAll) {
        if (getSyncManager().isClient()) return ItemStack.EMPTY;
        ItemStack playerHeldStack = getSyncManager().getCursorItem();
        if (playerHeldStack.isEmpty())
            return ItemStack.EMPTY;

        ItemStack useStack = GTUtility.copy(1, playerHeldStack);
        IFluidHandlerItem fluidHandlerItem = FluidUtil.getFluidHandler(useStack);
        FluidStack heldFluid = FluidUtil.getFluidContained(playerHeldStack);
        FluidStack tankFluid = tank.getFluid();

        if (fluidHandlerItem == null || heldFluid == tankFluid)
            return ItemStack.EMPTY;

        if (canLockFluid() && isLocked.getAsBoolean()) {
            FluidStack lockedFluid = getLockedFluid();
            if (lockedFluid == null && heldFluid != null) {
                lockFluid(heldFluid);
                if (!GTUtility.isEmpty(getLockedFluid())) {
                    syncLockStateToClient();
                }
            } else if (heldFluid != null && !heldFluid.isFluidEqual(lockedFluid)) {
                return ItemStack.EMPTY;
            }
        }

        ItemStack returnable = ItemStack.EMPTY;

        // tank is empty, try to fill tank
        if (canFillSlot && tankFluid == null) {
            returnable = fillTankFromStack(fluidHandlerItem, heldFluid, tryFillAll);

            // hand is empty, try to drain tank
        } else if (canDrainSlot && heldFluid == null) {
            returnable = drainTankIntoStack(fluidHandlerItem, tankFluid, tryFillAll);

            // neither is empty, try to fill tank
        } else if (canFillSlot && heldFluid != null) {
            returnable = fillTankFromStack(fluidHandlerItem, heldFluid, tryFillAll);
        }

        sendClientPacket(UPDATE_TANK, buffer -> writeFluidStack(buffer, tank.getFluid()));

        return returnable;
    }

    private ItemStack fillTankFromStack(IFluidHandlerItem fluidHandler, @NotNull FluidStack heldFluid,
                                        boolean tryFillAll) {
        ItemStack heldItem = getSyncManager().getCursorItem();
        if (heldItem.isEmpty()) return ItemStack.EMPTY;

        FluidStack currentFluid = tank.getFluid();
        // Fluid type does not match
        if (currentFluid != null && !currentFluid.isFluidEqual(heldFluid)) return ItemStack.EMPTY;

        int freeSpace = Math.max(0, tank.getCapacity() - tank.getFluidAmount());
        int probeAmount = Math.max(freeSpace, heldFluid.amount);
        if (probeAmount <= 0) return ItemStack.EMPTY;

        int acceptable = tank.fill(GTUtility.copy(probeAmount, heldFluid), false);
        if (acceptable <= 0) return ItemStack.EMPTY;

        FluidStack simDrained = fluidHandler.drain(acceptable, false);
        if (simDrained == null || simDrained.amount <= 0) return ItemStack.EMPTY;

        int singleAccepted = tank.fill(simDrained.copy(), false);
        if (singleAccepted < simDrained.amount) return ItemStack.EMPTY;

        int maxForFreeSpace = Math.max(1, acceptable / simDrained.amount);
        int additional = tryFillAll ? Math.min(maxForFreeSpace, heldItem.getCount()) : 1;
        if (additional <= 0) return ItemStack.EMPTY;
        if (additional > 1) {
            int totalAccepted = tank.fill(GTUtility.copy(simDrained.amount * additional, simDrained), false);
            additional = Math.min(additional, totalAccepted / simDrained.amount);
            if (additional <= 0) return ItemStack.EMPTY;
        }

        FluidStack drained = fluidHandler.drain(simDrained.amount, true);
        if (drained == null || drained.amount != simDrained.amount || !drained.isFluidEqual(simDrained)) {
            return ItemStack.EMPTY;
        }

        FluidStack copiedFluidStack = drained.copy();
        copiedFluidStack.amount = drained.amount * additional;
        int rawFilled = tank.fill(copiedFluidStack, true);
        if (rawFilled <= 0) return ItemStack.EMPTY;

        int filled = Math.min(rawFilled, copiedFluidStack.amount);
        int consumed = Math.min(additional, filled / drained.amount);
        int remainder = filled - consumed * drained.amount;

        boolean partialConsumed = false;
        ItemStack partialResult = ItemStack.EMPTY;
        if (remainder > 0 && heldItem.getCount() > consumed) {
            ItemStack partialCopy = GTUtility.copy(1, heldItem);
            IFluidHandlerItem partialHandler = FluidUtil.getFluidHandler(partialCopy);
            FluidStack simRem = partialHandler != null ? partialHandler.drain(remainder, false) : null;
            if (simRem != null && simRem.amount == remainder && simRem.isFluidEqual(drained)) {
                FluidStack actualRem = partialHandler.drain(remainder, true);
                if (actualRem != null && actualRem.amount == remainder && actualRem.isFluidEqual(drained)) {
                    ItemStack candidate = partialHandler.getContainer();
                    if (!candidate.isEmpty()) {
                        partialResult = candidate.copy();
                        partialResult.setCount(1);
                    }
                    partialConsumed = true;
                    remainder = 0;
                }
            }
        }
        if (remainder > 0) {
            rollbackTankFill(remainder);
        }
        if (consumed <= 0 && !partialConsumed) return ItemStack.EMPTY;

        ItemStack wholeResult = ItemStack.EMPTY;
        if (consumed > 0) {
            ItemStack emptied = fluidHandler.getContainer();
            if (!emptied.isEmpty()) {
                wholeResult = emptied.copy();
                wholeResult.setCount(consumed);
            }
        }
        int totalUsed = consumed + (partialConsumed ? 1 : 0);
        ItemStack returnable = settleCursorItems(heldItem, totalUsed, wholeResult, partialResult);
        playSound(heldFluid, true);
        return returnable;
    }

    private ItemStack drainTankIntoStack(IFluidHandlerItem fluidHandler, FluidStack tankFluid, boolean tryFillAll) {
        ItemStack heldItem = getSyncManager().getCursorItem();
        if (heldItem.isEmpty() || tankFluid == null || tankFluid.amount <= 0) return ItemStack.EMPTY;

        int maxFill = fluidHandler.fill(tankFluid, false);
        if (maxFill <= 0) return ItemStack.EMPTY;

        FluidStack simDrained = tank.drain(maxFill, false);
        if (simDrained == null || simDrained.amount <= 0) return ItemStack.EMPTY;

        int fillable = simDrained.amount == maxFill ? maxFill : fluidHandler.fill(simDrained, false);
        if (fillable <= 0) return ItemStack.EMPTY;

        int additional = tryFillAll ? Math.min(heldItem.getCount(), tankFluid.amount / fillable) : 1;
        if (additional <= 0) return ItemStack.EMPTY;
        if (additional > 1) {
            FluidStack simTotalDrained = tank.drain(fillable * additional, false);
            if (simTotalDrained == null || simTotalDrained.amount < fillable) return ItemStack.EMPTY;
            additional = Math.min(additional, simTotalDrained.amount / fillable);
        }

        FluidStack drained = tank.drain(fillable * additional, true);
        if (drained == null || drained.amount <= 0) return ItemStack.EMPTY;

        int totalDrained = Math.min(drained.amount, fillable * additional);
        int overDrained = drained.amount - totalDrained;
        int fullCount = Math.min(additional, totalDrained / fillable);
        int remainder = totalDrained - fullCount * fillable;

        ItemStack fullContainer = ItemStack.EMPTY;
        if (fullCount > 0) {
            int actualFilled = fluidHandler.fill(GTUtility.copy(fillable, drained), true);
            ItemStack candidate = fluidHandler.getContainer();
            if (actualFilled == fillable && !candidate.isEmpty()) {
                fullContainer = candidate.copy();
                fullContainer.setCount(fullCount);
            } else {
                rollbackTankDrain(drained, drained.amount);
                return ItemStack.EMPTY;
            }
        }

        ItemStack partialContainer = ItemStack.EMPTY;
        if (remainder > 0 && heldItem.getCount() > fullCount) {
            ItemStack partialCopy = GTUtility.copy(1, heldItem);
            IFluidHandlerItem partialHandler = FluidUtil.getFluidHandler(partialCopy);
            int simPartial = partialHandler != null ?
                    partialHandler.fill(GTUtility.copy(remainder, drained), false) : 0;
            if (simPartial == remainder) {
                int actualPartial = partialHandler.fill(GTUtility.copy(remainder, drained), true);
                ItemStack partialCandidate = partialHandler.getContainer();
                if (actualPartial == remainder && !partialCandidate.isEmpty()) {
                    partialContainer = partialCandidate.copy();
                    partialContainer.setCount(1);
                    remainder = 0;
                }
            }
        }
        int rollbackAmount = remainder + overDrained;
        if (rollbackAmount > 0) {
            rollbackTankDrain(drained, rollbackAmount);
        }
        if (fullContainer.isEmpty() && partialContainer.isEmpty()) return ItemStack.EMPTY;

        int totalUsed = fullCount + (!partialContainer.isEmpty() ? 1 : 0);
        ItemStack returnable = settleCursorItems(heldItem, totalUsed, fullContainer, partialContainer);
        playSound(tankFluid, false);
        return returnable;
    }

    private void rollbackTankFill(int amount) {
        FluidStack rolledBack = tank.drain(amount, true);
        int remaining = amount - (rolledBack == null ? 0 : rolledBack.amount);
        if (remaining > 0 && tank instanceof FluidTank fluidTank) {
            FluidStack internal = fluidTank.drainInternal(remaining, true);
            remaining -= internal == null ? 0 : internal.amount;
        }
        if (remaining > 0) {
            GTLog.logger.error("Failed to roll back {} mB filled into tank {} ({} mB unsettled)",
                    amount, tank, remaining);
        }
    }

    private void rollbackTankDrain(FluidStack fluid, int amount) {
        FluidStack restore = GTUtility.copy(amount, fluid);
        if (restore == null) return;
        int restored = tank.fill(restore, true);
        int remaining = amount - restored;
        if (remaining > 0 && tank instanceof FluidTank fluidTank) {
            remaining -= fluidTank.fillInternal(GTUtility.copy(remaining, fluid), true);
        }
        if (remaining > 0) {
            GTLog.logger.error("Failed to roll back {} mB of {} drained from tank {} ({} mB unsettled)",
                    amount, fluid.getFluid().getName(), tank, remaining);
        }
    }

    private ItemStack settleCursorItems(ItemStack heldItem, int totalUsed,
                                        ItemStack wholeStack, ItemStack partialStack) {
        ItemStack returnStack = !wholeStack.isEmpty() ? wholeStack.copy() :
                (!partialStack.isEmpty() ? partialStack.copy() : ItemStack.EMPTY);

        int untouched = heldItem.getCount() - totalUsed;
        if (untouched > 0) {
            ItemStack cursorStack = heldItem.copy();
            cursorStack.setCount(untouched);
            stowItemStack(wholeStack);
            stowItemStack(partialStack);
            getSyncManager().setCursorItem(cursorStack);
        } else if (!partialStack.isEmpty()) {
            stowItemStack(wholeStack);
            getSyncManager().setCursorItem(partialStack);
        } else if (!wholeStack.isEmpty()) {
            int maxStack = Math.max(1, wholeStack.getMaxStackSize());
            while (wholeStack.getCount() > maxStack) {
                addItemToPlayerInventory(wholeStack.splitStack(maxStack));
            }
            getSyncManager().setCursorItem(wholeStack);
        } else {
            getSyncManager().setCursorItem(ItemStack.EMPTY);
        }
        return returnStack;
    }

    private void stowItemStack(ItemStack stack) {
        if (stack.isEmpty()) return;
        int maxStack = Math.max(1, stack.getMaxStackSize());
        while (stack.getCount() > maxStack) {
            addItemToPlayerInventory(stack.splitStack(maxStack));
        }
        addItemToPlayerInventory(stack);
    }

    /** Place an item into the player's inventory, or drop it in-world as an item entity if it cannot fit. */
    private void addItemToPlayerInventory(ItemStack stack) {
        if (stack == null) return;
        var player = getSyncManager().getPlayer();

        if (!player.inventory.addItemStackToInventory(stack) && !player.world.isRemote) {
            EntityItem dropItem = player.entityDropItem(stack, 0);
            if (dropItem != null) dropItem.setPickupDelay(0);
        }
    }

    /**
     * Play the appropriate fluid interaction sound for the fluid. <br />
     * Must be called on server to work correctly
     **/
    protected void playSound(FluidStack fluid, boolean fill) {
        if (fluid == null) return;
        SoundEvent soundEvent;
        if (fill) {
            soundEvent = fluid.getFluid().getFillSound(fluid);
        } else {
            soundEvent = fluid.getFluid().getEmptySound(fluid);
        }
        EntityPlayer player = getSyncManager().getPlayer();
        player.world.playSound(null, player.posX, player.posY + 0.5, player.posZ,
                soundEvent, SoundCategory.PLAYERS, 1.0F, 1.0F);
    }

    public FluidStack getPhantomFluid() {
        return isPhantom() ? phantomFluid : null;
    }

    public FluidStack getLockedFluid() {
        return !isPhantom() && canLockFluid() ? lockedFluid.get() : null;
    }

    public boolean canLockFluid() {
        return jeiHandler != null && lockHandler != null && lockedFluid != null && isLocked != null;
    }

    public void toggleLockFluid() {
        if (!canLockFluid()) return;
        FluidStack currentLocked = getLockedFluid();
        ItemStack cursorItem = getSyncManager().getCursorItem();
        FluidStack heldFluid = GTUtility.copy(1, FluidUtil.getFluidContained(cursorItem));
        if (GTUtility.isEmpty(currentLocked)) {
            if (GTUtility.isEmpty(heldFluid)) {
                return;
            }
            FluidStack tankFluid = getFluid();
            if (!GTUtility.isEmpty(tankFluid) && !tankFluid.isFluidEqual(heldFluid)) {
                return;
            }
            lockFluid(heldFluid);
        } else {
            if (!cursorItem.isEmpty() && !currentLocked.isFluidEqual(heldFluid)) {
                return;
            }
            lockFluid(null);
        }
        syncLockStateToClient();
    }

    protected void syncLockStateToClient() {
        boolean locked = this.isLocked.getAsBoolean();
        FluidStack currentLocked = GTUtility.copy(getLockedFluid());
        this.lastLockedFluid = currentLocked;
        this.lastLocked = locked;
        sendClientPacket(LOCK_FLUID, buffer -> {
            buffer.writeBoolean(locked);
            writeFluidStack(buffer, currentLocked);
        });
    }

    protected void sendClientPacket(int id, @NotNull IPacketWriter writer) {
        syncToClient(id, writer);
    }

    // Matches ModularUI NetworkUtils fluid wire format without triggering its FML side static probe in unit tests.
    public static void writeFluidStack(@NotNull PacketBuffer buffer, @Nullable FluidStack stack) {
        if (stack == null) {
            buffer.writeBoolean(true);
            return;
        }
        buffer.writeBoolean(false);
        buffer.writeCompoundTag(stack.writeToNBT(new NBTTagCompound()));
    }

    public static @Nullable FluidStack readFluidStack(@NotNull PacketBuffer buffer) {
        if (buffer.readBoolean()) {
            return null;
        }
        try {
            return FluidStack.loadFluidStackFromNBT(buffer.readCompoundTag());
        } catch (IOException e) {
            GTLog.logger.error("Failed to read FluidStack from packet buffer", e);
            return null;
        }
    }

    private static final class DecodedFluidPayload {

        static final DecodedFluidPayload MALFORMED = new DecodedFluidPayload(false, null);
        static final DecodedFluidPayload EXPLICIT_NULL = new DecodedFluidPayload(true, null);

        final boolean valid;
        final @Nullable FluidStack stack;

        private DecodedFluidPayload(boolean valid, @Nullable FluidStack stack) {
            this.valid = valid;
            this.stack = stack;
        }
    }

    private static @NotNull DecodedFluidPayload decodeFluidPayload(@NotNull PacketBuffer buf) {
        if (!buf.isReadable()) {
            return DecodedFluidPayload.MALFORMED;
        }
        int nullFlag = buf.readUnsignedByte();
        if (nullFlag == 1) {
            return buf.isReadable() ? DecodedFluidPayload.MALFORMED : DecodedFluidPayload.EXPLICIT_NULL;
        }
        if (nullFlag != 0) {
            return DecodedFluidPayload.MALFORMED;
        }
        NBTTagCompound tag;
        try {
            tag = buf.readCompoundTag();
        } catch (IOException | RuntimeException e) {
            GTLog.logger.error("Could not decode FluidStack payload from packet buffer", e);
            return DecodedFluidPayload.MALFORMED;
        }
        if (tag == null || buf.isReadable()) {
            return DecodedFluidPayload.MALFORMED;
        }
        FluidStack loaded = FluidStack.loadFluidStackFromNBT(tag);
        if (GTUtility.isEmpty(loaded)) {
            return DecodedFluidPayload.MALFORMED;
        }
        return new DecodedFluidPayload(true, loaded);
    }
}
