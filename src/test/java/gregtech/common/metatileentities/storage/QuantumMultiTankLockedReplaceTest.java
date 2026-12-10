package gregtech.common.metatileentities.storage;

import gregtech.api.util.DummyContainer;
import gregtech.common.crafting.FluidReplaceRecipe;
import gregtech.common.metatileentities.workbench.CraftingRecipeLogic;
import gregtech.common.mui.widget.workbench.CraftingInputSlot;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static gregtech.common.metatileentities.storage.QuantumMultiTankFluidReplaceLogicTest.NS;
import static gregtech.common.metatileentities.storage.QuantumMultiTankFluidReplaceLogicTest.assertSlotFluid;
import static gregtech.common.metatileentities.storage.QuantumMultiTankFluidReplaceLogicTest.capOf;
import static gregtech.common.metatileentities.storage.QuantumMultiTankFluidReplaceLogicTest.concrete;
import static gregtech.common.metatileentities.storage.QuantumMultiTankFluidReplaceLogicTest.concreteStep;
import static gregtech.common.metatileentities.storage.QuantumMultiTankFluidReplaceLogicTest.createConcreteReplaceRecipe;
import static gregtech.common.metatileentities.storage.QuantumMultiTankFluidReplaceLogicTest.lava;
import static gregtech.common.metatileentities.storage.QuantumMultiTankFluidReplaceLogicTest.multiTankSlot1Only;
import static gregtech.common.metatileentities.storage.QuantumMultiTankFluidReplaceLogicTest.multiTankWith;
import static gregtech.common.metatileentities.storage.QuantumMultiTankFluidReplaceLogicTest.water;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumMultiTankLockedReplaceTest {

    private static Fluid bucketFluid;

    @BeforeAll
    static void setUpClass() {
        QuantumMultiTankFluidReplaceLogicTest.setUpClass();
        bucketFluid = RecipeUnitTestFixtures.testFluid("qmt_locked_bucket_fluid");
        FluidRegistry.addBucketForFluid(bucketFluid);
    }

    @AfterAll
    static void tearDownClass() {
        QuantumMultiTankFluidReplaceLogicTest.tearDownClass();
    }

    private static ItemStack lockedWaterTank(boolean lockAllSlots) {
        ItemStack stack = multiTankWith(water, 1_000, null, 0);
        NBTTagCompound tag = stack.getTagCompound();
        assertNotNull(tag);
        tag.setBoolean("IsLocked", true);
        tag.setTag("LockedFluid_0", new FluidStack(water, 1).writeToNBT(new NBTTagCompound()));
        if (lockAllSlots) {
            for (int i = 1; i < 4; i++) {
                tag.setTag("LockedFluid_" + i, new FluidStack(lava, 1).writeToNBT(new NBTTagCompound()));
            }
        }
        return stack;
    }

    private static InventoryCrafting grid(ItemStack first, ItemStack second) {
        InventoryCrafting inv = new InventoryCrafting(new DummyContainer(), 3, 3);
        inv.setInventorySlotContents(0, first);
        inv.setInventorySlotContents(1, second);
        return inv;
    }

    private static void assertAllFourSlotsLockedNonConcrete(ItemStack tank) {
        NBTTagCompound tag = tank.getTagCompound();
        assertNotNull(tag);
        for (int i = 0; i < 4; i++) {
            FluidStack lock = FluidStack.loadFluidStackFromNBT(tag.getCompoundTag("LockedFluid_" + i));
            assertNotNull(lock);
            assertEquals(i == 0 ? water : lava, lock.getFluid());
        }
    }

    @Test
    void craftingLogicSkipsAllLockedTankAndUsesUnlockedTankToCraftConcrete() {
        FluidReplaceRecipe recipe = createConcreteReplaceRecipe();
        ItemStackHandler storage = new ItemStackHandler(3);
        storage.setStackInSlot(0, lockedWaterTank(true));
        storage.setStackInSlot(1, multiTankSlot1Only(water, 1_000));
        storage.setStackInSlot(2, new ItemStack(Items.CLAY_BALL));
        ItemStackHandler matrix = new ItemStackHandler(9);
        CraftingRecipeLogic logic = new CraftingRecipeLogic(null, storage, matrix);
        CraftingInputSlot inputSlot0 = CraftingInputSlot.create(logic, matrix, 0);

        assertTrue(logic.executeChainStep(concreteStep(recipe)));
        assertTrue(inputSlot0.hasIngredients);
        assertSlotFluid(storage.getStackInSlot(0), 0, water, 1_000);
        assertAllFourSlotsLockedNonConcrete(storage.getStackInSlot(0));
        assertSlotFluid(storage.getStackInSlot(1), 0, concrete, 1_000);
        assertSlotFluid(storage.getStackInSlot(1), 1, null, 0);
        assertTrue(storage.getStackInSlot(2).isEmpty());
    }

    @Test
    void craftingLogicRejectsAllLockedTankWhenNoFallbackExists() {
        FluidReplaceRecipe recipe = createConcreteReplaceRecipe();
        ItemStackHandler storage = new ItemStackHandler(3);
        storage.setStackInSlot(0, lockedWaterTank(true));
        storage.setStackInSlot(1, new ItemStack(Items.CLAY_BALL));
        ItemStackHandler matrix = new ItemStackHandler(9);
        CraftingRecipeLogic logic = new CraftingRecipeLogic(null, storage, matrix);
        CraftingInputSlot inputSlot0 = CraftingInputSlot.create(logic, matrix, 0);

        assertFalse(logic.executeChainStep(concreteStep(recipe)));
        assertFalse(inputSlot0.hasIngredients);
        assertSlotFluid(storage.getStackInSlot(0), 0, water, 1_000);
        assertAllFourSlotsLockedNonConcrete(storage.getStackInSlot(0));
        assertEquals(1, storage.getStackInSlot(1).getCount());
        assertTrue(storage.getStackInSlot(2).isEmpty());
    }

    @Test
    void canReplaceContainerNeverMutatesCandidateAcrossLockedUnlockedAndMixedTanks() {
        FluidReplaceRecipe recipe = createConcreteReplaceRecipe();
        ItemStack unlockedStacked = multiTankSlot1Only(water, 1_000);
        unlockedStacked.setCount(2);
        ItemStack allLocked = lockedWaterTank(true);
        ItemStack partialLocked = lockedWaterTank(false);
        ItemStack mixed = multiTankWith(water, 1_000, lava, 5_000);

        assertTrue(recipe.canReplaceContainer(unlockedStacked));
        assertEquals(2, unlockedStacked.getCount());
        assertSlotFluid(unlockedStacked, 1, water, 1_000);
        assertFalse(recipe.canReplaceContainer(allLocked));
        assertSlotFluid(allLocked, 0, water, 1_000);
        assertAllFourSlotsLockedNonConcrete(allLocked);
        assertTrue(recipe.canReplaceContainer(partialLocked));
        assertSlotFluid(partialLocked, 0, water, 1_000);
        assertFalse(recipe.canReplaceContainer(mixed));
        assertSlotFluid(mixed, 0, water, 1_000);
        assertSlotFluid(mixed, 1, lava, 5_000);
        assertFalse(recipe.canReplaceContainer(ItemStack.EMPTY));
    }

    @Test
    void canReplaceContainerAndMatchesAgreeOnLockedAndPartialTanks() {
        FluidReplaceRecipe concreteRecipe = createConcreteReplaceRecipe();
        ItemStack clay = new ItemStack(Items.CLAY_BALL);
        InventoryCrafting lockedGrid = grid(lockedWaterTank(true), clay);
        assertFalse(concreteRecipe.canReplaceContainer(lockedWaterTank(true)));
        assertFalse(concreteRecipe.matches(lockedGrid, null));
        assertTrue(concreteRecipe.getCraftingResult(lockedGrid).isEmpty());

        InventoryCrafting partialGrid = grid(lockedWaterTank(false), clay);
        assertTrue(concreteRecipe.canReplaceContainer(lockedWaterTank(false)));
        assertTrue(concreteRecipe.matches(partialGrid, null));
        assertSlotFluid(concreteRecipe.getCraftingResult(partialGrid), 1, concrete, 1_000);
    }

    @Test
    void tryFillBucketOutputMatchesAndResultAgreeForWaterLavaAndDisabledUniversalBucket() {
        ItemStack clay = new ItemStack(Items.CLAY_BALL);
        ItemStack waterBucket = new ItemStack(Items.WATER_BUCKET);
        ItemStack lavaBucket = new ItemStack(Items.LAVA_BUCKET);
        FluidReplaceRecipe waterOut = new FluidReplaceRecipe(false, new ResourceLocation(NS, "water_out"),
                multiTankWith(water, 1_000, null, 0), "FC", 'F', lavaBucket, 'C', clay);
        FluidReplaceRecipe lavaOut = new FluidReplaceRecipe(false, new ResourceLocation(NS, "lava_out"),
                multiTankWith(lava, 1_000, null, 0), "FC", 'F', waterBucket, 'C', clay);
        assertTrue(waterOut.canReplaceContainer(lavaBucket) && waterOut.matches(grid(lavaBucket, clay), null));
        assertEquals(Items.WATER_BUCKET, waterOut.getCraftingResult(grid(lavaBucket, clay)).getItem());
        assertTrue(lavaOut.canReplaceContainer(waterBucket) && lavaOut.matches(grid(waterBucket, clay), null));
        assertEquals(Items.LAVA_BUCKET, lavaOut.getCraftingResult(grid(waterBucket, clay)).getItem());

        FluidReplaceRecipe bucketOut = new FluidReplaceRecipe(false, new ResourceLocation(NS, "bucket_out"),
                multiTankWith(bucketFluid, 1_000, null, 0), "FC", 'F', waterBucket, 'C', clay);
        ItemStack taggedOut = multiTankWith(null, 0, null, 0);
        FluidStack taggedWater = new FluidStack(water, 1_000);
        taggedWater.tag = new NBTTagCompound();
        taggedWater.tag.setBoolean("purity", true);
        capOf(taggedOut).fill(taggedWater, true);
        FluidReplaceRecipe taggedOutRecipe = new FluidReplaceRecipe(false, new ResourceLocation(NS, "tagged_out"),
                taggedOut, "FC", 'F', lavaBucket, 'C', clay);
        assertFalse(bucketOut.canReplaceContainer(waterBucket) || bucketOut.matches(grid(waterBucket, clay), null));
        assertTrue(bucketOut.getCraftingResult(grid(waterBucket, clay)).isEmpty());
        assertFalse(taggedOutRecipe.canReplaceContainer(lavaBucket) || taggedOutRecipe.matches(grid(lavaBucket, clay), null));
        assertTrue(taggedOutRecipe.getCraftingResult(grid(lavaBucket, clay)).isEmpty());
    }
}
