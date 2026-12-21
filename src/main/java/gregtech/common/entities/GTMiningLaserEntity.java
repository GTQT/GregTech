package gregtech.common.entities;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.MultiPartEntityPart;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSourceIndirect;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Explosion;
import net.minecraft.world.World;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.registry.IThrowableEntity;

import java.util.ArrayList;
import java.util.List;

public class GTMiningLaserEntity extends Entity implements IThrowableEntity {

    public float range;
    public float power;
    public int blockBreaks;
    public boolean explosive;
    public boolean smelt;
    private EntityLivingBase owner;
    private int ticksInAir;

    public GTMiningLaserEntity(World world) {
        super(world);
        setSize(0.8F, 0.8F);
        ignoreFrustumCheck = true;
    }

    public GTMiningLaserEntity(World world, Vec3d start, Vec3d motion, EntityLivingBase owner, float range, float power,
                               int blockBreaks, boolean explosive, boolean smelt) {
        this(world);
        this.owner = owner;
        setPosition(start.x, start.y, start.z);
        setLaserHeading(motion.x, motion.y, motion.z);
        this.range = range;
        this.power = power;
        this.blockBreaks = blockBreaks;
        this.explosive = explosive;
        this.smelt = smelt;
    }

    @Override
    protected void entityInit() {}

    private void setLaserHeading(double x, double y, double z) {
        double length = GTMiningLaserHelper.computeHeadingLength(x, y, z);
        if (!GTMiningLaserHelper.isValidHeadingLength(length)) {
            setDead();
            return;
        }
        motionX = x / length;
        motionY = y / length;
        motionZ = z / length;
        prevRotationYaw = rotationYaw = GTMiningLaserHelper.computeYawDegrees(motionX, motionZ);
        prevRotationPitch = rotationPitch = GTMiningLaserHelper.computePitchDegrees(motionX, motionY, motionZ);
    }

    @Override
    public void setVelocity(double x, double y, double z) {
        setLaserHeading(x, y, z);
    }

    @Override
    public void onUpdate() {
        super.onUpdate();

        spawnTrailParticles();

        if (world.isRemote) {
            setPosition(posX + motionX, posY + motionY, posZ + motionZ);
            return;
        }

        if (GTMiningLaserHelper.isLaserExpired(range, power, blockBreaks)) {
            if (explosive) {
                explode();
            }
            setDead();
            return;
        }

        ticksInAir++;
        Vec3d oldPosition = new Vec3d(posX, posY, posZ);
        Vec3d newPosition = oldPosition.add(motionX, motionY, motionZ);
        RayTraceResult blockHit = world.rayTraceBlocks(oldPosition, newPosition, false, true, false);
        if (blockHit != null) {
            newPosition = blockHit.hitVec;
        }

        Entity hitEntity = findHitEntity(oldPosition, newPosition);
        RayTraceResult result = hitEntity == null ? blockHit : new RayTraceResult(hitEntity);

        if (result != null && result.typeOfHit != RayTraceResult.Type.MISS) {
            if (explosive) {
                explode();
                setDead();
                return;
            }

            if (result.typeOfHit == RayTraceResult.Type.ENTITY) {
                if (!hitEntity(result.entityHit)) {
                    if (blockHit != null) {
                        hitBlock(blockHit.getBlockPos(), blockHit.sideHit);
                    } else {
                        power = GTMiningLaserHelper.decayPowerInAir(power);
                    }
                }
            } else if (result.typeOfHit == RayTraceResult.Type.BLOCK) {
                if (!hitBlock(result.getBlockPos(), result.sideHit)) {
                    power = GTMiningLaserHelper.decayPowerInAir(power);
                }
            }
        } else {
            power = GTMiningLaserHelper.decayPowerInAir(power);
        }

        setPosition(posX + motionX, posY + motionY, posZ + motionZ);
        range = GTMiningLaserHelper.decrementRange(range, motionX, motionY, motionZ);
        if (isInWater()) {
            setDead();
        }
    }

    private Entity findHitEntity(Vec3d oldPosition, Vec3d newPosition) {
        Entity hitEntity = null;
        double hitDistance = 0.0D;
        AxisAlignedBB searchBox = getEntityBoundingBox().expand(motionX, motionY, motionZ).grow(1.0D);

        for (Entity entity : world.getEntitiesWithinAABBExcludingEntity(this, searchBox)) {
            if (!GTMiningLaserHelper.canHitEntity(entity.canBeCollidedWith(), entity == owner, ticksInAir)) {
                continue;
            }

            AxisAlignedBB hitBox = entity.getEntityBoundingBox().grow(GTMiningLaserHelper.ENTITY_HITBOX_GROW);
            RayTraceResult intercept = hitBox.calculateIntercept(oldPosition, newPosition);
            if (intercept == null) {
                continue;
            }

            double distance = oldPosition.distanceTo(intercept.hitVec);
            if (GTMiningLaserHelper.isCloserEntityHit(hitEntity != null, distance, hitDistance)) {
                hitEntity = entity;
                hitDistance = distance;
            }
        }

        return hitEntity;
    }

