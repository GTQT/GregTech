package gregtech.common.entities;

import gregtech.api.util.GTTeleporter;
import gregtech.api.util.TeleportHandler;
import gregtech.core.sound.GTSoundEvents;

import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.List;

public class PortalEntity extends Entity {

    private double targetX = 0;
    private double targetY = 0;
    private double targetZ = 0;

    private int targetDim = 0;

    private int timeToDespawn = PortalHelper.DEFAULT_LIFETIME_TICKS;

    public PortalEntity(World worldIn) {
        super(worldIn);
        rideCooldown = -1;
    }

    public PortalEntity(World worldIn, double x, double y, double z) {
        super(worldIn);
        this.setPosition(x, y, z);
        rideCooldown = -1;
    }

    @Override
    protected void entityInit() {}

    @Override
    public void readEntityFromNBT(NBTTagCompound nbtTagCompound) {
        this.targetX = PortalHelper.readTargetX(nbtTagCompound);
        this.targetY = PortalHelper.readTargetY(nbtTagCompound);
        this.targetZ = PortalHelper.readTargetZ(nbtTagCompound);
        this.targetDim = PortalHelper.readTargetDim(nbtTagCompound);
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound nbtTagCompound) {
        PortalHelper.writeTargetToNbt(nbtTagCompound, this.targetDim, this.targetX, this.targetY, this.targetZ);
    }

    @Override
    public void onUpdate() {
        if (PortalHelper.shouldDespawn(timeToDespawn)) {
            this.setDead();
            return;
        }
        if (!this.world.isRemote) {
            this.setFlag(6, this.isGlowing());
        }

        int soundCue = PortalHelper.resolveSoundCue(timeToDespawn);
        if (soundCue == PortalHelper.SOUND_OPENING) {
            this.playSound(GTSoundEvents.PORTAL_OPENING, PortalHelper.SOUND_VOLUME, PortalHelper.SOUND_PITCH);
        } else if (soundCue == PortalHelper.SOUND_CLOSING) {
            this.playSound(GTSoundEvents.PORTAL_CLOSING, PortalHelper.SOUND_VOLUME, PortalHelper.SOUND_PITCH);
        }

        this.onEntityUpdate();

        if (!this.world.isRemote) {
            List<Entity> list = this.world.getEntitiesInAABBexcluding(this, this.getEntityBoundingBox(), null);
            for (Entity entity : list) {
                if (PortalHelper.shouldTeleportEntity(entity instanceof PortalEntity)) {
                    Vec3d look = entity.getLookVec();
                    GTTeleporter teleporter = new GTTeleporter(TeleportHandler.getWorldByDimensionID(targetDim),
                            targetX, targetY, targetZ);
                    TeleportHandler.teleport(entity, targetDim, teleporter,
                            PortalHelper.computeTeleportDestCoord(targetX, look.x), targetY,
                            PortalHelper.computeTeleportDestCoord(targetZ, look.z));
                }
            }
        }
        timeToDespawn = PortalHelper.nextTimeToDespawn(timeToDespawn);
    }

    @Override
    public void setRotation(float yaw, float pitch) {
        super.setRotation(yaw, pitch);
    }

    public void setTargetCoordinates(int dimension, double x, double y, double z) {
        this.targetDim = dimension;
        this.targetX = x;
        this.targetY = y;
        this.targetZ = z;
    }

    @Override
    public boolean shouldRenderInPass(int pass) {
        return PortalHelper.shouldRenderInPass(pass);
    }

    public boolean isOpening() {
        return PortalHelper.isOpening(timeToDespawn);
    }

    public boolean isClosing() {
        return PortalHelper.isClosing(timeToDespawn);
    }

    public int getTimeToDespawn() {
        return timeToDespawn;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public int getBrightnessForRender() {
        return PortalHelper.FULL_BRIGHTNESS;
    }
}
