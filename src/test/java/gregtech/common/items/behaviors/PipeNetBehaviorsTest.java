package gregtech.common.items.behaviors;

import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.StructureGuardTestSupport;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;

class PipeNetBehaviorsTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void painterOnActionDone_doesNotConsumeWhenWalkedIsZeroOrNegative() {
        ItemStack empty = new ItemStack(Items.GLASS_BOTTLE);
        PipeNetPainterBehavior painter = new PipeNetPainterBehavior(10, empty, 0);
        EntityPlayer player = FluidSyncTestFixtures.newPlayer(false);
        ItemStack stack = new ItemStack(Items.PAPER);
        player.setHeldItem(EnumHand.MAIN_HAND, stack);

        painter.onActionDone(stack, player, EnumHand.MAIN_HAND, 0);
        assertEquals(10, painter.getUsesLeft(stack));

        painter.onActionDone(stack, player, EnumHand.MAIN_HAND, -3);
        assertEquals(10, painter.getUsesLeft(stack));
    }

    @Test
    void painterOnActionDone_deductsExactWalkedCountWithoutOffByOne() {
        ItemStack empty = new ItemStack(Items.GLASS_BOTTLE);
        PipeNetPainterBehavior painter = new PipeNetPainterBehavior(10, empty, 0);
        EntityPlayer player = FluidSyncTestFixtures.newPlayer(false);
        ItemStack stack = new ItemStack(Items.PAPER);
        player.setHeldItem(EnumHand.MAIN_HAND, stack);

        painter.onActionDone(stack, player, EnumHand.MAIN_HAND, 2);
        assertEquals(8, painter.getUsesLeft(stack));

        painter.onActionDone(stack, player, EnumHand.MAIN_HAND, 7);
        assertEquals(1, painter.getUsesLeft(stack));
        assertEquals(Items.PAPER, player.getHeldItemMainhand().getItem());
    }

    @Test
    void painterOnActionDone_replacesWithCopyOnExhaustionAndSkipsCreative() {
        ItemStack empty = new ItemStack(Items.GLASS_BOTTLE);
        PipeNetPainterBehavior painter = new PipeNetPainterBehavior(3, empty, 0);
        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        EntityPlayer creative = StructureGuardTestSupport.createPlayer(world, false, true, true);
        ItemStack creativeStack = new ItemStack(Items.PAPER);
        creative.setHeldItem(EnumHand.MAIN_HAND, creativeStack);
        painter.onActionDone(creativeStack, creative, EnumHand.MAIN_HAND, 5);
        assertEquals(3, painter.getUsesLeft(creativeStack));

        EntityPlayer survival = StructureGuardTestSupport.createPlayer(world, false, false, true);
        ItemStack stack = new ItemStack(Items.PAPER);
        survival.setHeldItem(EnumHand.MAIN_HAND, stack);
        painter.onActionDone(stack, survival, EnumHand.MAIN_HAND, 3);
        assertEquals(Items.GLASS_BOTTLE, survival.getHeldItemMainhand().getItem());
        assertNotSame(empty, survival.getHeldItemMainhand());
    }

    @Test
    void pipeNetWalkerInstance_existsAndRemainingDurabilityClampsOverflow() {
        assertNotNull(PipeNetWalkerBehavior.INSTANCE);
        assertEquals(0, ItemBehaviorMath.clampRemainingDurability(10, Integer.MAX_VALUE));
        assertEquals(100, ItemBehaviorMath.clampRemainingDurability(100, -10));
        assertEquals(0, ItemBehaviorMath.clampRemainingDurability(0, 0));
    }
}
