package gregtech.common.items.armor;

import gregtech.api.modules.IModuleManager;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.ItemHandlerTestSupport;
import gregtech.testutil.PlungerTestFixtures;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.items.IItemHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JetpackAndPowerlessStateTest {

    private static IModuleManager prevModule;
    private static Capability<IFluidHandlerItem> prevFluidCap;
    private static Capability<IItemHandler> prevItemCap;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void setUp() {
        prevModule = RecipeUnitTestFixtures.initHeadless();
        prevItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
        prevFluidCap = CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
        if (CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY == null) {
            CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY =
                    Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        }
    }

    @AfterAll
    static void tearDown() {
        CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY = prevFluidCap;
        ItemHandlerTestSupport.restoreItemHandlerCapability(prevItemCap);
        RecipeUnitTestFixtures.restoreModuleManager(prevModule);
    }

    @Test
    void powerlessJetpackIsolatesBurnTimerPerStackAndHandlesCorruptNbt() {
        PowerlessJetpack jetpack = new PowerlessJetpack();
        ItemStack burning = new ItemStack(Items.IRON_CHESTPLATE);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("burnTimer", 100);
        burning.setTagCompound(tag);
        ItemStack empty = new ItemStack(Items.IRON_CHESTPLATE);
        assertTrue(jetpack.hasEnergy(burning));
        assertTrue(jetpack.canUseEnergy(burning, 1));
        assertFalse(jetpack.hasEnergy(empty));
        jetpack.drainEnergy(burning, 1);
        assertEquals(99, burning.getTagCompound().getInteger("burnTimer"));
        assertEquals(77, jetpack.getProperties(null, burning, DamageSource.ANVIL, 5.0D, EntityEquipmentSlot.CHEST).AbsorbMax);
        assertEquals(0, jetpack.getProperties(null, empty, DamageSource.ANVIL, 5.0D, EntityEquipmentSlot.CHEST).AbsorbMax);
        assertEquals(0, jetpack.getProperties(null, burning, DamageSource.OUT_OF_WORLD, 5.0D, EntityEquipmentSlot.CHEST).AbsorbMax);
    }

    @Test
    void powerlessJetpackClampsNegativeBurnTimerAndBehaviourHandlesMissingTank() {
        PowerlessJetpack jetpack = new PowerlessJetpack();
        ItemStack corrupt = new ItemStack(Items.IRON_CHESTPLATE);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("burnTimer", -25);
        corrupt.setTagCompound(tag);
        assertEquals(0, jetpack.getProperties(null, corrupt, DamageSource.ANVIL, 5.0D, EntityEquipmentSlot.CHEST).AbsorbMax);
        assertFalse(jetpack.hasEnergy(corrupt));
        assertNull(jetpack.getFuel());
        jetpack.resetRecipe();
        assertEquals(EntityEquipmentSlot.CHEST, jetpack.getEquipmentSlot(corrupt));
        assertEquals(0, jetpack.getArmorDisplay(null, corrupt, 2));
        PowerlessJetpack.Behaviour behaviour = jetpack.new Behaviour(PowerlessJetpack.tankCapacity);
        assertEquals(1.0D, behaviour.getDurabilityForDisplay(corrupt));
    }

    @Test
    void coalJetpackNegativeCooldownResetsInsteadOfWrapping() {
        ItemStack stack = PlungerTestFixtures.coalJetpackStack();
        CoalJetpack.State state = (CoalJetpack.State) FluidUtil.getFluidHandler(stack);
        assertEquals(1000, state.fill(new FluidStack(FluidRegistry.WATER, 1000), true));
        NBTTagCompound tag = stack.getTagCompound();
        tag.setInteger("CurrentTemperature", 120);
        tag.setInteger("FuelBurnTimeLeft", 0);
        tag.setInteger("FuelMaxBurnTime", 0);
        tag.setInteger("TimeBeforeCoolingDown", -5);
        stack.setTagCompound(tag.copy());
        state.tickBoiler(1L);
        assertEquals(119, stack.getTagCompound().getInteger("CurrentTemperature"));
        assertEquals(CoalJetpack.COOLDOWN_INTERVAL, stack.getTagCompound().getInteger("TimeBeforeCoolingDown"));
    }

    @Test
    void coalJetpackPropertiesRespectUnblockableAndTemperature() {
        CoalJetpack jetpack = new CoalJetpack();
        ItemStack noState = new ItemStack(Items.IRON_CHESTPLATE);
        assertEquals(0, jetpack.getProperties(null, noState, DamageSource.ANVIL, 5.0D, EntityEquipmentSlot.CHEST).AbsorbMax);
        ItemStack stack = PlungerTestFixtures.coalJetpackStack();
        CoalJetpack.State state = (CoalJetpack.State) FluidUtil.getFluidHandler(stack);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("CurrentTemperature", 320);
        stack.setTagCompound(tag);
        assertEquals(250, jetpack.getProperties(null, stack, DamageSource.ANVIL, 5.0D, EntityEquipmentSlot.CHEST).AbsorbMax);
        assertEquals(0, jetpack.getProperties(null, stack, DamageSource.OUT_OF_WORLD, 5.0D, EntityEquipmentSlot.CHEST).AbsorbMax);
        assertNull(state.getTankProperties()[0].getContents());
    }

    @Test
    void stepAssistUpdatesPlayerStepHeightBySneakingState() {
        IStepAssist assist = new IStepAssist() {};
        EntityPlayer player = FluidSyncTestFixtures.newPlayer(false);
        player.stepHeight = 0.6F;
        player.setSneaking(false);
        assist.updateStepHeight(player);
        assertEquals(IStepAssist.MAGIC_STEP_HEIGHT, player.stepHeight);
        player.setSneaking(true);
        assist.updateStepHeight(player);
        assertEquals(0.6F, player.stepHeight);
        player.stepHeight = 1.5F;
        assist.updateStepHeight(player);
        assertEquals(1.5F, player.stepHeight);
    }
}
