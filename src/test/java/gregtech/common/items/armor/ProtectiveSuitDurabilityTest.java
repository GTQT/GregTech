package gregtech.common.items.armor;

import gregtech.api.modules.IModuleManager;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraftforge.common.ISpecialArmor.ArmorProperties;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProtectiveSuitDurabilityTest {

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
    void asbestosSuitChangesDurabilityWithoutExistingTagAndClamps() {
        AsbestosSuit suit = new AsbestosSuit(EntityEquipmentSlot.CHEST, 400);
        ItemStack stack = new ItemStack(Items.IRON_CHESTPLATE);
        suit.changeDurability(stack, -100);
        assertEquals(300, suit.getDurability(stack));
        assertEquals(0.25D, suit.getDurabilityForDisplay(stack), 1e-9);
        assertFalse(suit.canBreakWithDamage(stack));
        suit.changeDurability(stack, 900);
        assertEquals(400, suit.getDurability(stack));
        suit.changeDurability(stack, -999);
        assertEquals(0, suit.getDurability(stack));
        assertTrue(suit.canBreakWithDamage(stack));
    }

    @Test
    void hazmatSuitChangesDurabilityWithoutTagAndBreaksOnDepletion() {
        HazmatSuit suit = new HazmatSuit(EntityEquipmentSlot.LEGS, 225);
        ItemStack stack = new ItemStack(Items.IRON_LEGGINGS);
        EntityPlayer player = FluidSyncTestFixtures.newPlayer(false);
        player.setItemStackToSlot(EntityEquipmentSlot.LEGS, stack);
        suit.damageArmor(player, stack, DamageSource.ANVIL, -50, EntityEquipmentSlot.LEGS);
        assertEquals(225, suit.getDurability(stack));
        suit.damageArmor(player, stack, DamageSource.ANVIL, 225, EntityEquipmentSlot.LEGS);
        assertEquals(0, suit.getDurability(stack));
        assertTrue(player.getItemStackFromSlot(EntityEquipmentSlot.LEGS).isEmpty());
    }

    @Test
    void nomexSuitRejectsNegativeDamageHealingAndCorruptNbt() {
        NomexSuit suit = new NomexSuit(EntityEquipmentSlot.HEAD, 700);
        ItemStack stack = new ItemStack(Items.IRON_HELMET);
        suit.damageArmor(null, stack, DamageSource.ANVIL, 100, EntityEquipmentSlot.HEAD);
        assertEquals(600, suit.getDurability(stack));
        suit.damageArmor(null, stack, DamageSource.ANVIL, -200, EntityEquipmentSlot.HEAD);
        assertEquals(600, suit.getDurability(stack));
        NBTTagCompound corrupt = new NBTTagCompound();
        corrupt.setInteger("durability", -50);
        stack.setTagCompound(corrupt);
        assertEquals(0, suit.getDurability(stack));
        corrupt.setInteger("durability", 5000);
        assertEquals(700, suit.getDurability(stack));
    }

    @Test
    void zeroMaxDurabilityNeverProducesNaNOrInfinity() {
        AsbestosSuit asbestos = new AsbestosSuit(EntityEquipmentSlot.HEAD, 0);
        HazmatSuit hazmat = new HazmatSuit(EntityEquipmentSlot.FEET, 0);
        NomexSuit nomex = new NomexSuit(EntityEquipmentSlot.CHEST, 0);
        ItemStack stack = new ItemStack(Items.IRON_CHESTPLATE);
        assertEquals(0, asbestos.getDurability(stack));
        assertEquals(1.0D, asbestos.getDurabilityForDisplay(stack));
        assertEquals(1.0D, hazmat.getDurabilityForDisplay(stack));
        assertEquals(1.0D, nomex.getDurabilityForDisplay(stack));
        assertEquals(0, asbestos.getProperties(null, stack, DamageSource.ANVIL, 5.0D, EntityEquipmentSlot.HEAD).AbsorbMax);
    }

    @Test
    void suitMetadataTexturesResistancesAndUnblockableProperties() {
        AsbestosSuit asbestosLegs = new AsbestosSuit(EntityEquipmentSlot.LEGS, 350);
        HazmatSuit hazmatHead = new HazmatSuit(EntityEquipmentSlot.HEAD, 165);
        NomexSuit nomexChest = new NomexSuit(EntityEquipmentSlot.CHEST, 1000);
        ItemStack stack = new ItemStack(Items.IRON_CHESTPLATE);
        assertEquals("gregtech:textures/armor/asbestos_2.png", asbestosLegs.getArmorTexture(stack, null, null, null));
        assertEquals("gregtech:textures/armor/hazmat_1.png", hazmatHead.getArmorTexture(stack, null, null, null));
        assertEquals("gregtech:textures/armor/nomex_1.png", nomexChest.getArmorTexture(stack, null, null, null));
        assertEquals(0.0F, asbestosLegs.getHeatResistance());
        assertEquals(0.5F, asbestosLegs.getElectricResistance());
        assertEquals(0.0F, hazmatHead.getRadiationResistance());
        assertEquals(0.0F, nomexChest.getHeatResistance());
        assertEquals(0.75F, nomexChest.getRadiationResistance());
        ArmorProperties unblockable = nomexChest.getProperties(null, stack, DamageSource.OUT_OF_WORLD, 10.0D, EntityEquipmentSlot.CHEST);
        assertEquals(0, unblockable.AbsorbMax);
        assertEquals(5, nomexChest.getArmorDisplay(null, stack, 2));
        assertFalse(asbestosLegs.handleUnblockableDamage(null, stack, DamageSource.FALL, 5.0D, EntityEquipmentSlot.LEGS));
    }

    @Test
    void asbestosAndHazmatPropertiesReflectRemainingDurability() {
        AsbestosSuit asbestos = new AsbestosSuit(EntityEquipmentSlot.HEAD, 250);
        HazmatSuit hazmat = new HazmatSuit(EntityEquipmentSlot.CHEST, 240);
        ItemStack stack = new ItemStack(Items.IRON_CHESTPLATE);
        assertEquals(Integer.MAX_VALUE,
                asbestos.getProperties(null, stack, DamageSource.ANVIL, 5.0D, EntityEquipmentSlot.HEAD).AbsorbMax);
        assertEquals(2, asbestos.getArmorDisplay(null, stack, 3));
        assertEquals(Integer.MAX_VALUE,
                hazmat.getProperties(null, stack, DamageSource.ANVIL, 5.0D, EntityEquipmentSlot.CHEST).AbsorbMax);
        assertEquals(5, hazmat.getArmorDisplay(null, stack, 2));
        hazmat.changeDurability(stack, -300);
        assertEquals(0,
                hazmat.getProperties(null, stack, DamageSource.ANVIL, 5.0D, EntityEquipmentSlot.CHEST).AbsorbMax);
        assertEquals(0,
                hazmat.getProperties(null, stack, DamageSource.OUT_OF_WORLD, 5.0D, EntityEquipmentSlot.CHEST).AbsorbMax);
    }
}
