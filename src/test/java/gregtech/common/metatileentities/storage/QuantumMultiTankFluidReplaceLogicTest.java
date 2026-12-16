package gregtech.common.metatileentities.storage;

import gregtech.api.GregTechAPI;
import gregtech.api.block.machines.BlockMachine;
import gregtech.api.block.machines.MachineItemBlock;
import gregtech.api.metatileentity.registry.MTERegistry;
import gregtech.common.crafting.FluidReplaceRecipe;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;

import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumMultiTankFluidReplaceLogicTest {

    static final String NS = "qmt_replace_logic_test";
    private static Capability<IFluidHandlerItem> previousItemFluidCap;
    static Item machineItemBlock;
    static Fluid water;
    static Fluid lava;
    static Fluid concrete;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void setUpClass() {
        previousItemFluidCap = CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
        if (CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY == null) {
            CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY =
                    Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        }
        water = FluidRegistry.WATER;
        lava = FluidRegistry.LAVA;
        concrete = RecipeUnitTestFixtures.testFluid("qmt_logic_concrete");
        MTERegistry reg = GregTechAPI.mteManager.containsKey(NS) ?
                GregTechAPI.mteManager.getRegistry(NS) : GregTechAPI.mteManager.createRegistry(NS);
        if (reg.getObjectById(0) == null) {
            BlockMachine block = new BlockMachine();
            block.setRegistryName(NS, "machine");
            reg.setBlock(block);
            reg.register(0, new ResourceLocation(NS, "lv"), QuantumStorageTestHarness.newMultiTank());
        }
        if (machineItemBlock == null) {
            MachineItemBlock item = new MachineItemBlock(reg.getBlock());
            item.setRegistryName(NS, "machine");
            machineItemBlock = item;
        }
    }

    @AfterAll
    static void tearDownClass() {
        CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY = previousItemFluidCap;
    }

    static IFluidHandlerItem capOf(ItemStack stack) {
        IFluidHandlerItem handler = stack.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
        assertNotNull(handler);
        return handler;
    }

    static ItemStack multiTankWith(@Nullable Fluid slot0, int amt0, @Nullable Fluid slot1, int amt1) {
        ItemStack stack = new ItemStack(machineItemBlock, 1, 0);
        IFluidHandlerItem cap = capOf(stack);
        if (slot0 != null && amt0 > 0) cap.fill(new FluidStack(slot0, amt0), true);
        if (slot1 != null && amt1 > 0) cap.fill(new FluidStack(slot1, amt1), true);
        return stack;
    }

    static ItemStack multiTankSlot1Only(Fluid fluid, int amount) {
        ItemStack stack = new ItemStack(machineItemBlock, 1, 0);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("Fluid_1", new FluidStack(fluid, amount).writeToNBT(new NBTTagCompound()));
        stack.setTagCompound(tag);
        return stack;
    }

    private static ItemStack splitWaterTank(int amt0, int amt1) {
        ItemStack stack = new ItemStack(machineItemBlock, 1, 0);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("Fluid_0", new FluidStack(water, amt0).writeToNBT(new NBTTagCompound()));
        tag.setTag("Fluid_1", new FluidStack(water, amt1).writeToNBT(new NBTTagCompound()));
        stack.setTagCompound(tag);
        return stack;
    }

    static void assertSlotFluid(ItemStack stack, int slot, @Nullable Fluid fluid, int amount) {
        FluidStack contents = capOf(stack).getTankProperties()[slot].getContents();
        if (fluid == null) {
            assertNull(contents);
            return;
        }
        assertNotNull(contents);
        assertEquals(fluid, contents.getFluid());
        assertEquals(amount, contents.amount);
    }

    static FluidReplaceRecipe createConcreteReplaceRecipe() {
        return new FluidReplaceRecipe(false, new ResourceLocation(NS, "concrete_replace"),
                multiTankWith(concrete, 1_000, null, 0), "FC",
                'F', multiTankWith(water, 1_000, null, 0),
                'C', new ItemStack(Items.CLAY_BALL));
    }

    @Test
    void hasSingle1000mBFluidAcceptsSingleSlotAndBucketRejectsMixedSplitEmptyAndWrongAmount() {
        assertTrue(FluidReplaceRecipe.hasSingle1000mBFluid(capOf(multiTankWith(water, 1_000, null, 0))));
        assertTrue(FluidReplaceRecipe.hasSingle1000mBFluid(capOf(multiTankSlot1Only(water, 1_000))));
        assertTrue(FluidReplaceRecipe.hasSingle1000mBFluid(capOf(new ItemStack(Items.WATER_BUCKET))));
        assertFalse(FluidReplaceRecipe.hasSingle1000mBFluid(capOf(multiTankWith(water, 1_000, lava, 5_000))));
        assertFalse(FluidReplaceRecipe.hasSingle1000mBFluid(capOf(splitWaterTank(500, 500))));
        assertFalse(FluidReplaceRecipe.hasSingle1000mBFluid(capOf(new ItemStack(machineItemBlock, 1, 0))));
        assertFalse(FluidReplaceRecipe.hasSingle1000mBFluid(capOf(multiTankWith(water, 500, null, 0))));
        assertFalse(FluidReplaceRecipe.hasSingle1000mBFluid(capOf(multiTankWith(water, 2_000, null, 0))));
    }
}
