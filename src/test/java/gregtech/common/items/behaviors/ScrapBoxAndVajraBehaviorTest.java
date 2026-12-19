package gregtech.common.items.behaviors;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.capability.impl.ElectricItem;
import gregtech.common.ConfigHolder;
import gregtech.testutil.StructureGuardTestSupport;

import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Enchantments;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScrapBoxAndVajraBehaviorTest {

    private static Capability<IElectricItem> prevElectricCap;
    private static Item electricVajraItem;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void init() {
        Bootstrap.register();
        prevElectricCap = GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM;
        if (GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM == null) {
            GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM =
                    Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        }
        electricVajraItem = new Item() {
            @Override
            public ICapabilityProvider initCapabilities(ItemStack stack, NBTTagCompound nbt) {
                ElectricItem cap = new ElectricItem(stack, 10_000L, GTValues.HV, true, true);
                return new ICapabilityProvider() {
                    @Override
                    public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
                        return capability == GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM;
                    }

                    @Override
                    public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
                        return hasCapability(capability, facing) ? (T) cap : null;
                    }
                };
            }
        };
    }

    @AfterAll
    static void cleanup() {
        GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = prevElectricCap;
    }

    private static ItemStack chargedVajra(long charge) {
        ItemStack stack = new ItemStack(electricVajraItem);
        IElectricItem cap = stack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        cap.charge(charge, GTValues.HV, true, false);
        return stack;
    }

    @Test
    void vajra_modeTicksAndSilkTouchEnchantmentStaySynchronized() {
        ItemStack stack = new ItemStack(Items.IRON_PICKAXE);
        assertFalse(VajraBehavior.isVajra(stack));
        assertFalse(VajraBehavior.isSilkTouchMode(stack));
        assertEquals(GTValues.VA[GTValues.ULV], VajraBehavior.getEnergyCost(stack));
        assertEquals(VajraBehavior.DEFAULT_MINING_TICKS, VajraBehavior.getMiningTicks(stack));

        VajraBehavior.setMiningTicks(stack, -5);
        assertEquals(VajraBehavior.MIN_MINING_TICKS, VajraBehavior.getMiningTicks(stack));
        VajraBehavior.setMiningTicks(stack, 999);
        assertEquals(VajraBehavior.MAX_MINING_TICKS, VajraBehavior.getMiningTicks(stack));

        VajraBehavior.setMode(stack, 1);
        assertTrue(VajraBehavior.isSilkTouchMode(stack));
        assertEquals(GTValues.VA[GTValues.LV], VajraBehavior.getEnergyCost(stack));
        assertEquals(1, EnchantmentHelper.getEnchantmentLevel(Enchantments.SILK_TOUCH, stack));

        VajraBehavior.setMode(stack, 0);
        assertFalse(VajraBehavior.isSilkTouchMode(stack));
        assertEquals(0, EnchantmentHelper.getEnchantmentLevel(Enchantments.SILK_TOUCH, stack));
    }

    @Test
    void vajra_breakBlockDrainsEnergyExactlyOnceOnSuccess() {
        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        EntityPlayer player = StructureGuardTestSupport.createPlayer(world, false, false, true);
        BlockPos pos = new BlockPos(1, 64, 1);
        world.putBlock(pos, Blocks.STONE.getDefaultState());
        ItemStack vajra = chargedVajra(1000L);
        IElectricItem cap = vajra.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);

        assertTrue(VajraBehavior.breakBlock(vajra, player, world, pos, 100L));
        assertEquals(900L, cap.getCharge());
        assertEquals(Blocks.AIR, world.getBlockState(pos).getBlock());
    }

    @Test
    void vajra_breakBlockDoesNotDrainOnAirBedrockUnmodifiableOrNoEdit() {
        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        EntityPlayer player = StructureGuardTestSupport.createPlayer(world, false, false, true);
        ItemStack vajra = chargedVajra(1000L);
        IElectricItem cap = vajra.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);

        BlockPos airPos = new BlockPos(0, 64, 0);
        assertFalse(VajraBehavior.breakBlock(vajra, player, world, airPos, 100L));
        BlockPos bedrockPos = new BlockPos(1, 0, 0);
        world.putBlock(bedrockPos, Blocks.BEDROCK.getDefaultState());
        assertFalse(VajraBehavior.breakBlock(vajra, player, world, bedrockPos, 100L));
        BlockPos protPos = new BlockPos(2, 64, 0);
        world.putBlock(protPos, Blocks.STONE.getDefaultState());
        world.protect(protPos);
        assertFalse(VajraBehavior.breakBlock(vajra, player, world, protPos, 100L));
        EntityPlayer noEdit = StructureGuardTestSupport.createPlayer(world, false, false, false);
        world.unprotect(protPos);
        assertFalse(VajraBehavior.breakBlock(vajra, noEdit, world, protPos, 100L));
        assertEquals(1000L, cap.getCharge());
    }

    @Test
    void vajra_breakBlockRejectsInsufficientEnergyAndSkipsDrainInCreative() {
        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        BlockPos pos = new BlockPos(5, 64, 5);
        world.putBlock(pos, Blocks.STONE.getDefaultState());
        EntityPlayer survival = StructureGuardTestSupport.createPlayer(world, false, false, true);
        ItemStack low = chargedVajra(50L);
        assertFalse(VajraBehavior.breakBlock(low, survival, world, pos, 100L));
        assertEquals(50L, low.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null).getCharge());
        assertEquals(Blocks.STONE, world.getBlockState(pos).getBlock());

        EntityPlayer creative = StructureGuardTestSupport.createPlayer(world, false, true, true);
        assertTrue(VajraBehavior.breakBlock(low, creative, world, pos, 100L));
        assertEquals(50L, low.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null).getCharge());
    }

    @Test
    void vajra_enchantabilityAndAttributesReflectModeAndSlot() {
        VajraBehavior behavior = new VajraBehavior(GTValues.HV);
        ItemStack stack = new ItemStack(Items.IRON_PICKAXE);
        assertTrue(behavior.isEnchantable(stack));
        assertEquals(33, behavior.getItemEnchantability(stack));
        assertFalse(behavior.canApplyAtEnchantingTable(stack, Enchantments.UNBREAKING));
        assertFalse(behavior.canApplyAtEnchantingTable(stack, Enchantments.MENDING));
        assertFalse(behavior.canApplyAtEnchantingTable(stack, Enchantments.EFFICIENCY));
        assertTrue(behavior.canApplyAtEnchantingTable(stack, Enchantments.SHARPNESS));
        assertTrue(behavior.getAttributeModifiers(EntityEquipmentSlot.OFFHAND, stack).isEmpty());
        assertEquals(2, behavior.getAttributeModifiers(EntityEquipmentSlot.MAINHAND, stack).size());
    }

    @Test
    void vajra_attributeAttackDamageScalesWithTierAndMode() {
        double prevBase = ConfigHolder.tools.nanoSaber.nanoSaberBaseDamage;
        double prevBoost = ConfigHolder.tools.nanoSaber.nanoSaberDamageBoost;
        try {
            ConfigHolder.tools.nanoSaber.nanoSaberBaseDamage = 5.0D;
            ConfigHolder.tools.nanoSaber.nanoSaberDamageBoost = 15.0D;
            VajraBehavior behavior = new VajraBehavior(GTValues.HV);
            ItemStack stack = new ItemStack(Items.IRON_PICKAXE);
            String dmgKey = SharedMonsterAttributes.ATTACK_DAMAGE.getName();

            AttributeModifier normal = behavior.getAttributeModifiers(EntityEquipmentSlot.MAINHAND, stack)
                    .get(dmgKey).iterator().next();
            assertEquals(15.0D, normal.getAmount(), 1.0E-9);

            VajraBehavior.setMode(stack, 1);
            AttributeModifier silk = behavior.getAttributeModifiers(EntityEquipmentSlot.MAINHAND, stack)
                    .get(dmgKey).iterator().next();
            assertEquals(60.0D, silk.getAmount(), 1.0E-9);
        } finally {
            ConfigHolder.tools.nanoSaber.nanoSaberBaseDamage = prevBase;
            ConfigHolder.tools.nanoSaber.nanoSaberDamageBoost = prevBoost;
        }
    }
}
