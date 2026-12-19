package gregtech.common.items.behaviors;

import gregtech.common.items.behaviors.ModeSwitchBehavior.ILocalizationKey;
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
import net.minecraft.world.World;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClipboardAndModeSwitchTest {

    enum TestMode implements ILocalizationKey {
        ALPHA("mode.alpha"),
        BETA("mode.beta"),
        GAMMA("mode.gamma");

        private final String key;

        TestMode(String key) {
            this.key = key;
        }

        @Override
        public String getUnlocalizedName() {
            return key;
        }
    }

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void modeSwitch_defaultsAndClampsOutOfRangeNbtIndices() {
        ModeSwitchBehavior<TestMode> behavior = new ModeSwitchBehavior<>(TestMode.class);
        ItemStack stack = new ItemStack(Items.STICK);
        assertEquals(TestMode.ALPHA, behavior.getModeFromItemStack(stack));

        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("Mode", -5);
        stack.setTagCompound(tag);
        assertEquals(TestMode.ALPHA, behavior.getModeFromItemStack(stack));

        tag.setInteger("Mode", 99);
        assertEquals(TestMode.ALPHA, behavior.getModeFromItemStack(stack));

        tag.setInteger("Mode", 2);
        assertEquals(TestMode.GAMMA, behavior.getModeFromItemStack(stack));
    }

    @Test
    void modeSwitch_setModeClampsNullToFirstConstant() {
        ModeSwitchBehavior<TestMode> behavior = new ModeSwitchBehavior<>(TestMode.class);
        ItemStack stack = new ItemStack(Items.STICK);
        behavior.setModeForItemStack(stack, TestMode.BETA);
        assertEquals(TestMode.BETA, behavior.getModeFromItemStack(stack));

        behavior.setModeForItemStack(stack, null);
        assertEquals(0, stack.getTagCompound().getInteger("Mode"));
        assertEquals(TestMode.ALPHA, behavior.getModeFromItemStack(stack));
    }

    @Test
    void modeSwitch_sneakRightClickTogglesOnlyOnServer() {
        ModeSwitchBehavior<TestMode> behavior = new ModeSwitchBehavior<>(TestMode.class);
        EntityPlayer clientPlayer = FluidSyncTestFixtures.newPlayer(true);
        ItemStack clientStack = new ItemStack(Items.STICK);
        clientPlayer.setHeldItem(EnumHand.MAIN_HAND, clientStack);
        clientPlayer.setSneaking(true);
        ActionResult<ItemStack> clientRes = behavior.onItemRightClick(clientPlayer.world, clientPlayer,
                EnumHand.MAIN_HAND);
        assertEquals(EnumActionResult.SUCCESS, clientRes.getType());
        assertEquals(TestMode.ALPHA, behavior.getModeFromItemStack(clientStack));

        EntityPlayer serverPlayer = FluidSyncTestFixtures.newPlayer(false);
        ItemStack serverStack = new ItemStack(Items.STICK);
        serverPlayer.setHeldItem(EnumHand.MAIN_HAND, serverStack);
        serverPlayer.setSneaking(true);
        ActionResult<ItemStack> serverRes = behavior.onItemRightClick(serverPlayer.world, serverPlayer,
                EnumHand.MAIN_HAND);
        assertEquals(EnumActionResult.SUCCESS, serverRes.getType());
        assertEquals(TestMode.BETA, behavior.getModeFromItemStack(serverStack));
    }

    @Test
    void modeSwitch_nonSneakRightClickPassesWithoutChangingMode() {
        ModeSwitchBehavior<TestMode> behavior = new ModeSwitchBehavior<>(TestMode.class);
        EntityPlayer player = FluidSyncTestFixtures.newPlayer(false);
        ItemStack stack = new ItemStack(Items.STICK);
        player.setHeldItem(EnumHand.MAIN_HAND, stack);
        player.setSneaking(false);

        ActionResult<ItemStack> res = behavior.onItemRightClick(player.world, player, EnumHand.MAIN_HAND);
        assertEquals(EnumActionResult.PASS, res.getType());
        assertEquals(TestMode.ALPHA, behavior.getModeFromItemStack(stack));
    }

    @Test
    void clipboard_onItemUsePassesOnClientOrVerticalFace() {
        ClipboardBehavior clipboard = new ClipboardBehavior();
        EntityPlayer serverPlayer = FluidSyncTestFixtures.newPlayer(false);
        ItemStack stack = new ItemStack(Items.PAPER);
        serverPlayer.setHeldItem(EnumHand.MAIN_HAND, stack);
        World world = serverPlayer.world;
        assertEquals(EnumActionResult.PASS,
                clipboard.onItemUse(serverPlayer, world, BlockPos.ORIGIN, EnumHand.MAIN_HAND,
                        EnumFacing.UP, 0.5F, 0.5F, 0.5F).getType());

        EntityPlayer clientPlayer = FluidSyncTestFixtures.newPlayer(true);
        clientPlayer.setHeldItem(EnumHand.MAIN_HAND, stack);
        assertEquals(EnumActionResult.PASS,
                clipboard.onItemUse(clientPlayer, clientPlayer.world, BlockPos.ORIGIN, EnumHand.MAIN_HAND,
                        EnumFacing.NORTH, 0.5F, 0.5F, 0.5F).getType());
    }
}
