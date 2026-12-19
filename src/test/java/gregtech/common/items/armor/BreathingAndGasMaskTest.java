package gregtech.common.items.armor;

import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BreathingAndGasMaskTest {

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
    void breathingApparatusInitializesOxygenWithoutTagAndDrainsToZero() {
        BreathingApparatus tank = new BreathingApparatus(EntityEquipmentSlot.CHEST, 500, 1200.0D);
        ItemStack stack = new ItemStack(Items.IRON_CHESTPLATE);
        assertEquals(1200.0D, tank.getMaxOxygen(stack));
        assertEquals(1200.0D, tank.getOxygen(stack));
        tank.changeOxygen(stack, -200.0D);
        assertEquals(1000.0D, tank.getOxygen(stack));
        tank.changeOxygen(stack, -5000.0D);
        assertEquals(0.0D, tank.getOxygen(stack));
        tank.changeOxygen(stack, 5000.0D);
        assertEquals(1200.0D, tank.getOxygen(stack));
    }

    @Test
    void breathingApparatusChangeOxygenWorksDirectlyOnFreshStack() {
        BreathingApparatus tank = new BreathingApparatus(EntityEquipmentSlot.CHEST, 500, 1200.0D);
        ItemStack fresh = new ItemStack(Items.IRON_CHESTPLATE);
        assertNull(fresh.getTagCompound());
        tank.changeOxygen(fresh, -100.0D);
        assertEquals(1100.0D, tank.getOxygen(fresh));
    }

    @Test
    void breathingApparatusDurabilityAvoidsDoubleDamageAndNegativeHeal() {
        BreathingApparatus mask = new BreathingApparatus(EntityEquipmentSlot.HEAD, 300, 0.0D);
        ItemStack stack = new ItemStack(Items.IRON_HELMET);
        assertEquals(300, mask.getDurability(stack));
        mask.damageArmor(null, stack, DamageSource.GENERIC, 20, EntityEquipmentSlot.HEAD);
        assertEquals(280, mask.getDurability(stack));
        assertEquals(0, stack.getItemDamage());
        mask.damageArmor(null, stack, DamageSource.GENERIC, -50, EntityEquipmentSlot.HEAD);
        assertEquals(280, mask.getDurability(stack));
        assertEquals(0.0D, mask.getOxygen(stack));
    }

    @Test
    void breathingApparatusMetadataAndNonArmorTankLookup() {
        BreathingApparatus mask = new BreathingApparatus(EntityEquipmentSlot.HEAD, 300, 0.0D);
        BreathingApparatus tank = new BreathingApparatus(EntityEquipmentSlot.CHEST, 500, 1200.0D);
        assertEquals(EntityEquipmentSlot.HEAD, mask.getEquipmentSlot(ItemStack.EMPTY));
        assertEquals("gregtech:textures/armor/gas_mask.png", mask.getArmorTexture(ItemStack.EMPTY, null, null, null));
        assertEquals("gregtech:textures/armor/gas_tank.png", tank.getArmorTexture(ItemStack.EMPTY, null, null, null));
        assertEquals(0.0F, mask.getPoisonResistance());
        assertNull(BreathingApparatus.getOxygenTank(new ItemStack(Items.IRON_CHESTPLATE)));
        assertNull(BreathingApparatus.getOxygenTank(ItemStack.EMPTY));
    }

    @Test
    void simpleGasMaskAppliesDamageWithoutTagAndClamps() {
        SimpleGasMask mask = new SimpleGasMask();
        ItemStack fresh = new ItemStack(Items.IRON_HELMET);
        assertNull(fresh.getTagCompound());
        mask.changeDamage(fresh, 0.4D);
        assertEquals(0.4D, mask.getDamage(fresh), 1e-9);
        assertFalse(mask.canBreakWithDamage(fresh));
        mask.changeDamage(fresh, 0.9D);
        assertEquals(1.0D, mask.getDamage(fresh), 1e-9);
        assertTrue(mask.canBreakWithDamage(fresh));
        NBTTagCompound tag = new NBTTagCompound();
        tag.setDouble("damage", -2.0D);
        fresh.setTagCompound(tag);
        assertEquals(0.0D, mask.getDamage(fresh), 1e-9);
        assertEquals(EntityEquipmentSlot.HEAD, mask.getEquipmentSlot(fresh));
        assertEquals(0.0F, mask.getPoisonResistance());
        assertEquals("gregtech:textures/armor/simple_gas_mask.png", mask.getArmorTexture(fresh, null, null, null));
    }
}
