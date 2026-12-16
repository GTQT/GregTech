package gregtech.common.items.armor;

import gregtech.api.modules.IModuleManager;
import gregtech.testutil.ItemHandlerTestSupport;
import gregtech.testutil.PlungerTestFixtures;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoalJetpackCopyStateTest {

    private static IModuleManager previousModuleManager;
    private static Capability<IFluidHandlerItem> previousFluidCap;
    private static Capability<IItemHandler> previousItemCap;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        previousItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
        previousFluidCap = CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
        if (CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY == null) {
            CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY =
                    Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        }
    }

    @AfterAll
    static void tearDown() {
        CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY = previousFluidCap;
        ItemHandlerTestSupport.restoreItemHandlerCapability(previousItemCap);
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void copyPreservesLiveFluidHeatBurnAndInventoryAcrossSave() {
        ItemStack original = loadedJetpack(5000, 2000, 380, 120, 1600, 8);
        ItemStack copy = original.copy();

        CoalJetpack.State copyState = stateOf(copy);
        CoalJetpack.Inventory copyInv = inventoryOf(copy);
        assertEquals(5000, copyState.getTankProperties()[0].getContents().amount);
        assertEquals(2000, copyState.getTankProperties()[1].getContents().amount);
        assertEquals(8, copyInv.getStackInSlot(CoalJetpack.State.SLOT_FUEL).getCount());

        copyState.save();
        NBTTagCompound savedTag = copy.getTagCompound();
        assertNotNull(savedTag);
        assertEquals(380, savedTag.getInteger("CurrentTemperature"));
        assertEquals(120, savedTag.getInteger("FuelBurnTimeLeft"));
        assertEquals(1600, savedTag.getInteger("FuelMaxBurnTime"));
        assertEquals(5000, FluidStack.loadFluidStackFromNBT(savedTag.getCompoundTag("WaterTank")).amount);
        assertEquals(2000, FluidStack.loadFluidStackFromNBT(savedTag.getCompoundTag("SteamTank")).amount);
    }

    @Test
    void copyMutationsStayIsolatedFromOriginal() {
        ItemStack original = loadedJetpack(5000, 2000, 380, 120, 1600, 8);
        ItemStack copy = original.copy();
        CoalJetpack.State copyState = stateOf(copy);
        CoalJetpack.Inventory copyInv = inventoryOf(copy);

        assertEquals(1000, copyState.fill(new FluidStack(FluidRegistry.WATER, 1000), true));
        assertEquals(500, copyState.drain(500, true).amount);
        assertTrue(copyInv.insertItem(CoalJetpack.State.SLOT_FUEL, new ItemStack(Items.COAL, 4), false).isEmpty());

        assertEquals(6000, copyState.getTankProperties()[0].getContents().amount);
        assertEquals(1500, copyState.getTankProperties()[1].getContents().amount);
        assertEquals(12, copyInv.getStackInSlot(CoalJetpack.State.SLOT_FUEL).getCount());
        assertEquals(5000, stateOf(original).getTankProperties()[0].getContents().amount);
        assertEquals(2000, stateOf(original).getTankProperties()[1].getContents().amount);
        assertEquals(8, inventoryOf(original).getStackInSlot(CoalJetpack.State.SLOT_FUEL).getCount());
    }

    @Test
    void copyInventoryWriteAndDirectSavePreserveBoilerNbt() {
        ItemStack original = loadedJetpack(5000, 2000, 350, 80, 1600, 8);
        ItemStack copy = original.copy();
        CoalJetpack.Inventory copyInv = inventoryOf(copy);
        assertTrue(copyInv.insertItem(CoalJetpack.State.SLOT_FUEL, new ItemStack(Items.COAL, 2), false).isEmpty());
        assertEquals(10, copyInv.getStackInSlot(CoalJetpack.State.SLOT_FUEL).getCount());

        CoalJetpack.State copyState = stateOf(copy);
        assertEquals(5000, copyState.getTankProperties()[0].getContents().amount);
        copyState.save();
        assertEquals(350, copy.getTagCompound().getInteger("CurrentTemperature"));

        ItemStack directSaveStack = PlungerTestFixtures.coalJetpackStack();
        CoalJetpack.State cachedState = stateOf(directSaveStack);
        directSaveStack.setTagCompound(original.getTagCompound().copy());
        cachedState.save();
        assertEquals(5000, FluidStack.loadFluidStackFromNBT(
                directSaveStack.getTagCompound().getCompoundTag("WaterTank")).amount);
        assertEquals(350, directSaveStack.getTagCompound().getInteger("CurrentTemperature"));
    }

    @Test
    void tagReplacementClearAndNbtRoundTripStayConsistent() {
        ItemStack stack = loadedJetpack(5000, 2000, 400, 50, 1600, 8);
        CoalJetpack.State state = stateOf(stack);
        CoalJetpack.Inventory inv = inventoryOf(stack);
        NBTTagCompound replacement = new NBTTagCompound();
        replacement.setInteger("CurrentTemperature", 210);
        replacement.setTag("WaterTank", new FluidStack(FluidRegistry.WATER, 3000).writeToNBT(new NBTTagCompound()));
        replacement.setTag("CoalJetpackInv", invTag(2, CoalJetpack.State.SLOT_FUEL, new ItemStack(Items.COAL, 4)));

        stack.setTagCompound(replacement);
        assertEquals(4, inv.getSlots());
        assertEquals(3000, state.getTankProperties()[0].getContents().amount);
        assertNull(state.getTankProperties()[1].getContents());
        assertEquals(4, inv.getStackInSlot(CoalJetpack.State.SLOT_FUEL).getCount());

        ItemStack roundTrip = new ItemStack(stack.writeToNBT(new NBTTagCompound()));
        assertEquals(3000, stateOf(roundTrip).getTankProperties()[0].getContents().amount);
        assertEquals(4, inventoryOf(roundTrip).getStackInSlot(CoalJetpack.State.SLOT_FUEL).getCount());

        stack.setTagCompound(null);
        assertNull(state.getTankProperties()[0].getContents());
        assertTrue(inv.getStackInSlot(CoalJetpack.State.SLOT_FUEL).isEmpty());
    }

    @Test
    void freshNullTagTickBoilerPreservesUnsavedStateAcrossInitialInventoryWrite() {
        ItemStack fresh = PlungerTestFixtures.coalJetpackStack();
        assertNull(fresh.getTagCompound());
        CoalJetpack.State state = stateOf(fresh);
        CoalJetpack.Inventory inv = inventoryOf(fresh);
        inv.deserializeNBT(invTag(4, CoalJetpack.State.SLOT_FUEL, new ItemStack(Items.COAL, 3)));
        assertNull(fresh.getTagCompound());

        state.tickBoiler(0L);
        NBTTagCompound saved = fresh.getTagCompound();
        assertNotNull(saved);
        assertEquals(1600, saved.getInteger("FuelMaxBurnTime"));
        assertEquals(1600, saved.getInteger("FuelBurnTimeLeft"));
        assertTrue(saved.getBoolean("HasNoWater"));
        assertEquals(2, inv.getStackInSlot(CoalJetpack.State.SLOT_FUEL).getCount());
    }

    static ItemStack loadedJetpack(int waterMb, int steamMb, int temp, int burnLeft, int burnMax, int coal) {
        ItemStack stack = PlungerTestFixtures.coalJetpackStack();
        assertEquals(waterMb, stateOf(stack).fill(new FluidStack(FluidRegistry.WATER, waterMb), true));
        assertTrue(inventoryOf(stack).insertItem(CoalJetpack.State.SLOT_FUEL, new ItemStack(Items.COAL, coal), false)
                .isEmpty());
        NBTTagCompound tag = stack.getTagCompound();
        tag.setInteger("CurrentTemperature", temp);
        tag.setInteger("FuelBurnTimeLeft", burnLeft);
        tag.setInteger("FuelMaxBurnTime", burnMax);
        tag.setInteger("TimeBeforeCoolingDown", 15);
        if (steamMb > 0) {
            tag.setTag("SteamTank", new FluidStack(FluidRegistry.LAVA, steamMb).writeToNBT(new NBTTagCompound()));
        }
        return new ItemStack(stack.writeToNBT(new NBTTagCompound()));
    }

    static NBTTagCompound invTag(int size, int slot, ItemStack stack) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("Size", size);
        NBTTagList items = new NBTTagList();
        NBTTagCompound entry = new NBTTagCompound();
        entry.setInteger("Slot", slot);
        stack.writeToNBT(entry);
        items.appendTag(entry);
        tag.setTag("Items", items);
        return tag;
    }

    static CoalJetpack.State stateOf(ItemStack stack) {
        return assertInstanceOf(CoalJetpack.State.class, FluidUtil.getFluidHandler(stack));
    }

    static CoalJetpack.Inventory inventoryOf(ItemStack stack) {
        return assertInstanceOf(CoalJetpack.Inventory.class,
                stack.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null));
    }
}
