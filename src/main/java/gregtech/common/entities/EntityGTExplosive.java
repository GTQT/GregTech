package gregtech.common.entities;

import gregtech.api.util.BlockUtility;
import gregtech.api.util.GregFakePlayer;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.MoverType;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityTNTPrimed;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.List;

public abstract class EntityGTExplosive extends EntityTNTPrimed {

    public EntityGTExplosive(World world, double x, double y, double z, EntityLivingBase exploder) {
        super(world, x, y, z, exploder);
    }

    @SuppressWarnings("unused")
    public EntityGTExplosive(World world) {
        super(world);
    }

    /**
     * @return The strength of the explosive.
     */
    protected abstract float getStrength();

    /**
     * @return Whether to drop all blocks, or use default logic
     */
    public abstract boolean dropsAllBlocks();

    /**
     * @return The range of the explosive, if {@link #dropsAllBlocks} is true.
     */
    protected int getRange() {
        return GTExplosiveHelper.DEFAULT_RANGE;
    }

    /**
     * @return The block state of the block this explosion entity is created by.
     */
    public abstract @NotNull IBlockState getExplosiveState();

    @Override
    public void onUpdate() {
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;
        this.motionY = GTExplosiveHelper.applyGravityY(this.motionY, this.hasNoGravity());

        this.move(MoverType.SELF, this.motionX, this.motionY, this.motionZ);
        this.motionX = GTExplosiveHelper.applyPostMoveMotionXZ(this.motionX, this.onGround);
        this.motionY = GTExplosiveHelper.applyPostMoveMotionY(this.motionY, this.onGround);
        this.motionZ = GTExplosiveHelper.applyPostMoveMotionXZ(this.motionZ, this.onGround);

        int fuse = GTExplosiveHelper.nextFuse(this.getFuse());
        setFuse(fuse);
        if (GTExplosiveHelper.shouldDetonate(fuse)) {
            this.setDead();
            if (!this.world.isRemote) {
                this.explodeTNT();
            }
        } else {
            this.handleWaterMovement();
            this.world.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, this.posX, this.posY + 0.5D, this.posZ, 0.0D, 0.0D,
                    0.0D);
        }
    }

    protected void explodeTNT() {
        boolean dropsAll = dropsAllBlocks();
        this.world.createExplosion(this, this.posX, GTExplosiveHelper.computeExplosionY(this.posY, this.height),
                this.posZ, getStrength(), GTExplosiveHelper.shouldVanillaDestroyBlocks(dropsAll));

        int range = getRange();
        // Skip drop capture if vanilla explosion handles drops, in water, or range is negative
        if (!GTExplosiveHelper.shouldCollectBlockDrops(dropsAll, this.inWater, range)) return;

        EntityPlayer player = GregFakePlayer.get((WorldServer) world);

        BlockPos origin = this.getPosition();
        for (BlockPos pos : BlockPos.getAllInBox(GTExplosiveHelper.computeDropBoxMin(origin, range),
                GTExplosiveHelper.computeDropBoxMax(origin, range))) {
            IBlockState state = world.getBlockState(pos);

            if (GTExplosiveHelper.isSkippableMaterial(state.getMaterial())) continue;

            float hardness = state.getBlockHardness(world, pos);
            float resistance = state.getBlock().getExplosionResistance(player);

            boolean breakable = GTExplosiveHelper.isBreakableProperties(hardness, resistance);
            if (GTExplosiveHelper.canBreakBlock(breakable, breakable && world.isBlockModifiable(player, pos))) {
                List<ItemStack> drops = attemptBreakBlockAndObtainDrops(pos, state, player);

                for (ItemStack stack : drops) {
                    EntityItem entity = new EntityItem(world, pos.getX(), pos.getY(), pos.getZ(), stack);
                    entity.setDefaultPickupDelay();
                    world.spawnEntity(entity);
                }
            }
        }
    }

    private List<ItemStack> attemptBreakBlockAndObtainDrops(BlockPos pos, IBlockState state, EntityPlayer player) {
        if (state.getBlock().removedByPlayer(state, world, pos, player, true)) {
            world.playEvent(null, 2001, pos, Block.getStateId(state));
            state.getBlock().onPlayerDestroy(world, pos, state);

            BlockUtility.startCaptureDrops();
            boolean stopped = false;
            try {
                state.getBlock().harvestBlock(world, player, pos, state, world.getTileEntity(pos), ItemStack.EMPTY);
                List<ItemStack> drops = BlockUtility.stopCaptureDrops();
                stopped = true;
                return drops;
            } finally {
                if (!stopped) {
                    BlockUtility.stopCaptureDrops();
                }
            }
        }
        return Collections.emptyList();
    }
}
