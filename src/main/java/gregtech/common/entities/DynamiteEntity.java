package gregtech.common.entities;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public class DynamiteEntity extends EntityThrowable {

    private int ticksUntilExplosion;
    private BlockPos blockPosCollidedAt;

    public DynamiteEntity(World worldIn) {
        super(worldIn);
    }

    public DynamiteEntity(World worldIn, double x, double y, double z) {
        super(worldIn, x, y, z);
    }

    public DynamiteEntity(World worldIn, EntityLivingBase throwerIn) {
        super(worldIn, throwerIn);
    }

    @Override
    protected void entityInit() {
        ticksUntilExplosion = DynamiteHelper.rollInitialFuseTicks(world.rand);
    }

    @Override
    protected void onImpact(RayTraceResult result) {
        if (result == null) {
            return;
        }
        int action = DynamiteHelper.resolveImpactAction(result.sideHit);
        if (action == DynamiteHelper.IMPACT_STICK_GROUND) {
            inGround = true;
            blockPosCollidedAt = result.getBlockPos();
        } else if (action == DynamiteHelper.IMPACT_ZERO_Z) {
            this.motionZ = 0;
        } else if (action == DynamiteHelper.IMPACT_ZERO_X) {
            this.motionX = 0;
        } else if (action == DynamiteHelper.IMPACT_ZERO_Y) {
            this.motionY = 0;
        }
    }

    @Override
    public void onUpdate() {
        this.lastTickPosX = this.posX;
        this.lastTickPosY = this.posY;
        this.lastTickPosZ = this.posZ;
        this.onEntityUpdate();

        ticksUntilExplosion--;

        if (DynamiteHelper.shouldSpawnSmokeParticle(world.rand.nextInt(DynamiteHelper.SMOKE_ROLL_BOUND))) {
            world.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, this.posX, this.posY, this.posZ,
                    DynamiteHelper.computeSmokeVelocityAxis(this.motionX),
                    DynamiteHelper.computeSmokeVelocityY(this.motionY, this.inGround),
                    DynamiteHelper.computeSmokeVelocityAxis(this.motionZ));
        }

        if (DynamiteHelper.shouldExplode(ticksUntilExplosion, world.isRemote)) {
            EntityLivingBase thrower = getThrower();
            world.createExplosion(thrower == null ? this : thrower, this.posX, this.posY, this.posZ,
                    DynamiteHelper.EXPLOSION_STRENGTH, true);
            this.setDead();
            return;
        }

        if (this.inGround) {
            if (blockPosCollidedAt == null || this.world.getBlockState(blockPosCollidedAt).getBlock() != Blocks.AIR) {
                return;
            }

            this.inGround = false;
            this.motionX = DynamiteHelper.dampenReleasedMotion(this.motionX, this.rand.nextFloat());
            this.motionY = DynamiteHelper.dampenReleasedMotion(this.motionY, this.rand.nextFloat());
            this.motionZ = DynamiteHelper.dampenReleasedMotion(this.motionZ, this.rand.nextFloat());
        }

        Vec3d vec3d = new Vec3d(this.posX, this.posY, this.posZ);
        Vec3d vec3d1 = new Vec3d(
                DynamiteHelper.computeRayTraceTargetX(this.posX, this.motionX),
                DynamiteHelper.computeRayTraceTargetYZ(this.posY, this.motionY),
                DynamiteHelper.computeRayTraceTargetYZ(this.posZ, this.motionZ));
        RayTraceResult raytraceresult = this.world.rayTraceBlocks(vec3d, vec3d1);

        if (raytraceresult != null) {
            if (raytraceresult.typeOfHit == RayTraceResult.Type.BLOCK &&
                    this.world.getBlockState(raytraceresult.getBlockPos()).getBlock() == Blocks.PORTAL) {
                this.setPortal(raytraceresult.getBlockPos());
            } else if (!net.minecraftforge.event.ForgeEventFactory.onProjectileImpact(this, raytraceresult)) {
                this.onImpact(raytraceresult);
            }
        }

        this.posX += this.motionX;
        this.posY += this.motionY;
        this.posZ += this.motionZ;
        float targetYaw = DynamiteHelper.computeTargetYaw(this.motionX, this.motionZ);
        float targetPitch = DynamiteHelper.computeTargetPitch(this.motionX, this.motionY, this.motionZ);
        this.prevRotationPitch = DynamiteHelper.unwrapPrevAngle(targetPitch, this.prevRotationPitch);
        this.prevRotationYaw = DynamiteHelper.unwrapPrevAngle(targetYaw, this.prevRotationYaw);
        this.rotationPitch = DynamiteHelper.smoothAngle(targetPitch, this.prevRotationPitch);
        this.rotationYaw = DynamiteHelper.smoothAngle(targetYaw, this.prevRotationYaw);

        float gravity = this.getGravityVelocity();
        boolean inWater = this.isInWater();
        if (inWater) {
            for (int j = 0; j < 4; ++j) {
                this.world.spawnParticle(EnumParticleTypes.WATER_BUBBLE,
                        DynamiteHelper.computeWaterBubblePos(this.posX, this.motionX),
                        DynamiteHelper.computeWaterBubblePos(this.posY, this.motionY),
                        DynamiteHelper.computeWaterBubblePos(this.posZ, this.motionZ),
                        this.motionX, this.motionY, this.motionZ);
            }
        }

        float drag = DynamiteHelper.getDragFactor(inWater);
        this.motionX *= drag;
        this.motionY = DynamiteHelper.applyDragAndGravityY(this.motionY, drag, this.hasNoGravity(), gravity);
        this.motionZ *= drag;

        this.setPosition(this.posX, this.posY, this.posZ);
    }
}
