package gregtech.integration.tconstruct.traits;

import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import slimeknights.tconstruct.library.traits.AbstractTrait;
import slimeknights.tconstruct.library.utils.TagUtil;
import slimeknights.tconstruct.library.utils.TinkerUtil;
import slimeknights.tconstruct.library.utils.ToolHelper;

/**
 * Soft materials dig soft blocks faster but occasionally fail to break hard blocks. Ported from TAIGA's Softy trait
 * and assigned to light, low-damage materials.
 */
public class TraitSofty extends AbstractTrait {

    private static final float FAIL_CHANCE = 0.10f;
    private static final float SOFT_BLOCK_SPEED = 1.3f;

    public TraitSofty() {
        super("gregtech_softy", 0xB0B0B0);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void onBlockBreak(BlockEvent.BreakEvent event) {
        if (event.getWorld().isRemote || event.getPlayer() == null) return;
        ItemStack tool = event.getPlayer().getHeldItemMainhand();
        if (!TinkerUtil.hasTrait(TagUtil.getTagSafe(tool), identifier)) return;
        float hardness = event.getState().getBlockHardness(event.getWorld(), event.getPos());
        if (hardness >= 1.0f && random.nextFloat() <= FAIL_CHANCE) {
            event.setCanceled(true);
            ToolHelper.damageTool(tool, random.nextInt(3) + 1, event.getPlayer());
        }
    }

    @Override
    public void miningSpeed(ItemStack tool, PlayerEvent.BreakSpeed event) {
        World world = event.getEntity().getEntityWorld();
        IBlockState state = world.getBlockState(event.getPos());
        if (!world.isRemote && state.getBlockHardness(world, event.getPos()) <= 1.0f) {
            event.setNewSpeed(event.getOriginalSpeed() * SOFT_BLOCK_SPEED);
        }
    }
}
