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
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.items.IItemHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoalJetpackInventoryNbtTest {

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
    void overflowSlotSurvivesLiveSlotMutationAndSave() {
        ItemStack stack = PlungerTestFixtures.coalJetpackStack();
        NBTTagCompound root = new NBTTagCompound();
        NBTTagCompound invTag = CoalJetpackCopyStateTest.invTag(5, 0, new ItemStack(Items.BUCKET, 1));
        NBTTagCompound overflow = new NBTTagCompound();
        overflow.setInteger("Slot", 4);
        new ItemStack(Items.DIAMOND, 3).writeToNBT(overflow);
        invTag.getTagList("Items", Constants.NBT.TAG_COMPOUND).appendTag(overflow);
        root.setTag("CoalJetpackInv", invTag);
        stack.setTagCompound(root);

        CoalJetpack.Inventory inv = CoalJetpackCopyStateTest.inventoryOf(stack);
        assertEquals(4, inv.getSlots());
        assertEquals(Items.BUCKET, inv.getStackInSlot(0).getItem());
        assertTrue(inv.insertItem(CoalJetpack.State.SLOT_FUEL, new ItemStack(Items.COAL, 5), false).isEmpty());

        NBTTagCompound persisted = stack.getTagCompound().getCompoundTag("CoalJetpackInv");
        assertEquals(5, persisted.getInteger("Size"));
        ItemStack preservedOverflow = findSlotInList(persisted.getTagList("Items", Constants.NBT.TAG_COMPOUND), 4);
        assertEquals(Items.DIAMOND, preservedOverflow.getItem());
        assertEquals(3, preservedOverflow.getCount());
    }

    @Test
    void directDeserializeHandlesTruncatedNegativeSizesAndPostTagReplacementSave() {
        ItemStack stack = PlungerTestFixtures.coalJetpackStack();
        CoalJetpack.Inventory inv = CoalJetpackCopyStateTest.inventoryOf(stack);

        inv.deserializeNBT(CoalJetpackCopyStateTest.invTag(1, 0, new ItemStack(Items.BUCKET, 1)));
        assertEquals(4, inv.getSlots());
        assertEquals(Items.BUCKET, inv.getStackInSlot(0).getItem());

        inv.deserializeNBT(CoalJetpackCopyStateTest.invTag(-3, CoalJetpack.State.SLOT_FUEL,
                new ItemStack(Items.COAL, 6)));
        assertEquals(4, inv.getSlots());
        assertEquals(6, inv.getStackInSlot(CoalJetpack.State.SLOT_FUEL).getCount());

        NBTTagCompound staleTag = new NBTTagCompound();
        staleTag.setTag("CoalJetpackInv", CoalJetpackCopyStateTest.invTag(4, CoalJetpack.State.SLOT_FUEL,
                new ItemStack(Items.COAL, 1)));
        stack.setTagCompound(staleTag);
        inv.deserializeNBT(CoalJetpackCopyStateTest.invTag(4, CoalJetpack.State.SLOT_FUEL,
                new ItemStack(Items.COAL, 9)));
        inv.save();
        assertEquals(9, CoalJetpackCopyStateTest.inventoryOf(stack.copy())
                .getStackInSlot(CoalJetpack.State.SLOT_FUEL).getCount());
    }

    @Test
    void clearingTagResetsPreviouslyLoadedOverflowEntries() {
        ItemStack stack = PlungerTestFixtures.coalJetpackStack();
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("CoalJetpackInv", CoalJetpackCopyStateTest.invTag(5, 4, new ItemStack(Items.DIAMOND, 2)));
        stack.setTagCompound(root);

        CoalJetpack.Inventory inv = CoalJetpackCopyStateTest.inventoryOf(stack);
        assertEquals(4, inv.getSlots());
        stack.setTagCompound(null);
        inv.save();
        NBTTagCompound persisted = stack.getTagCompound().getCompoundTag("CoalJetpackInv");
        assertEquals(4, persisted.getInteger("Size"));
        assertTrue(findSlotInList(persisted.getTagList("Items", Constants.NBT.TAG_COMPOUND), 4).isEmpty());
    }

    @Test
    void inPlaceFuelSplitPersistsThroughStateSaveWithoutDuplication() {
        ItemStack stack = CoalJetpackCopyStateTest.loadedJetpack(5000, 0, 0, 0, 0, 7);
        CoalJetpack.State state = CoalJetpackCopyStateTest.stateOf(stack);
        CoalJetpack.Inventory inv = CoalJetpackCopyStateTest.inventoryOf(stack);

        ItemStack withdrawn = inv.getStackInSlot(CoalJetpack.State.SLOT_FUEL).splitStack(7);
        assertEquals(7, withdrawn.getCount());
        state.save();

        ItemStack copy = stack.copy();
        assertTrue(CoalJetpackCopyStateTest.inventoryOf(copy).getStackInSlot(CoalJetpack.State.SLOT_FUEL).isEmpty());
    }

    private static ItemStack findSlotInList(NBTTagList list, int targetSlot) {
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            if (entry.getInteger("Slot") == targetSlot) {
                return new ItemStack(entry);
            }
        }
        return ItemStack.EMPTY;
    }
}
