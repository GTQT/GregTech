package gregtech.api.items.armor;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.modules.IModuleManager;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ActionResult;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.world.World;
import net.minecraftforge.common.ISpecialArmor.ArmorProperties;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;

import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArmorUtilsAndSuiteTest {

    private static IModuleManager prevModule;
    private static Capability<IElectricItem> prevElectricCap;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void setUp() {
        prevModule = RecipeUnitTestFixtures.initHeadless();
        prevElectricCap = GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM;
        if (prevElectricCap == null) {
            GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        }
    }

    @AfterAll
    static void tearDown() {
        GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = prevElectricCap;
        RecipeUnitTestFixtures.restoreModuleManager(prevModule);
    }

    @Test
    void isPossibleToChargeChecksOverflowAndChargeableFlag() {
        assertFalse(ArmorUtils.isPossibleToCharge(new ItemStack(Items.IRON_CHESTPLATE)));
        IElectricItem[] slot = new IElectricItem[1];
        ItemStack stack = capStack(slot);
        slot[0] = mockBattery(Long.MAX_VALUE - 5L, Long.MAX_VALUE, 10L, 1, true);
        assertFalse(ArmorUtils.isPossibleToCharge(stack));
        slot[0] = mockBattery(0L, 1000L, 100L, 1, false);
        assertFalse(ArmorUtils.isPossibleToCharge(stack));
        slot[0] = mockBattery(0L, 1000L, 100L, 1, true);
        assertTrue(ArmorUtils.isPossibleToCharge(stack));
    }

    @Test
    void getChargeableItemCollectsMainArmorAndOffhandMatchingTier() {
        EntityPlayer player = FluidSyncTestFixtures.newPlayer(false);
        Collections.fill(player.inventory.mainInventory, ItemStack.EMPTY);
        player.inventory.mainInventory.set(0, capStack(mockBattery(0L, 1000L, 100L, 2, true)));
        player.inventory.mainInventory.set(1, capStack(mockBattery(0L, 1000L, 100L, 4, true)));
        player.inventory.armorInventory.set(0, capStack(mockBattery(0L, 1000L, 100L, 1, true)));
        player.inventory.offHandInventory.set(0, capStack(mockBattery(0L, 1000L, 100L, 3, true)));
        List<Pair<NonNullList<ItemStack>, List<Integer>>> found = ArmorUtils.getChargeableItem(player, 3);
        assertEquals(3, found.size());
        assertEquals(1, found.get(0).getValue().size());
        assertEquals(0, found.get(0).getValue().get(0));
    }

    @Test
    void formatCopiesKeysSumsCountsAndSkipsEmptyStacks() {
        ItemStack first = new ItemStack(Items.APPLE, 3);
        ItemStack second = new ItemStack(Items.APPLE, 4);
        ItemStack third = new ItemStack(Items.GOLD_INGOT, 2);
        List<ItemStack> formatted = ArmorUtils.format(Arrays.asList(first, ItemStack.EMPTY, null, second, third));
        first.setCount(1);
        assertEquals(2, formatted.size());
        int appleCount = formatted.stream().filter(s -> s.getItem() == Items.APPLE).findFirst().get().getCount();
        int goldCount = formatted.stream().filter(s -> s.getItem() == Items.GOLD_INGOT).findFirst().get().getCount();
        assertEquals(7, appleCount);
        assertEquals(2, goldCount);
    }

    @Test
    void canEatRejectsNullRemoteAndNonFoodButFeedsOnServer() {
        assertEquals(EnumActionResult.FAIL, ArmorUtils.canEat(null, new ItemStack(Items.APPLE)).getType());
        EntityPlayer remote = FluidSyncTestFixtures.newPlayer(true);
        remote.getFoodStats().setFoodLevel(10);
        ItemStack remoteFood = new ItemStack(Items.APPLE, 2);
        assertEquals(EnumActionResult.FAIL, ArmorUtils.canEat(remote, remoteFood).getType());
        assertEquals(2, remoteFood.getCount());
        EntityPlayer server = FluidSyncTestFixtures.newPlayer(false);
        server.getFoodStats().setFoodLevel(10);
        ItemStack serverFood = new ItemStack(Items.APPLE, 2);
        ActionResult<ItemStack> res = ArmorUtils.canEat(server, serverFood);
        assertEquals(EnumActionResult.SUCCESS, res.getType());
        assertEquals(1, serverFood.getCount());
        assertEquals(14, server.getFoodStats().getFoodLevel());
    }

    @Test
    void armorLogicSuiteDelegatesPropertiesDisplayAndHudFlag() {
        ArmorLogicSuite suite = new ArmorLogicSuite(100, 10000L, 1, EntityEquipmentSlot.CHEST) {
            @Override public void onArmorTick(World world, EntityPlayer player, ItemStack itemStack) {}
            @Override public double getDamageAbsorption() { return 1.0D; }
        };
        IElectricItem[] slot = new IElectricItem[1];
        ItemStack armor = capStack(slot);
        assertEquals(0, suite.getProperties(null, armor, DamageSource.ANVIL, 5.0D, EntityEquipmentSlot.CHEST).AbsorbMax);
        assertEquals(0, suite.getArmorDisplay(null, armor, 2));
        slot[0] = mockBattery(400L, 10000L, 100L, 1, true);
        ArmorProperties props = suite.getProperties(null, armor, DamageSource.ANVIL, 5.0D, EntityEquipmentSlot.CHEST);
        assertEquals(100, props.AbsorbMax);
        assertEquals(8, suite.getArmorDisplay(null, armor, 2));
        assertEquals(0, suite.getProperties(null, armor, DamageSource.OUT_OF_WORLD, 5.0D, EntityEquipmentSlot.CHEST).AbsorbMax);
        assertTrue(suite.shouldDrawHUD());
    }

    private static ItemStack capStack(IElectricItem cap) {
        return capStack(new IElectricItem[] { cap });
    }

    private static ItemStack capStack(IElectricItem[] holder) {
        Item item = new Item() {
            @Override public ICapabilityProvider initCapabilities(ItemStack s, NBTTagCompound n) {
                return new ICapabilityProvider() {
                    @Override public boolean hasCapability(Capability<?> c, EnumFacing f) {
                        return c == GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM && holder[0] != null;
                    }
                    @SuppressWarnings("unchecked")
                    @Override public <T> T getCapability(Capability<T> c, EnumFacing f) {
                        return hasCapability(c, f) ? (T) holder[0] : null;
                    }
                };
            }
        };
        return new ItemStack(item);
    }

    private static IElectricItem mockBattery(long ch, long max, long lim, int tier, boolean chg) {
        IElectricItem i = Mockito.mock(IElectricItem.class);
        Mockito.when(i.getCharge()).thenReturn(ch);
        Mockito.when(i.getMaxCharge()).thenReturn(max);
        Mockito.when(i.getTransferLimit()).thenReturn(lim);
        Mockito.when(i.getTier()).thenReturn(tier);
        Mockito.when(i.chargeable()).thenReturn(chg);
        return i;
    }
}
