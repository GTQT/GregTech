package gregtech.common.entities;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.util.GTLog;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.blocks.wood.BlockGregPlanks;
import gregtech.common.items.MetaItems;

import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSourceIndirect;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;

public class GTBoatEntity extends EntityBoat {

    private static final DataParameter<Integer> GT_BOAT_TYPE = EntityDataManager.createKey(GTBoatEntity.class,
            DataSerializers.VARINT);
    private static final DataParameter<Boolean> ELECTRIC_POWERED = EntityDataManager.createKey(GTBoatEntity.class,
            DataSerializers.BOOLEAN);

    public static final long ELECTRIC_BOAT_CAPACITY = GTBoatHelper.ELECTRIC_BOAT_CAPACITY;
    public static final int ELECTRIC_BOAT_TIER = GTValues.LV;

    private long storedEnergy;

    public GTBoatEntity(World world) {
        super(world);
    }

    public GTBoatEntity(World world, double x, double y, double z) {
        super(world, x, y, z);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataManager.register(GT_BOAT_TYPE, GTBoatType.RUBBER_WOOD_BOAT.ordinal());
        this.dataManager.register(ELECTRIC_POWERED, false);
    }

    @Override
    public void onUpdate() {
        GTBoatType type = this.getGTBoatType();
        this.isImmuneToFire = type.canSailOnLava();

        super.onUpdate();

        if (type.canSailOnLava() && this.isTouchingLava()) {
            this.floatOnLava();
        }
        this.updateElectricPower(type);
        this.applySpeedBoost(type);
    }

    /**
     * Unlike {@link #isInLava()}, which shrinks the bounding box by 0.4 blocks vertically, this also
     * detects shallow contact. A boat is only 0.5625 blocks tall, so the vanilla check is unreliable.
     */
    private boolean isTouchingLava() {
        return this.world.isMaterialInBB(this.getEntityBoundingBox().grow(0.0D, 0.05D, 0.0D), Material.LAVA);
    }

    /**
     * Keeps the lava-proof boat buoyant on the lava surface. Vanilla boat physics only recognize
     * {@link Material#WATER}, so the upward motion has to be restored manually.
     */
    private void floatOnLava() {
        double surface = this.findLavaSurface();
        this.motionY = GTBoatHelper.computeLavaBuoyancyMotionY(this.posY, this.motionY, surface);
    }

    private double findLavaSurface() {
        AxisAlignedBB box = this.getEntityBoundingBox();
        int minX = MathHelper.floor(box.minX);
        int maxX = MathHelper.ceil(box.maxX);
        int minY = MathHelper.floor(box.minY) - 1;
        int maxY = MathHelper.ceil(box.maxY) + 1;
        int minZ = MathHelper.floor(box.minZ);
        int maxZ = MathHelper.ceil(box.maxZ);
        double surface = Double.NEGATIVE_INFINITY;
        BlockPos.PooledMutableBlockPos pos = BlockPos.PooledMutableBlockPos.retain();
        try {
            for (int x = minX; x < maxX; x++) {
                for (int y = minY; y <= maxY; y++) {
                    for (int z = minZ; z < maxZ; z++) {
                        pos.setPos(x, y, z);
                        IBlockState state = this.world.getBlockState(pos);
                        if (state.getMaterial() == Material.LAVA) {
                            surface = GTBoatHelper.accumulateLavaSurface(surface, y,
                                    BlockLiquid.getBlockLiquidHeight(state, this.world, pos));
                        }
                    }
                }
            }
        } finally {
            pos.release();
        }
        return GTBoatHelper.finalizeLavaSurface(surface);
    }

    private void updateElectricPower(GTBoatType type) {
        if (!GTBoatHelper.shouldUpdateElectricPower(type, this.world.isRemote)) {
            return;
        }
        this.storedEnergy = GTBoatHelper.consumeElectricTick(this.storedEnergy, this.isPaddledForward());
        this.setElectricPowered(GTBoatHelper.isElectricPowered(this.storedEnergy));
    }

    private void applySpeedBoost(GTBoatType type) {
        double scale = GTBoatHelper.computeSpeedBoostScale(this.isPaddledForward(), type, this.isElectricPowered(),
                this.motionX, this.motionZ);
        if (scale != 1.0D) {
            this.motionX *= scale;
            this.motionZ *= scale;
        }
    }

