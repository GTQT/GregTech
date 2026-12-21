package gregtech.common.blocks.explosive;

import gregtech.common.creativetab.GTCreativeTabs;
import gregtech.common.entities.EntityGTExplosive;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Explosion;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

@SuppressWarnings("deprecation")
public abstract class BlockGTExplosive extends Block {

    private final boolean canRedstoneActivate;
    private final boolean explodeOnMine;
    private final int fuseLength;

    /**
     * @param canRedstoneActivate whether redstone signal can prime this explosive
     * @param explodeOnMine       whether mining this block should prime it (sneak mine to drop normally)
     * @param fuseLength          explosion countdown after priming. Vanilla TNT is 80.
     */
    public BlockGTExplosive(Material materialIn, boolean canRedstoneActivate, boolean explodeOnMine, int fuseLength) {
        super(materialIn);
        this.canRedstoneActivate = canRedstoneActivate;
        this.explodeOnMine = explodeOnMine;
        this.fuseLength = fuseLength;
        setCreativeTab(GTCreativeTabs.TAB_GREGTECH_TOOLS);
    }

    protected abstract EntityGTExplosive createEntity(World world, BlockPos pos, EntityLivingBase exploder);

    @Override
    public float getExplosionResistance(@NotNull Entity exploder) {
        return 1.0f;
    }

    @Override
    public boolean canBeReplacedByLeaves(@NotNull IBlockState state, @NotNull IBlockAccess world,
                                         @NotNull BlockPos pos) {
        return false;
    }

    @Override
    public boolean isNormalCube(@NotNull IBlockState state) {
        return true;
    }

    @Override
    public boolean canCreatureSpawn(@NotNull IBlockState state, @NotNull IBlockAccess world, @NotNull BlockPos pos,
                                    @NotNull EntityLiving.SpawnPlacementType type) {
        return false;
    }

    @Override
    public boolean canDropFromExplosion(@NotNull Explosion explosion) {
        return false;
    }

    public void explode(World world, BlockPos pos, EntityLivingBase exploder) {
        if (!world.isRemote) {
            EntityGTExplosive entity = createEntity(world, pos, exploder);
            entity.setFuse(fuseLength);
            world.spawnEntity(entity);
            world.playSound(null, entity.posX, entity.posY, entity.posZ, SoundEvents.ENTITY_TNT_PRIMED,
                    SoundCategory.BLOCKS, 1.0f, 1.0f);
        }
    }

    @Override
    public void onExplosionDestroy(@NotNull World world, @NotNull BlockPos pos, @NotNull Explosion explosion) {
        if (!world.isRemote) {
            EntityGTExplosive entity = createEntity(world, pos, explosion.getExplosivePlacedBy());
            int randomBound = ExplosiveBlockHelper.chainFuseRandomBound(fuseLength);
            int randomRoll = randomBound > 0 ? world.rand.nextInt(randomBound) : 0;
            entity.setFuse(ExplosiveBlockHelper.computeChainFuse(fuseLength, randomRoll));
            world.spawnEntity(entity);
        }
    }

    @Override
    public boolean onBlockActivated(@NotNull World world, @NotNull BlockPos pos, @NotNull IBlockState state,
                                    @NotNull EntityPlayer player, @NotNull EnumHand hand, @NotNull EnumFacing facing,
                                    float hitX, float hitY, float hitZ) {
        ItemStack stack = player.getHeldItem(hand);
        int action = ExplosiveBlockHelper.resolveIgnitionAction(
                stack.isEmpty(),
                !stack.isEmpty() && stack.getItem() == Items.FLINT_AND_STEEL,
                !stack.isEmpty() && stack.getItem() == Items.FIRE_CHARGE,
                player.capabilities.isCreativeMode);
        if (action != ExplosiveBlockHelper.IGNITE_ACTION_NONE) {
            this.explode(world, pos, player);
            world.setBlockState(pos, Blocks.AIR.getDefaultState(), 11);
            if (action == ExplosiveBlockHelper.IGNITE_ACTION_DAMAGE_FLINT) {
                stack.damageItem(1, player);
            } else if (action == ExplosiveBlockHelper.IGNITE_ACTION_CONSUME_FIRE_CHARGE) {
                stack.shrink(1);
            }
            return true;
        }
        return super.onBlockActivated(world, pos, state, player, hand, facing, hitX, hitY, hitZ);
    }

    @Override
    public void dropBlockAsItemWithChance(@NotNull World world, @NotNull BlockPos pos, @NotNull IBlockState state,
                                          float chance, int fortune) {
        if (explodeOnMine) {
            EntityPlayer player = this.harvesters.get();
            if (ExplosiveBlockHelper.shouldPrimeOnHarvest(player != null, player != null && player.isSneaking())) {
                this.explode(world, pos, player);
                return;
            }
        }
        super.dropBlockAsItemWithChance(world, pos, state, chance, fortune);
    }

    @Override
    public void onEntityCollision(@NotNull World world, @NotNull BlockPos pos, @NotNull IBlockState state,
                                  @NotNull Entity entity) {
        if (!world.isRemote && entity instanceof EntityArrow arrow) {
            if (arrow.isBurning()) {
                this.explode(world, pos, arrow.shootingEntity instanceof EntityLivingBase living ? living : null);
                world.setBlockToAir(pos);
            }
        }
    }

    @Override
    public void onBlockAdded(@NotNull World world, @NotNull BlockPos pos, @NotNull IBlockState state) {
        super.onBlockAdded(world, pos, state);
        if (canRedstoneActivate) {
            if (world.isBlockPowered(pos)) {
                explode(world, pos, null);
                world.setBlockToAir(pos);
            }
        }
    }

    @Override
    public void neighborChanged(@NotNull IBlockState state, @NotNull World world, @NotNull BlockPos pos,
                                @NotNull Block block, @NotNull BlockPos fromPos) {
        if (canRedstoneActivate) {
            if (world.isBlockPowered(pos)) {
                explode(world, pos, null);
                world.setBlockToAir(pos);
            }
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(@NotNull ItemStack stack, @Nullable World world, @NotNull List<String> tooltip,
                               @NotNull ITooltipFlag flag) {
        String breakingKey = ExplosiveBlockHelper.breakingTooltipKey(explodeOnMine);
        if (breakingKey != null) {
            tooltip.add(I18n.format(breakingKey));
        }
        String lightingKey = ExplosiveBlockHelper.lightingTooltipKey(canRedstoneActivate);
        if (lightingKey != null) {
            tooltip.add(I18n.format(lightingKey));
        }
    }
}
