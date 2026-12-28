package gregtech.api.capability.impl;

import gregtech.api.capability.CircuitOrder;
import gregtech.api.capability.ICircuitRecipeInput;
import gregtech.api.capability.INotifiableHandler;
import gregtech.api.items.itemhandlers.GTItemStackHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.recipes.ingredients.IntCircuitIngredient;
import gregtech.api.util.GTLog;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.items.IItemHandlerModifiable;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class GhostCircuitItemStackHandler extends GTItemStackHandler
                                          implements IItemHandlerModifiable, INotifiableHandler {

    /**
     * Special circuit value indicating no circuit value is set.
     */
    public static final int NO_CONFIG = -1;

    /**
     * Special circuit value indicating a custom (non-int-circuit) item is set.
     * 用于标识当前 ghost slot 中存放的是任意自定义物品而非标准 int circuit。
     */
    public static final int CUSTOM_ITEM_CONFIG = -2;

    private final List<MetaTileEntity> notifiableEntities = new ArrayList<>();

    private static final String PENDING_ORDER = "PendingCircuitOrder";
    private @Nullable CircuitOrder pending;
    private @Nullable CircuitRecipeInput pendingInput;
    private boolean committing;
    private int circuitValue = NO_CONFIG;
    private ItemStack circuitStack = ItemStack.EMPTY;

    public GhostCircuitItemStackHandler(@NotNull MetaTileEntity metaTileEntity) {
        this(metaTileEntity, metaTileEntity);
    }

    public GhostCircuitItemStackHandler(@NotNull MetaTileEntity metaTileEntity, @Nullable MetaTileEntity mteToNotify) {
        super(metaTileEntity);
        if (mteToNotify != null) {
            notifiableEntities.add(mteToNotify);
        }
    }

    /**
     * Return the circuit value, or {@link GhostCircuitItemStackHandler#NO_CONFIG} if
     * no circuit value is set.
     *
     * @return A valid circuit value if present, otherwise {@link GhostCircuitItemStackHandler#NO_CONFIG}
     */
    public int getCircuitValue() {
        return this.circuitValue;
    }

    /**
     * Returns whether this instance contains valid circuit value.
     *
     * @return Whether this instance contains valid circuit value.
     */
    public boolean hasCircuitValue() {
        return this.circuitValue != NO_CONFIG;
    }

    /**
     * Returns whether this instance contains a custom (non-int-circuit) item.
     * 判断当前 ghost slot 是否存放了自定义物品。
     *
     * @return Whether this instance contains a custom item.
     */
    public boolean hasCustomStack() {
        return this.circuitValue == CUSTOM_ITEM_CONFIG && !this.circuitStack.isEmpty();
    }

    /**
     * Set the circuit value of this inventory to given value and update the item. The item is set to circuit item
     * with corresponding int value, or an empty itemstack if {@link GhostCircuitItemStackHandler#NO_CONFIG} is given.
     * <p>
     * The value is expected to be either a valid circuit value
     * ({@link IntCircuitIngredient#CIRCUIT_MIN} ~ {@link IntCircuitIngredient#CIRCUIT_MAX}, both inclusive)
     * or {@link GhostCircuitItemStackHandler#NO_CONFIG}; any other value will produce IllegalArgumentException.
     *
     * @param config New config value
     * @throws IllegalArgumentException On invalid input
     */
    public void setCircuitValue(int config) {
        if (isReserved()) return;
        writeConfiguration(config);
    }

    private void writeConfiguration(int config) {
        if (config == NO_CONFIG) {
            this.circuitValue = NO_CONFIG;
            this.circuitStack = ItemStack.EMPTY;
        } else if (config >= IntCircuitIngredient.CIRCUIT_MIN && config <= IntCircuitIngredient.CIRCUIT_MAX) {
            this.circuitValue = config;
            this.circuitStack = IntCircuitIngredient.getIntegratedCircuit(config);
        } else {
            throw new IllegalArgumentException("Circuit value out of range: " + config);
        }
        for (MetaTileEntity mte : notifiableEntities) {
            if (mte != null && mte.isValid()) {
                addToNotifiedList(mte, this, false);
            }
        }
    }

    /**
     * Set the circuit value of this inventory from given item. Circuit value is set to valid circuit value only if
     * the supplied item is int circuit; providing any other item will set the circuit value to {@link
     * GhostCircuitItemStackHandler#NO_CONFIG}.
     *
     * @param stack Item stack to read circuit value from
     */
    public void setCircuitValueFromStack(@NotNull ItemStack stack) {
        setCircuitValue(!stack.isEmpty() && IntCircuitIngredient.isIntegratedCircuit(stack) ?
                IntCircuitIngredient.getCircuitConfiguration(stack) : NO_CONFIG);
    }

    /**
     * Add given value to preexisting circuit value. The resulting value is capped in range of valid circuit value.
     * If there was no circuit value present, this method does nothing.
     *
     * @param configDelta Amount of circuit value to add, can be negative
     */
    public void addCircuitValue(int configDelta) {
        if (GhostSlotMath.isConfigurableIndex(getCircuitValue(), NO_CONFIG, CUSTOM_ITEM_CONFIG)) {
            setCircuitValue(GhostSlotMath.addIndexClamped(getCircuitValue(), configDelta,
                    IntCircuitIngredient.CIRCUIT_MIN, IntCircuitIngredient.CIRCUIT_MAX,
                    NO_CONFIG, CUSTOM_ITEM_CONFIG));
        }
    }

    /**
     * 设置任意自定义物品到 ghost slot 中。
     * 此方法不会修改原有的 int circuit 选择 UI 行为。
     * 配方系统会把此物品当作虚拟输入参与匹配。
     *
     * @param stack 要设置的自定义物品，传入 EMPTY 则清空
     */
    public void setCustomStack(@NotNull ItemStack stack) {
        if (isReserved()) return;
        if (stack.isEmpty()) {
            this.circuitValue = NO_CONFIG;
            this.circuitStack = ItemStack.EMPTY;
        } else {
            this.circuitValue = CUSTOM_ITEM_CONFIG;
            this.circuitStack = stack.copy();
            this.circuitStack.setCount(1);
        }
        for (MetaTileEntity mte : notifiableEntities) {
            if (mte != null && mte.isValid()) {
                addToNotifiedList(mte, this, false);
            }
        }
    }

    @Override
    public void setStackInSlot(int slot, @NotNull ItemStack stack) {
        validateSlot(slot);
        setCircuitValueFromStack(stack);
    }

    @Override
    public int getSlots() {
        return 1;
    }

    @NotNull
    @Override
    public ItemStack getStackInSlot(int slot) {
        validateSlot(slot);
        return this.circuitStack;
    }

    @NotNull
    @Override
    public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        validateSlot(slot);
        return stack; // reject all item insertions
    }

    @NotNull
    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (amount <= 0 || isReserved()) return ItemStack.EMPTY;
        validateSlot(slot);
        if (!simulate) {
            setCircuitValue(NO_CONFIG);
        }
        return this.circuitStack;
    }

    @Override
    public int getSlotLimit(int slot) {
        validateSlot(slot);
        return 1;
    }

    protected void validateSlot(int slot) {
        if (slot != 0) throw new IndexOutOfBoundsException("Slot index out of bounds: " + slot);
    }

    @Override
    public void addNotifiableMetaTileEntity(MetaTileEntity metaTileEntity) {
        if (metaTileEntity == null) return;
        this.notifiableEntities.add(metaTileEntity);
    }

    @Override
    public void removeNotifiableMetaTileEntity(MetaTileEntity metaTileEntity) {
        this.notifiableEntities.remove(metaTileEntity);
    }

    @Nullable CircuitOrder pendingOrder() {
        return pending;
    }

    void beginCommit(int config) {
        committing = true;
        setPending(null);
        writeConfiguration(config);
    }

    void finishCommit(CircuitOrder order) {
        setPending(order);
        committing = false;
    }

    void abortCommit(int previous) {
        try {
            setPending(null);
            writeConfiguration(previous);
        } finally {
            committing = false;
        }
    }

    private void setPending(@Nullable CircuitOrder order) {
        if (pendingInput != null) pendingInput.watch(false);
        pending = order;
        pendingInput = order != null && getMetaTileEntity() instanceof ICircuitRecipeInput source ?
                source.getCircuitInput() : null;
        if (pendingInput != null) pendingInput.watch(true);
    }

    public boolean isReserved() {
        if (committing) return true;
        if (pendingInput != null) pendingInput.releaseIfConsumed();
        return pending != null;
    }

    void releaseOrder() {
        setPending(null);
        getMetaTileEntity().markDirty();
    }

    public void write(@NotNull NBTTagCompound tag) {
        tag.removeTag("GhostCircuit");
        tag.removeTag("GhostCustomItem");
        tag.removeTag(PENDING_ORDER);
        if (pending != null) tag.setTag(PENDING_ORDER, pending.serializeNBT());
        if (this.circuitValue == CUSTOM_ITEM_CONFIG && !this.circuitStack.isEmpty()) {
            // 存储自定义物品
            tag.setTag("GhostCustomItem", this.circuitStack.writeToNBT(new NBTTagCompound()));
        } else if (this.circuitValue != NO_CONFIG) {
            tag.setByte("GhostCircuit", (byte) this.circuitValue);
        }
    }

    public void read(@NotNull NBTTagCompound tag) {
        setPending(null);
        // 优先读取自定义物品
        if (tag.hasKey("GhostCustomItem", Constants.NBT.TAG_COMPOUND)) {
            ItemStack customStack = new ItemStack(tag.getCompoundTag("GhostCustomItem"));
            if (!customStack.isEmpty()) {
                setCustomStack(customStack);
                return;
            }
        }
        // 回退到标准 int circuit
        int circuitValue = tag.hasKey("GhostCircuit", Constants.NBT.TAG_ANY_NUMERIC) ? tag.getInteger("GhostCircuit") :
                NO_CONFIG;
        if (circuitValue < IntCircuitIngredient.CIRCUIT_MIN || circuitValue > IntCircuitIngredient.CIRCUIT_MAX)
            circuitValue = NO_CONFIG;
        setCircuitValue(circuitValue);
        if (!tag.hasKey(PENDING_ORDER)) return;
        MetaTileEntity owner = getMetaTileEntity();
        CircuitOrder order;
        try {
            order = CircuitOrder.fromNBT(tag.getCompoundTag(PENDING_ORDER));
        } catch (IllegalArgumentException invalidStack) {
            GTLog.logger.warn("Discarding unreadable {} for {} at {}", PENDING_ORDER, owner.metaTileEntityId,
                    owner.getPos(), invalidStack);
            return;
        }
        if (order == null || order.getIntent().getConfiguration() != circuitValue) {
            GTLog.logger.warn("Discarding invalid or unresolved {} for {} at {}", PENDING_ORDER,
                    owner.metaTileEntityId, owner.getPos());
            return;
        }
        setPending(order);
        AbstractRecipeLogic logic = owner.getRecipeLogic();
        if (logic != null) logic.circuitOrders.reset();
    }
}
