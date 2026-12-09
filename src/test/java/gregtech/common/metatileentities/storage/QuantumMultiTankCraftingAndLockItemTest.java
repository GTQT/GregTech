package gregtech.common.metatileentities.storage;

import gregtech.api.GregTechAPI;
import gregtech.api.block.machines.BlockMachine;
import gregtech.api.block.machines.MachineItemBlock;
import gregtech.api.metatileentity.registry.MTERegistry;
import gregtech.common.crafting.FluidReplaceRecipe;
import gregtech.common.crafting.GTFluidCraftingIngredient;
import gregtech.common.crafting.GTShapedOreRecipe;
import gregtech.common.crafting.GTShapelessOreRecipe;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;

import org.jetbrains.annotations.NotNull;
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
class QuantumMultiTankCraftingAndLockItemTest {

    private static final String NS = "qmt_craft_test";
    private static final Container DUMMY_CONTAINER = new Container() {
        @Override public boolean canInteractWith(@NotNull EntityPlayer player) { return false; }
    };
    private static Capability<IFluidHandlerItem> previousItemFluidCap;
    private static Item machineItemBlock;
    private static Fluid water, creosote, lava, concrete;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void setUpClass() {
        previousItemFluidCap = CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
        if (CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY == null) {
            CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY =
                    Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        }
        water = f("water"); creosote = f("creosote");
        lava = f("lava"); concrete = f("concrete");
        MTERegistry reg = GregTechAPI.mteManager.containsKey(NS) ?
                GregTechAPI.mteManager.getRegistry(NS) : GregTechAPI.mteManager.createRegistry(NS);
        if (reg.getObjectById(0) == null) {
            BlockMachine block = new BlockMachine();
            block.setRegistryName(NS, "machine");
            reg.setBlock(block);
            reg.register(0, new ResourceLocation(NS, "lv"), QuantumStorageTestHarness.newMultiTank());
        }
        MachineItemBlock item = new MachineItemBlock(reg.getBlock());
        item.setRegistryName(NS, "machine");
        machineItemBlock = item;
    }

    private static Fluid f(String name) { return RecipeUnitTestFixtures.testFluid("qmt_craft_" + name); }
    @AfterAll
    static void tearDownClass() { CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY = previousItemFluidCap; }

    private static IFluidHandlerItem capOf(ItemStack stack) {
        IFluidHandlerItem handler = stack.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
        assertNotNull(handler);
        return handler;
    }

    private static ItemStack multiTankWith(@Nullable Fluid slot0, int amt0, @Nullable Fluid slot1, int amt1) {
        ItemStack stack = new ItemStack(machineItemBlock, 1, 0);
        IFluidHandlerItem cap = capOf(stack);
        if (slot0 != null && amt0 > 0) cap.fill(new FluidStack(slot0, amt0), true);
        if (slot1 != null && amt1 > 0) cap.fill(new FluidStack(slot1, amt1), true);
        return stack;
    }

    private static InventoryCrafting grid(int s0, ItemStack a, int s1, ItemStack b) {
        InventoryCrafting inv = new InventoryCrafting(DUMMY_CONTAINER, 3, 3);
        inv.setInventorySlotContents(s0, a);
        inv.setInventorySlotContents(s1, b);
        return inv;
    }

    private static void assertSlotFluid(ItemStack stack, int slot, @Nullable Fluid fluid, int amount) {
        FluidStack contents = capOf(stack).getTankProperties()[slot].getContents();
        if (fluid == null) { assertNull(contents); return; }
        assertNotNull(contents);
        assertEquals(fluid, contents.getFluid());
        assertEquals(amount, contents.amount);
    }

    @Test
    void shapedRecipeDrainsOnlyMatchedCreosoteFromMixedMultiTank() {
        IRecipe recipe = new GTShapedOreRecipe(false, new ResourceLocation(NS, "shaped_creosote"),
                new ItemStack(Items.STICK, 4), "FP", 'F', multiTankWith(creosote, 1_000, null, 0),
                'P', new ItemStack(Items.COAL));
        for (int i = 0; i < 2; i++) {
            int waterAmount = i == 0 ? 500 : 1_000;
            int tankSlot = i == 0 ? 0 : 8;
            InventoryCrafting inv = grid(i == 0 ? 1 : 7, new ItemStack(Items.COAL),
                    tankSlot, multiTankWith(water, waterAmount, creosote, 1_000));
            assertTrue(recipe.matches(inv, null));
            ItemStack tank = recipe.getRemainingItems(inv).get(tankSlot);
            assertFalse(tank.isEmpty());
            assertSlotFluid(tank, 0, water, waterAmount);
            assertSlotFluid(tank, 1, null, 0);
        }
    }

