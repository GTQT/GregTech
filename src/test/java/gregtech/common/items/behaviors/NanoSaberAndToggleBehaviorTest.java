package gregtech.common.items.behaviors;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.testutil.FluidSyncTestFixtures;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Enchantments;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;

import com.google.common.collect.Multimap;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NanoSaberAndToggleBehaviorTest {

    private static Capability<IElectricItem> prevElectricCap;
    private static IElectricItem activeEnergy;
    private static Item energyItem;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void init() {
        Bootstrap.register();
        prevElectricCap = GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM;
        if (GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM == null) {
            GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM =
                    Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        }
        energyItem = new Item() {
            @Override
            public ICapabilityProvider initCapabilities(ItemStack stack, NBTTagCompound nbt) {
                return new ICapabilityProvider() {
                    @Override
                    public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
                        return capability == GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM && activeEnergy != null;
                    }

                    @Override
                    public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
                        return hasCapability(capability, facing) ? (T) activeEnergy : null;
                    }
                };
            }
        };
    }

    @AfterAll
    static void cleanup() {
        GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = prevElectricCap;
        activeEnergy = null;
    }

    @Test
    void nanoSaber_attributeModifiersReflectActiveStateAndSlot() {
        NanoSaberBehavior saber = new NanoSaberBehavior();
        ItemStack stack = new ItemStack(Items.IRON_SWORD);
        assertTrue(saber.getAttributeModifiers(EntityEquipmentSlot.OFFHAND, stack).isEmpty());

        Multimap<String, AttributeModifier> off = saber.getAttributeModifiers(EntityEquipmentSlot.MAINHAND, stack);
        double baseDmg = off.get(SharedMonsterAttributes.ATTACK_DAMAGE.getName()).iterator().next().getAmount();

        ToggleEnergyConsumerBehavior.setItemActive(stack, true);
        Multimap<String, AttributeModifier> on = saber.getAttributeModifiers(EntityEquipmentSlot.MAINHAND, stack);
        double activeDmg = on.get(SharedMonsterAttributes.ATTACK_DAMAGE.getName()).iterator().next().getAmount();
        assertTrue(activeDmg >= baseDmg);
    }

    @Test
    void nanoSaber_enchantabilityFiltersUnbreakingAndMending() {
        NanoSaberBehavior saber = new NanoSaberBehavior();
        ItemStack stack = new ItemStack(Items.IRON_SWORD);
        assertTrue(saber.isEnchantable(stack));
        assertEquals(33, saber.getItemEnchantability(stack));
        assertFalse(saber.canApplyAtEnchantingTable(stack, Enchantments.UNBREAKING));
        assertFalse(saber.canApplyAtEnchantingTable(stack, Enchantments.MENDING));
        assertFalse(saber.canApplyAtEnchantingTable(stack, Enchantments.EFFICIENCY));
        Enchantment untyped = new Enchantment(Enchantment.Rarity.COMMON, null, new EntityEquipmentSlot[0]) {};
        assertFalse(saber.canApplyAtEnchantingTable(stack, untyped));
        assertTrue(saber.canApplyAtEnchantingTable(stack, Enchantments.SHARPNESS));
    }

    @Test
    void toggleEnergyConsumer_sneakToggleRequiresEnergyToActivate() {
        ToggleEnergyConsumerBehavior toggle = new ToggleEnergyConsumerBehavior(50);
        EntityPlayer player = FluidSyncTestFixtures.newPlayer(false);
        activeEnergy = Mockito.mock(IElectricItem.class);
        Mockito.when(activeEnergy.getTier()).thenReturn(1);
        Mockito.when(activeEnergy.discharge(50L, 1, true, false, true)).thenReturn(0L);
        ItemStack stack = new ItemStack(energyItem);
        player.setHeldItem(EnumHand.MAIN_HAND, stack);
        player.setSneaking(true);

        toggle.onItemRightClick(player.world, player, EnumHand.MAIN_HAND);
        assertFalse(ToggleEnergyConsumerBehavior.isItemActive(stack));

        Mockito.when(activeEnergy.discharge(50L, 1, true, false, true)).thenReturn(50L);
        toggle.onItemRightClick(player.world, player, EnumHand.MAIN_HAND);
        assertTrue(ToggleEnergyConsumerBehavior.isItemActive(stack));

        toggle.onItemRightClick(player.world, player, EnumHand.MAIN_HAND);
        assertFalse(ToggleEnergyConsumerBehavior.isItemActive(stack));
    }

    @Test
    void toggleEnergyConsumer_onUpdateDeactivatesWhenOutOfEnergy() {
        ToggleEnergyConsumerBehavior toggle = new ToggleEnergyConsumerBehavior(20);
        EntityPlayer player = FluidSyncTestFixtures.newPlayer(false);
        activeEnergy = Mockito.mock(IElectricItem.class);
        Mockito.when(activeEnergy.getTier()).thenReturn(1);
        Mockito.when(activeEnergy.discharge(20L, 1, true, false, false)).thenReturn(20L, 5L);
        ItemStack stack = new ItemStack(energyItem);
        ToggleEnergyConsumerBehavior.setItemActive(stack, true);

        toggle.onUpdate(stack, player);
        assertTrue(ToggleEnergyConsumerBehavior.isItemActive(stack));

        toggle.onUpdate(stack, player);
        assertFalse(ToggleEnergyConsumerBehavior.isItemActive(stack));
    }

    @Test
    void toggleEnergyConsumer_ignoresNonSneakAndMissingElectricCapability() {
        ToggleEnergyConsumerBehavior toggle = new ToggleEnergyConsumerBehavior(50);
        EntityPlayer player = FluidSyncTestFixtures.newPlayer(false);
        ItemStack plain = new ItemStack(Items.IRON_SWORD);
        player.setHeldItem(EnumHand.MAIN_HAND, plain);
        player.setSneaking(false);

        toggle.onItemRightClick(player.world, player, EnumHand.MAIN_HAND);
        assertFalse(ToggleEnergyConsumerBehavior.isItemActive(plain));

        player.setSneaking(true);
        toggle.onItemRightClick(player.world, player, EnumHand.MAIN_HAND);
        assertFalse(ToggleEnergyConsumerBehavior.isItemActive(plain));

        ToggleEnergyConsumerBehavior.setItemActive(plain, true);
        toggle.onUpdate(plain, player);
        assertTrue(ToggleEnergyConsumerBehavior.isItemActive(plain));

        activeEnergy = Mockito.mock(IElectricItem.class);
        ItemStack inactiveElectric = new ItemStack(energyItem);
        toggle.onUpdate(inactiveElectric, player);
        assertFalse(ToggleEnergyConsumerBehavior.isItemActive(inactiveElectric));
    }
}
