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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UsableAndLighterBehaviorTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void usableBehaviour_decrementsAndReplacesCopyOnExhaustion() {
        AbstractUsableBehaviour behavior = new AbstractUsableBehaviour(2);
        EntityPlayer player = FluidSyncTestFixtures.newPlayer(false);
        ItemStack stack = new ItemStack(Items.GLASS_BOTTLE);
        player.setHeldItem(EnumHand.MAIN_HAND, stack);
        ItemStack replacement = new ItemStack(Items.BUCKET);

        assertEquals(2, behavior.getUsesLeft(stack));
        assertTrue(behavior.useItemDurability(player, EnumHand.MAIN_HAND, stack, replacement));
        assertEquals(1, behavior.getUsesLeft(stack));

        assertTrue(behavior.useItemDurability(player, EnumHand.MAIN_HAND, stack, replacement));
        assertEquals(Items.BUCKET, player.getHeldItemMainhand().getItem());
        replacement.setCount(0);
        assertEquals(1, player.getHeldItemMainhand().getCount());
    }

    @Test
    void usableBehaviour_handlesStackedItemAndIntegerMinValue() {
        AbstractUsableBehaviour behavior = new AbstractUsableBehaviour(2);
        EntityPlayer player = FluidSyncTestFixtures.newPlayer(false);
        player.inventory.mainInventory.set(1, ItemStack.EMPTY);
        ItemStack stack = new ItemStack(Items.GLASS_BOTTLE, 2);
        AbstractUsableBehaviour.setUsesLeft(stack, Integer.MIN_VALUE);
        player.setHeldItem(EnumHand.MAIN_HAND, stack);

        assertTrue(behavior.useItemDurability(player, EnumHand.MAIN_HAND, stack, new ItemStack(Items.BUCKET)));
        assertEquals(1, stack.getCount());
        assertEquals(Items.BUCKET, player.inventory.getStackInSlot(1).getItem());
    }

    @Test
    void usableBehaviour_skipsConsumptionInCreativeAndShrinksWhenReplacementEmpty() {
        AbstractUsableBehaviour behavior = new AbstractUsableBehaviour(1);
        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        EntityPlayer creative = StructureGuardTestSupport.createPlayer(world, false, true, true);
        ItemStack stack = new ItemStack(Items.GLASS_BOTTLE);
        creative.setHeldItem(EnumHand.MAIN_HAND, stack);

        assertTrue(behavior.useItemDurability(creative, EnumHand.MAIN_HAND, stack, ItemStack.EMPTY));
        assertEquals(1, stack.getCount());

        EntityPlayer survival = StructureGuardTestSupport.createPlayer(world, false, false, true);
        assertTrue(behavior.useItemDurability(survival, EnumHand.MAIN_HAND, stack, ItemStack.EMPTY));
        assertTrue(stack.isEmpty());
    }

    @Test
    void usableBehaviour_dropsReplacementWhenFullAndDefaultsOnMissingUsesKey() {
        AbstractUsableBehaviour behavior = new AbstractUsableBehaviour(3);
        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        EntityPlayer player = StructureGuardTestSupport.createPlayer(world, false, false, true);
        for (int i = 0; i < player.inventory.mainInventory.size(); i++) {
            player.inventory.mainInventory.set(i, new ItemStack(Items.APPLE));
        }
        ItemStack stack = new ItemStack(Items.GLASS_BOTTLE, 2);
        stack.getOrCreateSubCompound("Other").setInteger("k", 1);
        assertEquals(3, behavior.getUsesLeft(stack));
        AbstractUsableBehaviour.setUsesLeft(stack, 1);
        player.setHeldItem(EnumHand.MAIN_HAND, stack);

        assertTrue(behavior.useItemDurability(player, EnumHand.MAIN_HAND, stack, new ItemStack(Items.BUCKET)));
        assertEquals(1, stack.getCount());
        assertEquals(1, world.spawnedDrops.size());
        assertEquals(Items.BUCKET, world.spawnedDrops.get(0).getItem());
    }

    @Test
    void lighterBehaviour_rejectsZeroAndMinValueUsesAndHandlesNullEntity() {
        LighterBehaviour matchbox = new LighterBehaviour(false, true, false, Items.PAPER, 5);
        ItemStack stack = new ItemStack(Items.FLINT_AND_STEEL);
        assertTrue(matchbox.consumeFuel(null, stack));
        assertEquals(4, stack.getTagCompound().getInteger("usesLeft"));

        stack.getTagCompound().setInteger("usesLeft", Integer.MIN_VALUE);
        assertFalse(matchbox.consumeFuel(null, stack));

        stack.getTagCompound().setInteger("usesLeft", 1);
        assertTrue(matchbox.consumeFuel(null, stack));
        assertTrue(stack.isEmpty());
    }

    @Test
    void lighterBehaviour_durabilityHandlesZeroMaxUsesAndCreativeSkipsFuel() {
        LighterBehaviour zeroMax = new LighterBehaviour(false, true, false, Items.PAPER, 0);
        ItemStack stack = new ItemStack(Items.FLINT_AND_STEEL);
        assertEquals(0.0D, zeroMax.getDurabilityForDisplay(stack));
        assertTrue(zeroMax.showEmptyBar(stack));
        assertTrue(zeroMax.showFullBar(stack));
        assertTrue(zeroMax.doDamagedStateColors(stack));

        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        EntityPlayer creative = StructureGuardTestSupport.createPlayer(world, false, true, true);
        assertTrue(zeroMax.consumeFuel(creative, stack));
        assertEquals(1, stack.getCount());
    }

    @Test
    void lighterBehaviour_fluidWithoutCapabilityReturnsZeroDurabilityAndFailsConsume() {
        LighterBehaviour fluidLighter = new LighterBehaviour(true, true, true);
        ItemStack stack = new ItemStack(Items.STICK);
        assertEquals(0.0D, fluidLighter.getDurabilityForDisplay(stack));
        assertFalse(fluidLighter.consumeFuel(null, stack));
        assertFalse(fluidLighter.doDamagedStateColors(stack));
    }
}