    @Test
    void shapelessRecipeDrainsOnlyMatchedCreosoteFromMixedMultiTank() {
        GTShapelessOreRecipe recipe = new GTShapelessOreRecipe(false, new ResourceLocation(NS, "shapeless_creosote"),
                new ItemStack(Items.STICK, 4), multiTankWith(creosote, 1_000, null, 0), new ItemStack(Items.COAL));
        assertTrue(recipe.getIngredients().get(0) instanceof GTFluidCraftingIngredient);
        assertFalse(recipe.getIngredients().get(0).isSimple());
        for (int waterAmount : new int[] { 500, 1_000 }) {
            InventoryCrafting inv = grid(2, new ItemStack(Items.COAL),
                    5, multiTankWith(water, waterAmount, creosote, 1_000));
            assertTrue(recipe.matches(inv, null));
            ItemStack tank = recipe.getRemainingItems(inv).get(5);
            assertFalse(tank.isEmpty());
            assertSlotFluid(tank, 0, water, waterAmount);
            assertSlotFluid(tank, 1, null, 0);
        }
    }

    @Test
    void fluidReplaceRecipeRejectsMixedMultiTankAndAcceptsSingleFluidTank() {
        IRecipe recipe = new FluidReplaceRecipe(false, new ResourceLocation(NS, "replace"),
                multiTankWith(concrete, 1_000, null, 0), "FC",
                'F', multiTankWith(water, 1_000, null, 0), 'C', new ItemStack(Items.CLAY_BALL));
        InventoryCrafting mixedInv = grid(0, multiTankWith(lava, 1_000, water, 1_000),
                1, new ItemStack(Items.CLAY_BALL));
        assertFalse(recipe.matches(mixedInv, null));
        assertTrue(recipe.getCraftingResult(mixedInv).isEmpty());

        InventoryCrafting singleInv = grid(0, multiTankWith(water, 1_000, null, 0),
                1, new ItemStack(Items.CLAY_BALL));
        assertTrue(recipe.matches(singleInv, null));
        ItemStack result = recipe.getCraftingResult(singleInv);
        assertSlotFluid(result, 0, concrete, 1_000);
        assertSlotFluid(result, 1, null, 0);
        assertTrue(recipe.getRemainingItems(singleInv).get(0).isEmpty());
    }

    @Test
    void machineItemBlockProtectsMixedTankWhilePreservingSingleAndEmptySemantics() {
        ItemStack empty = new ItemStack(machineItemBlock, 1, 0);
        assertTrue(machineItemBlock.hasContainerItem(empty));
        assertTrue(machineItemBlock.getContainerItem(empty).isEmpty());
        ItemStack mixedRemaining = machineItemBlock.getContainerItem(multiTankWith(water, 500, creosote, 1_000));
        assertFalse(mixedRemaining.isEmpty());
        assertSlotFluid(mixedRemaining, 0, water, 500);
        assertSlotFluid(mixedRemaining, 1, creosote, 1_000);
        ItemStack singleRemaining = machineItemBlock.getContainerItem(multiTankWith(lava, 1_500, null, 0));
        assertSlotFluid(singleRemaining, 0, lava, 500);
        assertTrue(machineItemBlock.getContainerItem(singleRemaining).isEmpty());
    }

    @Test
    void globallyLockedItemAutoLocksOnFillSurvivesPlacementAndRejectsOtherFluid() {
        ItemStack stack = new ItemStack(machineItemBlock, 1, 0);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean("IsLocked", true);
        stack.setTagCompound(tag);
        IFluidHandlerItem itemCap = capOf(stack);
        assertEquals(1_000, itemCap.fill(new FluidStack(water, 1_000), false));
        assertFalse(stack.getTagCompound().hasKey("LockedFluid_0"));
        assertEquals(1_000, itemCap.fill(new FluidStack(water, 1_000), true));
        assertTrue(stack.getTagCompound().hasKey("LockedFluid_0"));
        var placed = QuantumStorageTestHarness.newMultiTank();
        placed.initFromItemStackData(stack.getTagCompound());
        assertEquals(1_000, placed.getTypeValue().drain(1_000, true).amount);
        assertEquals(0, placed.getTypeValue().getTankAt(0).fill(new FluidStack(lava, 1_000), true));
        assertEquals(1_000, placed.getTypeValue().getTankAt(0).fill(new FluidStack(water, 1_000), true));
        assertEquals(1_000, itemCap.drain(1_000, true).amount);
        assertFalse(itemCap.getTankProperties()[0].canFillFluidType(new FluidStack(lava, 1_000)));
        assertEquals(1_000, itemCap.fill(new FluidStack(water, 1_000), true));
        assertSlotFluid(stack, 0, water, 1_000);
    }
}
