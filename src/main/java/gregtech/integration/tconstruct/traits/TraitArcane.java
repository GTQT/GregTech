package gregtech.integration.tconstruct.traits;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import slimeknights.tconstruct.library.traits.AbstractTrait;
import slimeknights.tconstruct.library.utils.TagUtil;
import slimeknights.tconstruct.library.utils.TinkerUtil;
import slimeknights.tconstruct.library.utils.ToolHelper;

/**
 * At night, breaking blocks, hitting targets, and killing creatures can repair the tool. Ported from TAIGA's Arcane
 * trait and assigned to arcane gem materials.
 */
public class TraitArcane extends AbstractTrait {

    public TraitArcane() {
        super("gregtech_arcane", 0x7B5CFF);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @Override
    public void afterBlockBreak(ItemStack tool, World world, IBlockState state, BlockPos pos,
                                EntityLivingBase player, boolean wasEffective) {
        if (world.isRemote || world.isDaytime()) return;
        if (random.nextFloat() <= 0.05f) {
            ToolHelper.healTool(tool, random.nextInt(8) + 1, null);
        }
    }

    @Override
    public void afterHit(ItemStack tool, EntityLivingBase player, EntityLivingBase target,
                         float damageDealt, boolean wasCritical, boolean wasHit) {
        if (!wasHit || player.world.isRemote || player.world.isDaytime()) return;
        if (random.nextFloat() <= 0.05f) {
            ToolHelper.healTool(tool, random.nextInt(8) + 1, null);
        }
    }

    @SubscribeEvent
    public void onEntityKill(LivingDeathEvent event) {
        World world = event.getEntity().getEntityWorld();
        if (world.isRemote || world.isDaytime()) return;
        if (!(event.getSource().getTrueSource() instanceof EntityPlayer player)) return;
        if (!(event.getEntity() instanceof EntityCreature)) return;

        ItemStack tool = player.getHeldItemMainhand();
        if (!TinkerUtil.hasTrait(TagUtil.getTagSafe(tool), identifier)) return;
        if (random.nextFloat() < 0.1f) {
            ToolHelper.healTool(tool, random.nextInt(16), null);
        }
    }
}
