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

    public static final long ELECTRIC_BOAT_CAPACITY = 100_000L;
    public static final int ELECTRIC_BOAT_TIER = GTValues.LV;
    /** EU consumed per tick while the electric boat is propelled forward. */
    private static final long ELECTRIC_DRAIN_PER_TICK = 32L;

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
        if (Double.isNaN(surface)) {
            return;
        }
        double targetMinY = surface - 0.12D;
        double delta = targetMinY - this.posY;
        if (delta > 0.0D) {
            this.motionY = Math.min(0.12D, this.motionY + delta * 0.25D);
        } else if (this.motionY < -0.08D) {
            this.motionY *= 0.5D;
        }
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
                            surface = Math.max(surface,
                                    (double) y + BlockLiquid.getBlockLiquidHeight(state, this.world, pos));
                        }
                    }
                }
            }
        } finally {
            pos.release();
        }
        return surface == Double.NEGATIVE_INFINITY ? Double.NaN : surface;
    }

    private void updateElectricPower(GTBoatType type) {
        if (type != GTBoatType.ELECTRIC_BOAT || this.world.isRemote) {
            return;
        }
        if (this.storedEnergy > 0L && this.isPaddledForward()) {
            this.storedEnergy = Math.max(0L, this.storedEnergy - ELECTRIC_DRAIN_PER_TICK);
        }
        this.setElectricPowered(this.storedEnergy > 0L);
    }

    private void applySpeedBoost(GTBoatType type) {
        if (!this.isPaddledForward()) {
            return;
        }
        double maxSpeed = type.getMaxSpeed(this.isElectricPowered());
        double boostFactor = type.getSpeedBoostFactor();
        if (maxSpeed <= 0.0D || boostFactor <= 1.0D) {
            return;
        }
        double speedSq = this.motionX * this.motionX + this.motionZ * this.motionZ;
        if (speedSq <= 1.0E-8D) {
            return;
        }
        double speed = Math.sqrt(speedSq);
        if (speed >= maxSpeed) {
            return;
        }
        double targetSpeed = Math.min(maxSpeed, speed * boostFactor);
        double scale = targetSpeed / speed;
        this.motionX *= scale;
        this.motionZ *= scale;
    }

    private boolean isPaddledForward() {
        return this.getPaddleState(0) && this.getPaddleState(1);
    }

    protected void dropBoatItems(boolean destroyed) {
        switch (this.getGTBoatType()) {
            case RUBBER_WOOD_BOAT:
                if (destroyed) {
                    this.entityDropItem(MetaBlocks.PLANKS.getItemVariant(BlockGregPlanks.BlockType.RUBBER_PLANK, 3), 0);
                    this.entityDropItem(new ItemStack(Items.STICK, 2), 0);
                } else {
                    this.entityDropItem(MetaItems.RUBBER_WOOD_BOAT.getStackForm(), 0);
                }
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
        if (this.storedEnergy > 0L) {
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
            if (source instanceof EntityDamageSourceIndirect && source.getTrueSource() != null &&
                    this.isPassenger(source.getTrueSource())) {
                return false;
            }
            this.setForwardDirection(-this.getForwardDirection());
            this.setTimeSinceHit(10);
            this.setDamageTaken(this.getDamageTaken() + amount * 10);
            this.markVelocityChanged();
            boolean flag = source.getTrueSource() instanceof EntityPlayer &&
                    ((EntityPlayer) source.getTrueSource()).capabilities.isCreativeMode;

            if (flag || this.getDamageTaken() > 40) {
                if (!flag && this.world.getGameRules().getBoolean("doEntityDrops")) {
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
                if (this.fallDistance > 3) {
                    if (this.status != EntityBoat.Status.ON_LAND) {
                        this.fallDistance = 0;
                        return;
                    }

                    this.fall(this.fallDistance, 1);

                    if (!this.world.isRemote && !this.isDead) {
                        this.setDead();
                        if (this.world.getGameRules().getBoolean("doEntityDrops")) {
                            dropBoatItems(true);
                        }
                    }
                }

                this.fallDistance = 0;
            } else {
                Material material = this.world.getBlockState((new BlockPos(this)).down()).getMaterial();
                if (material != Material.WATER && !(this.getGTBoatType().canSailOnLava() && material == Material.LAVA) &&
                        y < 0) {
                    this.fallDistance = (float) ((double) this.fallDistance - y);
                }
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
        this.storedEnergy = Math.max(0L, Math.min(energy, ELECTRIC_BOAT_CAPACITY));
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
        tag.setString("GTType", this.getGTBoatType().toString());
        tag.setLong("Energy", this.storedEnergy);
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        String name = tag.getString("GTType");
        GTBoatType type = GTBoatType.byName(name);
        if (type == null) {
            GTLog.logger.error("Unknown GT boat type \"{}\" in saved entity data, falling back to RUBBER_WOOD_BOAT",
                    name);
            type = GTBoatType.RUBBER_WOOD_BOAT;
        }
        this.setGTBoatType(type);
        this.setStoredEnergy(tag.getLong("Energy"));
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