    private boolean hitEntity(Entity entity) {
        int damage = GTMiningLaserHelper.computeEntityDamage(power);
        if (damage > 0) {
            entity.setFire(GTMiningLaserHelper.computeFireDurationSeconds(damage, smelt));
            DamageSource source = new EntityDamageSourceIndirect("arrow", this, owner).setProjectile();
            entity.attackEntityFrom(source, damage);
        }

        if (entity instanceof MultiPartEntityPart &&
                ((MultiPartEntityPart) entity).parent instanceof EntityDragon) {
            EntityDragon dragon = (EntityDragon) ((MultiPartEntityPart) entity).parent;
            if (dragon.getHealth() <= 0.0F) {
                setDead();
            }
        }

        setDead();
        return true;
    }

    private boolean hitBlock(BlockPos pos, EnumFacing side) {
        IBlockState state = world.getBlockState(pos);
        Block block = state.getBlock();
        if (block.isAir(state, world, pos) || isGlassLike(block)) {
            return false;
        }

        if (owner instanceof EntityPlayer) {
            BlockEvent.BreakEvent event = new BlockEvent.BreakEvent(world, pos, state, (EntityPlayer) owner);
            if (net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event) || event.getResult() == Event.Result.DENY) {
                setDead();
                return true;
            }
        }

        float hardness = state.getBlockHardness(world, pos);
        if (GTMiningLaserHelper.isUnbreakableHardness(hardness)) {
            setDead();
            return true;
        }

        power = GTMiningLaserHelper.computeRemainingPowerAfterBlock(power, hardness);
        if (!GTMiningLaserHelper.hasEnoughPowerToBreak(power)) {
            return true;
        }

        Material material = state.getMaterial();
        int dropMode = GTMiningLaserHelper.resolveBlockDropMode(material == Material.TNT, smelt,
                material == Material.ICE);
        List<ItemStack> replacements = null;

        if (dropMode == GTMiningLaserHelper.DROP_MODE_EXPLODE_TNT) {
            block.onBlockExploded(world, pos, new Explosion(world, this,
                    pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, 1.0F, false, true));
        } else if (dropMode == GTMiningLaserHelper.DROP_MODE_SMELT) {
            for (ItemStack drop : block.getDrops(world, pos, state, 0)) {
                ItemStack result = FurnaceRecipes.instance().getSmeltingResult(drop);
                if (!result.isEmpty()) {
                    int smeltedCount = GTMiningLaserHelper.computeSmeltedDropCount(result.getCount(), drop.getCount());
                    if (smeltedCount > 0) {
                        ItemStack replacement = result.copy();
                        replacement.setCount(smeltedCount);
                        if (replacements == null) {
                            replacements = new ArrayList<>();
                        }
                        replacements.add(replacement);
                    }
                }
            }
        }

        boolean hasReplacements = replacements != null && !replacements.isEmpty();
        if (GTMiningLaserHelper.shouldSpawnNormalBlockDrops(dropMode, hasReplacements)) {
            block.dropBlockAsItemWithChance(world, pos, state, GTMiningLaserHelper.DROP_CHANCE, 0);
        }

        world.setBlockToAir(pos);
        if (hasReplacements) {
            for (ItemStack replacement : replacements) {
                dropStack(pos, replacement);
                power = 0.0F;
            }
        }

        if (GTMiningLaserHelper.shouldIgniteBlock(
                world.rand.nextInt(GTMiningLaserHelper.IGNITE_CHANCE_DENOMINATOR), material.getCanBurn())) {
            world.setBlockState(pos, Blocks.FIRE.getDefaultState());
        }

        blockBreaks--;
        return true;
    }

    private boolean isGlassLike(Block block) {
        return block == Blocks.GLASS ||
                block == Blocks.STAINED_GLASS ||
                block == Blocks.GLASS_PANE ||
                block == Blocks.STAINED_GLASS_PANE;
    }

    private void dropStack(BlockPos pos, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        EntityItem entityItem = new EntityItem(world, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, stack);
        entityItem.setDefaultPickupDelay();
        world.spawnEntity(entityItem);
    }

    private void explode() {
        world.createExplosion(this, posX, posY, posZ, GTMiningLaserHelper.EXPLOSION_POWER, true);
    }

    private void spawnTrailParticles() {
        if (!world.isRemote) {
            return;
        }

        for (int i = 0; i < GTMiningLaserHelper.TRAIL_PARTICLE_STEPS; i++) {
            double x = GTMiningLaserHelper.computeTrailCoord(posX, motionX, i);
            double y = GTMiningLaserHelper.computeTrailCoord(posY, motionY, i);
            double z = GTMiningLaserHelper.computeTrailCoord(posZ, motionZ, i);
            if (smelt) {
                world.spawnParticle(EnumParticleTypes.FLAME, x, y, z, 0.0D, 0.0D, 0.0D);
            } else {
                world.spawnParticle(EnumParticleTypes.REDSTONE, x, y, z, 1.0D, 0.0D, 0.0D);
            }
        }
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound compound) {
        GTMiningLaserHelper.writeLaserNbt(compound, range, power, blockBreaks, explosive, smelt);
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound compound) {
        range = GTMiningLaserHelper.readRange(compound);
        power = GTMiningLaserHelper.readPower(compound);
        blockBreaks = GTMiningLaserHelper.readBlockBreaks(compound);
        explosive = GTMiningLaserHelper.readExplosive(compound);
        smelt = GTMiningLaserHelper.readSmelt(compound);
    }

    @Override
    public Entity getThrower() {
        return owner;
    }

    @Override
    public void setThrower(Entity entity) {
        if (entity instanceof EntityLivingBase) {
            owner = (EntityLivingBase) entity;
        }
    }
}
