package gregtech.common.items.behaviors;

import gregtech.common.ConfigHolder;
import gregtech.testutil.FluidSyncTestFixtures;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.MinecraftForge;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MiningLaserAndMagnetTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void miningLaser_sneakCyclesModeWithWrapAndPassesWrongModes() {
        MiningLaserBehavior laser = new MiningLaserBehavior();
        EntityPlayer player = FluidSyncTestFixtures.newPlayer(false);
        ItemStack stack = new ItemStack(Items.STICK);
        player.setHeldItem(EnumHand.MAIN_HAND, stack);
        player.setSneaking(true);

        ActionResult<ItemStack> switched = laser.onItemRightClick(player.world, player, EnumHand.MAIN_HAND);
        assertEquals(EnumActionResult.SUCCESS, switched.getType());
        assertEquals(1, stack.getTagCompound().getInteger("MiningLaserMode"));

        stack.getTagCompound().setInteger("MiningLaserMode", 7);
        laser.onItemUseFirst(player, player.world, BlockPos.ORIGIN, EnumFacing.UP, 0.5F, 0.5F, 0.5F,
                EnumHand.MAIN_HAND);
        assertEquals(0, stack.getTagCompound().getInteger("MiningLaserMode"));

        player.setSneaking(false);
        assertEquals(EnumActionResult.PASS, laser.onItemUseFirst(player, player.world, BlockPos.ORIGIN,
                EnumFacing.UP, 0.5F, 0.5F, 0.5F, EnumHand.MAIN_HAND));
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("MiningLaserMode", 3);
        stack.setTagCompound(tag);
        assertEquals(EnumActionResult.PASS,
                laser.onItemRightClick(player.world, player, EnumHand.MAIN_HAND).getType());
    }

    @Test
    void miningLaser_failsWithoutEnergyAndPassesOnClient() {
        MiningLaserBehavior laser = new MiningLaserBehavior();
        EntityPlayer server = FluidSyncTestFixtures.newPlayer(false);
        ItemStack stack = new ItemStack(Items.STICK);
        server.setHeldItem(EnumHand.MAIN_HAND, stack);
        assertEquals(EnumActionResult.FAIL,
                laser.onItemRightClick(server.world, server, EnumHand.MAIN_HAND).getType());

        EntityPlayer client = FluidSyncTestFixtures.newPlayer(true);
        client.setHeldItem(EnumHand.MAIN_HAND, stack);
        assertEquals(EnumActionResult.SUCCESS,
                laser.onItemRightClick(client.world, client, EnumHand.MAIN_HAND).getType());
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("MiningLaserMode", 3);
        stack.setTagCompound(tag);
        assertEquals(EnumActionResult.PASS, laser.onItemUseFirst(client, client.world, BlockPos.ORIGIN,
                EnumFacing.UP, 0.5F, 0.5F, 0.5F, EnumHand.MAIN_HAND));
    }

    @Test
    void itemMagnet_togglesActiveOnlyOnServerAndGuardsZeroDelay() {
        int prevDelay = ConfigHolder.tools.magnetDelay;
        ItemMagnetBehavior magnet = new ItemMagnetBehavior(8);
        try {
            EntityPlayer client = FluidSyncTestFixtures.newPlayer(true);
            ItemStack stack = new ItemStack(Items.STICK);
            client.setHeldItem(EnumHand.MAIN_HAND, stack);
            client.setSneaking(true);
            magnet.onItemRightClick(client.world, client, EnumHand.MAIN_HAND);
            assertTrue(stack.getTagCompound() == null || !stack.getTagCompound().getBoolean("IsActive"));

            EntityPlayer server = FluidSyncTestFixtures.newPlayer(false);
            server.setHeldItem(EnumHand.MAIN_HAND, stack);
            server.setSneaking(true);
            magnet.onItemRightClick(server.world, server, EnumHand.MAIN_HAND);
            assertTrue(stack.getTagCompound().getBoolean("IsActive"));
            magnet.onItemRightClick(server.world, server, EnumHand.MAIN_HAND);
            assertFalse(stack.getTagCompound().getBoolean("IsActive"));

            ConfigHolder.tools.magnetDelay = 0;
            server.setSneaking(false);
            stack.getTagCompound().setBoolean("IsActive", true);
            magnet.onUpdate(stack, server);
        } finally {
            ConfigHolder.tools.magnetDelay = prevDelay;
            MinecraftForge.EVENT_BUS.unregister(magnet);
        }
    }
}