    private boolean isPaddledForward() {
        return GTBoatHelper.isPaddledForward(this.getPaddleState(0), this.getPaddleState(1));
    }

    protected void dropBoatItems(boolean destroyed) {
        GTBoatType type = this.getGTBoatType();
        if (GTBoatHelper.shouldDropDestroyedWoodParts(type, destroyed)) {
            this.entityDropItem(MetaBlocks.PLANKS.getItemVariant(BlockGregPlanks.BlockType.RUBBER_PLANK,
                    GTBoatHelper.DESTROYED_RUBBER_PLANK_COUNT), 0);
            this.entityDropItem(new ItemStack(Items.STICK, GTBoatHelper.DESTROYED_STICK_COUNT), 0);
            return;
        }
        switch (type) {
            case RUBBER_WOOD_BOAT:
                this.entityDropItem(MetaItems.RUBBER_WOOD_BOAT.getStackForm(), 0);
                break;
            case TREATED_WOOD_BOAT:
                this.entityDropItem(MetaItems.TREATED_WOOD_BOAT.getStackForm(), 0);
                break;
            case CARBON_FIBER_BOAT:
                this.entityDropItem(MetaItems.CARBON_FIBER_BOAT.getStackForm(), 0);
                break;
            case ELECTRIC_BOAT:
                this.entityDropItem(this.createElectricBoatDrop(), 0);
                break;
        }
    }

    private ItemStack createElectricBoatDrop() {
        ItemStack stack = MetaItems.ELECTRIC_BOAT.getStackForm();
        if (GTBoatHelper.shouldChargeElectricDrop(this.storedEnergy)) {
            IElectricItem electricItem = stack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
            if (electricItem != null) {
                electricItem.charge(this.storedEnergy, electricItem.getTier(), true, false);
            }
        }
        return stack;
    }

