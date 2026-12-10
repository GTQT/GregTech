package gregtech.common.metatileentities.workbench;

import gregtech.api.GregTechAPI;
import gregtech.api.block.machines.BlockMachine;
import gregtech.api.block.machines.MachineItemBlock;
import gregtech.api.metatileentity.registry.MTERegistry;
import gregtech.common.crafting.FluidReplaceRecipe;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumMultiTank;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class AutoWorkbenchFluidReplaceTest {

    private static final String NS = "awb_qmt_replace_test";
    private static Capability<IFluidHandlerItem> previousItemFluidCap;
    private static Item machineItemBlock;
    private static Fluid water;
    private static Fluid lava;
    private static Fluid concrete;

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
        concrete = RecipeUnitTestFixtures.testFluid("awb_qmt_concrete");
        MTERegistry reg = GregTechAPI.mteManager.containsKey(NS) ?
                GregTechAPI.mteManager.getRegistry(NS) : GregTechAPI.mteManager.createRegistry(NS);
        if (reg.getObjectById(0) == null) {
            BlockMachine block = new BlockMachine();
            block.setRegistryName(NS, "machine");
            reg.setBlock(block);
            reg.register(0, new ResourceLocation(NS, "lv"),
                    new MetaTileEntityQuantumMultiTank(new ResourceLocation(NS, "qmt"), 1, 100_000));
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

    private static ItemStack multiTankWith(@Nullable Fluid slot0, int amt0, @Nullable Fluid slot1, int amt1) {
        ItemStack stack = new ItemStack(machineItemBlock, 1, 0);
        IFluidHandlerItem cap = stack.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
        assertNotNull(cap);
        if (slot0 != null && amt0 > 0) cap.fill(new FluidStack(slot0, amt0), true);
        if (slot1 != null && amt1 > 0) cap.fill(new FluidStack(slot1, amt1), true);
        return stack;
    }

    private static ItemStack lockedWaterTank() {
        ItemStack stack = multiTankWith(water, 1_000, null, 0);
        NBTTagCompound tag = stack.getTagCompound();
        assertNotNull(tag);
        tag.setBoolean("IsLocked", true);
        for (int i = 0; i < 4; i++) {
            tag.setTag("LockedFluid_" + i, new FluidStack(i == 0 ? water : lava, 1).writeToNBT(new NBTTagCompound()));
        }
        return stack;
    }

    private static void assertSlotFluid(ItemStack stack, int slot, @Nullable Fluid fluid, int amount) {
        IFluidHandlerItem cap = stack.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
        assertNotNull(cap);
        FluidStack contents = cap.getTankProperties()[slot].getContents();
        if (fluid == null) {
            assertNull(contents);
            return;
        }
        assertNotNull(contents);
        assertEquals(fluid, contents.getFluid());
        assertEquals(amount, contents.amount);
    }

    private static FluidReplaceRecipe createConcreteRecipe() {
        return new FluidReplaceRecipe(false, new ResourceLocation(NS, "concrete"),
                multiTankWith(concrete, 1_000, null, 0), "FC",
                'F', multiTankWith(water, 1_000, null, 0),
                'C', new ItemStack(Items.CLAY_BALL));
    }

    @Test
    void tryExecuteCraftSkipsAllLockedTankInSlotEightAndUsesUnlockedTankInSlotZero() {
        FluidReplaceRecipe recipe = createConcreteRecipe();
        ItemStackHandler template = new ItemStackHandler(9);
        template.setStackInSlot(0, multiTankWith(water, 1_000, null, 0));
        template.setStackInSlot(1, new ItemStack(Items.CLAY_BALL));
        Ingredient[] slotIngs = AutoWorkbenchLogic.mapModeZeroIngredients(recipe, template);
        ItemStack[] grid = { template.getStackInSlot(0), template.getStackInSlot(1),
                null, null, null, null, null, null, null };

        ItemStackHandler bench = new ItemStackHandler(AutoWorkbenchLogic.BENCH_SLOT_COUNT);
        bench.setStackInSlot(0, multiTankWith(water, 1_000, null, 0));
        bench.setStackInSlot(1, new ItemStack(Items.CLAY_BALL));
        bench.setStackInSlot(8, lockedWaterTank());

        ItemStack crafted = AutoWorkbenchLogic.tryExecuteCraft(
                bench, 0, grid, slotIngs, recipe, null, ItemStack.EMPTY, UnaryOperator.identity());
        assertSlotFluid(crafted, 0, concrete, 1_000);
        assertSlotFluid(bench.getStackInSlot(AutoWorkbenchLogic.RESULT_SLOT), 0, concrete, 1_000);
        assertTrue(bench.getStackInSlot(0).isEmpty() && bench.getStackInSlot(1).isEmpty());
        assertSlotFluid(bench.getStackInSlot(8), 0, water, 1_000);
    }

    @Test
    void tryExecuteCraftSkipsMixedTankInSlotEightAndRejectsLockedAlone() {
        FluidReplaceRecipe recipe = createConcreteRecipe();
        ItemStackHandler template = new ItemStackHandler(9);
        template.setStackInSlot(0, multiTankWith(water, 1_000, null, 0));
        template.setStackInSlot(1, new ItemStack(Items.CLAY_BALL));
        Ingredient[] slotIngs = AutoWorkbenchLogic.mapModeZeroIngredients(recipe, template);
        ItemStack[] grid = { template.getStackInSlot(0), template.getStackInSlot(1),
                null, null, null, null, null, null, null };

        ItemStackHandler bench = new ItemStackHandler(AutoWorkbenchLogic.BENCH_SLOT_COUNT);
        bench.setStackInSlot(0, multiTankWith(water, 1_000, null, 0));
        bench.setStackInSlot(1, new ItemStack(Items.CLAY_BALL));
        bench.setStackInSlot(8, multiTankWith(water, 1_000, lava, 5_000));

        ItemStack crafted = AutoWorkbenchLogic.tryExecuteCraft(
                bench, 0, grid, slotIngs, recipe, null, ItemStack.EMPTY, UnaryOperator.identity());
        assertSlotFluid(crafted, 0, concrete, 1_000);
        assertSlotFluid(bench.getStackInSlot(8), 0, water, 1_000);
        assertSlotFluid(bench.getStackInSlot(8), 1, lava, 5_000);

        bench.setStackInSlot(AutoWorkbenchLogic.RESULT_SLOT, ItemStack.EMPTY);
        bench.setStackInSlot(1, new ItemStack(Items.CLAY_BALL));
        bench.setStackInSlot(8, lockedWaterTank());
        assertTrue(AutoWorkbenchLogic.tryExecuteCraft(
                bench, 0, grid, slotIngs, recipe, null, ItemStack.EMPTY, UnaryOperator.identity()).isEmpty());
        assertEquals(1, bench.getStackInSlot(1).getCount());
    }
}
