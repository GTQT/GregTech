package gregtech.common.items.behaviors;

import gregtech.api.items.metaitem.stats.UpgradeKitType;
import gregtech.api.mui.GTGuiTheme;
import gregtech.common.mui.prospector.ProspectorMode;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.HeadlessServerWorld;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class ProspectorAndTricorderTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void prospectorScanner_clampsInvalidModeAndSkipsUnavailableModes() {
        ProspectorScannerBehavior scanner = new ProspectorScannerBehavior(2, 1);
        EntityPlayer player = FluidSyncTestFixtures.newPlayer(false);
        ItemStack stack = new ItemStack(Items.COMPASS);
        stack.getOrCreateSubCompound("dummy");
        stack.getTagCompound().setInteger("Mode", 99);
        player.setHeldItem(EnumHand.MAIN_HAND, stack);
        player.setSneaking(true);
        assertEquals(EnumActionResult.SUCCESS,
                scanner.onItemRightClick(player.world, player, EnumHand.MAIN_HAND).getType());
        assertEquals(ProspectorMode.ALL_ORES.ordinal(), stack.getTagCompound().getInteger("Mode"));
        scanner.onItemRightClick(player.world, player, EnumHand.MAIN_HAND);
        assertEquals(ProspectorMode.POLLUTION.ordinal(), stack.getTagCompound().getInteger("Mode"));
        scanner.onItemRightClick(player.world, player, EnumHand.MAIN_HAND);
        assertEquals(ProspectorMode.ORE.ordinal(), stack.getTagCompound().getInteger("Mode"));
    }

    @Test
    void prospectorScanner_failsWithoutEnergyAndUpgradeKitExposesType() {
        ProspectorScannerBehavior scanner = new ProspectorScannerBehavior(2, 1);
        EntityPlayer player = FluidSyncTestFixtures.newPlayer(false);
        player.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.COMPASS));
        assertEquals(EnumActionResult.SUCCESS,
                scanner.onItemRightClick(player.world, player, EnumHand.MAIN_HAND).getType());

        UpgradeKitBehavior kit = new UpgradeKitBehavior(UpgradeKitType.FUSE);
        assertSame(UpgradeKitType.FUSE, kit.getType());
        Terminal2Behavior terminal = new Terminal2Behavior();
        assertSame(GTGuiTheme.TERMINAL, terminal.getUITheme());
    }

    @Test
    void tricorder_returnsSuccessWithoutScanningOnClientOrUnloadedWorld() {
        TricorderBehavior tricorder = new TricorderBehavior(0);
        EntityPlayer client = FluidSyncTestFixtures.newPlayer(true);
        client.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.STICK));
        assertEquals(EnumActionResult.SUCCESS, tricorder.onItemUseFirst(client, client.world,
                new BlockPos(-1, 64, -17), EnumFacing.UP, 0.5F, 0.5F, 0.5F, EnumHand.MAIN_HAND));

        EntityPlayer server = FluidSyncTestFixtures.newPlayer(false);
        server.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.STICK));
        assertEquals(EnumActionResult.SUCCESS, tricorder.onItemUseFirst(server, new HeadlessServerWorld(),
                new BlockPos(-1, 64, -17), EnumFacing.UP, 0.5F, 0.5F, 0.5F, EnumHand.MAIN_HAND));
    }

    @Test
    void doorBehavior_passesWhenNotClickedOnTopFace() {
        DoorBehavior door = new DoorBehavior(Blocks.IRON_DOOR);
        EntityPlayer player = FluidSyncTestFixtures.newPlayer(false);
        ItemStack stack = new ItemStack(Items.IRON_DOOR);
        player.setHeldItem(EnumHand.MAIN_HAND, stack);
        assertEquals(EnumActionResult.PASS, door.onItemUse(player, player.world, BlockPos.ORIGIN,
                EnumHand.MAIN_HAND, EnumFacing.NORTH, 0.5F, 0.5F, 0.5F).getType());
    }
}