    // override to change boat drop
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (this.isEntityInvulnerable(source)) {
            return false;
        }
        if (!this.world.isRemote && !this.isDead) {
            boolean indirect = source instanceof EntityDamageSourceIndirect;
            boolean hasTrueSource = indirect && source.getTrueSource() != null;
            boolean passengerHit = hasTrueSource && this.isPassenger(source.getTrueSource());
            if (GTBoatHelper.isIndirectSelfPassengerHit(indirect, hasTrueSource, passengerHit)) {
                return false;
            }
            this.setForwardDirection(-this.getForwardDirection());
            this.setTimeSinceHit(10);
            float nextDamage = GTBoatHelper.computeNextDamageTaken(this.getDamageTaken(), amount);
            this.setDamageTaken(nextDamage);
            this.markVelocityChanged();
            boolean creative = source.getTrueSource() instanceof EntityPlayer &&
                    ((EntityPlayer) source.getTrueSource()).capabilities.isCreativeMode;

            if (GTBoatHelper.shouldBreakOnAttack(creative, nextDamage)) {
                if (GTBoatHelper.shouldDropOnAttackBreak(creative,
                        !creative && this.world.getGameRules().getBoolean("doEntityDrops"))) {
                    dropBoatItems(false);
                }

                this.setDead();
            }

        }
        return true;
    }

    // override to change boat drop
    @Override
    protected void updateFallState(double y, boolean onGroundIn, IBlockState state, BlockPos pos) {
        this.lastYd = this.motionY;

        if (!this.isRiding()) {
            if (onGroundIn) {
                if (GTBoatHelper.shouldCrashOnLanding(this.fallDistance, this.status == EntityBoat.Status.ON_LAND)) {
                    this.fall(this.fallDistance, 1);

                    if (!this.world.isRemote && !this.isDead) {
                        this.setDead();
                        if (this.world.getGameRules().getBoolean("doEntityDrops")) {
                            dropBoatItems(true);
                        }
                    }
                }

                this.fallDistance = 0;
            } else if (y < 0.0D) {
                Material material = this.world.getBlockState((new BlockPos(this)).down()).getMaterial();
                this.fallDistance = GTBoatHelper.accumulateFallDistance(this.fallDistance, y,
                        material == Material.WATER, material == Material.LAVA,
                        this.getGTBoatType().canSailOnLava());
            }
        }
    }

    @Override
    public ItemStack getPickedResult(RayTraceResult ray) {
        switch (getGTBoatType()) {
            case RUBBER_WOOD_BOAT:
                return MetaItems.RUBBER_WOOD_BOAT.getStackForm();
            case TREATED_WOOD_BOAT:
                return MetaItems.TREATED_WOOD_BOAT.getStackForm();
            case CARBON_FIBER_BOAT:
                return MetaItems.CARBON_FIBER_BOAT.getStackForm();
            case ELECTRIC_BOAT:
                return MetaItems.ELECTRIC_BOAT.getStackForm();
            default:
                return ItemStack.EMPTY;
        }
    }

    /**
     * @deprecated Vanilla boat types do not affect GTBoat instances; use
     *             {@link GTBoatEntity#setGTBoatType(GTBoatType)}.
     */
    @Deprecated
    @Override
    public void setBoatType(Type type) {
        super.setBoatType(type);
    }

    /**
     * @deprecated Vanilla boat types do not affect GTBoat instances; use {@link GTBoatEntity#getGTBoatType()}.
     */
    @Deprecated
    @Override
    public Type getBoatType() {
        return super.getBoatType();
    }

    public void setGTBoatType(GTBoatType type) {
        this.dataManager.set(GT_BOAT_TYPE, type.ordinal());
    }

    public GTBoatType getGTBoatType() {
        return GTBoatType.byId(this.dataManager.get(GT_BOAT_TYPE));
    }

    public void setStoredEnergy(long energy) {
        this.storedEnergy = GTBoatHelper.clampStoredEnergy(energy);
    }

    public long getStoredEnergy() {
        return this.storedEnergy;
    }

    public void setElectricPowered(boolean powered) {
        this.dataManager.set(ELECTRIC_POWERED, powered);
    }

    public boolean isElectricPowered() {
        return this.dataManager.get(ELECTRIC_POWERED);
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        GTBoatHelper.writeBoatNbt(tag, this.getGTBoatType(), this.storedEnergy);
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        String name = GTBoatHelper.readBoatTypeName(tag);
        GTBoatType type = GTBoatType.byName(name);
        if (type == null) {
            GTLog.logger.error("Unknown GT boat type \"{}\" in saved entity data, falling back to RUBBER_WOOD_BOAT",
                    name);
            type = GTBoatType.RUBBER_WOOD_BOAT;
        }
        this.setGTBoatType(type);
        this.storedEnergy = GTBoatHelper.readBoatEnergy(tag);
    }

    public enum GTBoatType {

        // The caps are slightly above the desired travel speed because vanilla boats apply their 0.9 momentum
        // multiplier before moving, while this boost is applied afterwards.
        RUBBER_WOOD_BOAT(0.0D, 0.0D, 1.0D, false),
        TREATED_WOOD_BOAT(0.0D, 0.0D, 1.0D, false),
        CARBON_FIBER_BOAT(1.12D, 1.12D, 1.25D, true),
        ELECTRIC_BOAT(0.62D, 2.73D, 1.4D, false);

        private final double maxSpeed;
        private final double poweredMaxSpeed;
        private final double speedBoostFactor;
        private final boolean sailOnLava;

        GTBoatType(double maxSpeed, double poweredMaxSpeed, double speedBoostFactor, boolean sailOnLava) {
            this.maxSpeed = maxSpeed;
            this.poweredMaxSpeed = poweredMaxSpeed;
            this.speedBoostFactor = speedBoostFactor;
            this.sailOnLava = sailOnLava;
        }

        /**
         * Maximum horizontal speed in blocks per tick. Zero keeps the vanilla boat speed.
         *
         * @param powered whether the boat currently has the energy needed for its powered speed
         */
        public double getMaxSpeed(boolean powered) {
            return powered ? this.poweredMaxSpeed : this.maxSpeed;
        }

        public double getSpeedBoostFactor() {
            return this.speedBoostFactor;
        }

        public boolean canSailOnLava() {
            return this.sailOnLava;
        }

        public static GTBoatType byId(int id) {
            GTBoatType[] types = values();
            return id >= 0 && id < types.length ? types[id] : RUBBER_WOOD_BOAT;
        }

        public static GTBoatType byName(String name) {
            for (GTBoatType type : values()) {
                if (type.name().equals(name)) {
                    return type;
                }
            }
            return null;
        }
    }
}
