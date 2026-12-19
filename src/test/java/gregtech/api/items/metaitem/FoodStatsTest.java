package gregtech.api.items.metaitem;

import gregtech.api.modules.IModuleManager;
import gregtech.api.util.RandomPotionEffect;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.init.MobEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionEffect;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FoodStatsTest {

    private static IModuleManager prevModule;

    @BeforeAll
    static void setUp() {
        prevModule = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void tearDown() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModule);
    }

    @Test
    void onFoodEatenAppliesGuaranteedEffectAndSkipsHundredChanceAndRemote() {
        FoodStats food = new FoodStats(4, 0.4F, false, false, new ItemStack(Items.BOWL),
                new RandomPotionEffect(MobEffects.NIGHT_VISION, 100, 0, -1),
                new RandomPotionEffect(MobEffects.SPEED, 100, 0, 100));

        EntityPlayer remote = FluidSyncTestFixtures.newPlayer(true);
        ItemStack remoteOut = food.onFoodEaten(ItemStack.EMPTY, remote);
        assertTrue(remoteOut.isEmpty());
        assertNull(remote.getActivePotionEffect(MobEffects.NIGHT_VISION));

        EntityPlayer server = FluidSyncTestFixtures.newPlayer(false);
        ItemStack serverOut = food.onFoodEaten(ItemStack.EMPTY, server);
        assertEquals(Items.BOWL, serverOut.getItem());
        PotionEffect applied = server.getActivePotionEffect(MobEffects.NIGHT_VISION);
        assertNotNull(applied);
        assertEquals(100, applied.getDuration());
        assertEquals(0, applied.getAmplifier());
        assertNull(server.getActivePotionEffect(MobEffects.SPEED));
    }

    @Test
    void onFoodEatenHandlesNullContainerAndCreativeModeWithoutReturningBowl() {
        EntityPlayer survival = FluidSyncTestFixtures.newPlayer(false);
        FoodStats plain = new FoodStats(2, 0.2F);
        assertTrue(plain.onFoodEaten(ItemStack.EMPTY, survival).isEmpty());
        assertNull(plain.containerItem);

        EntityPlayer creative = FluidSyncTestFixtures.newPlayer(false);
        creative.capabilities.isCreativeMode = true;
        creative.captureDrops = true;
        FoodStats soup = new FoodStats(6, 0.6F, true, true, new ItemStack(Items.BOWL));
        assertTrue(soup.onFoodEaten(ItemStack.EMPTY, creative).isEmpty());
        assertTrue(creative.capturedDrops.isEmpty());
        assertEquals(Items.APPLE, creative.inventory.getStackInSlot(0).getItem());
    }

    @Test
    void onFoodEatenAddsContainerToFreeSlotOrDropsWhenInventoryFull() {
        FoodStats soup = new FoodStats(6, 0.6F, true, false, new ItemStack(Items.BOWL));
        ItemStack remaining = new ItemStack(Items.APPLE, 1);

        EntityPlayer withSpace = FluidSyncTestFixtures.newPlayer(false);
        withSpace.captureDrops = true;
        withSpace.inventory.mainInventory.set(0, ItemStack.EMPTY);
        ItemStack keptA = soup.onFoodEaten(remaining, withSpace);
        assertEquals(Items.APPLE, keptA.getItem());
        assertEquals(Items.BOWL, withSpace.inventory.getStackInSlot(0).getItem());
        assertTrue(withSpace.capturedDrops.isEmpty());

        EntityPlayer full = FluidSyncTestFixtures.newPlayer(false);
        full.captureDrops = true;
        ItemStack keptB = soup.onFoodEaten(remaining, full);
        assertEquals(Items.APPLE, keptB.getItem());
        assertEquals(1, full.capturedDrops.size());
        assertEquals(Items.BOWL, full.capturedDrops.get(0).getItem().getItem());
    }
}
