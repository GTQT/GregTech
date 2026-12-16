package gregtech.common.items.battery;

import gregtech.api.GTValues;
import gregtech.api.capability.IElectricItem;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.Constants;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static gregtech.common.items.battery.BatteryCaseTestSupport.electricOf;
import static gregtech.common.items.battery.BatteryCaseTestSupport.evBattery;
import static gregtech.common.items.battery.BatteryCaseTestSupport.invTag;
import static gregtech.common.items.battery.BatteryCaseTestSupport.newCaseStack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BatteryCaseInventoryNbtTest {

    private static BatteryCaseTestSupport.Env env;

    @BeforeAll
    static void setUp() {
        env = BatteryCaseTestSupport.startEnv();
    }

    @AfterAll
    static void tearDown() {
        if (env != null) env.close();
    }

    @Test
    void overflowBatterySlotSurvivesSlotZeroDischargeAndSave() {
        ItemStack stack = newCaseStack();
        NBTTagCompound root = new NBTTagCompound();
        NBTTagCompound invTag = invTag(5, 0, evBattery(2_000_000L));
        NBTTagCompound overflow = new NBTTagCompound();
        overflow.setInteger("Slot", 4);
        evBattery(4_500_000L).writeToNBT(overflow);
        invTag.getTagList("Items", Constants.NBT.TAG_COMPOUND).appendTag(overflow);
        root.setTag(BatteryCaseInventory.NBT_KEY, invTag);
        stack.setTagCompound(root);

        BatteryCaseInventory inv = BatteryCaseBehavior.getInventory(stack);
        IElectricItem energy = electricOf(stack);
        assertEquals(BatteryCaseInventory.SIZE, inv.getSlots());
        assertEquals(500_000L, energy.discharge(500_000L, GTValues.EV, true, true, false));
        assertEquals(1_500_000L, energy.getCharge());

        NBTTagCompound persisted = stack.getTagCompound().getCompoundTag(BatteryCaseInventory.NBT_KEY);
        assertEquals(5, persisted.getInteger("Size"));
        ItemStack slot4 = findSlotInList(persisted.getTagList("Items", Constants.NBT.TAG_COMPOUND), 4);
        assertEquals(4_500_000L, electricOf(slot4).getCharge());
    }

    @Test
    void directDeserializeHandlesTruncatedNegativeSizesAndPostTagReplacementSave() {
        ItemStack stack = newCaseStack();
        BatteryCaseInventory inv = BatteryCaseBehavior.getInventory(stack);

        inv.deserializeNBT(invTag(1, 0, evBattery(1_000_000L)));
        assertEquals(BatteryCaseInventory.SIZE, inv.getSlots());
        assertEquals(1_000_000L, inv.getTotalCharge());

        inv.deserializeNBT(invTag(-3, 1, evBattery(2_500_000L)));
        assertEquals(BatteryCaseInventory.SIZE, inv.getSlots());
        assertEquals(2_500_000L, inv.getTotalCharge());

        NBTTagCompound staleTag = new NBTTagCompound();
        staleTag.setTag(BatteryCaseInventory.NBT_KEY, invTag(4, 0, evBattery(100_000L)));
        stack.setTagCompound(staleTag);
        inv.deserializeNBT(invTag(4, 0, evBattery(3_300_000L)));
        inv.save();
        assertEquals(3_300_000L, electricOf(stack.copy()).getCharge());
    }

    @Test
    void clearingTagResetsPreviouslyLoadedOverflowEntries() {
        ItemStack stack = newCaseStack();
        NBTTagCompound root = new NBTTagCompound();
        root.setTag(BatteryCaseInventory.NBT_KEY, invTag(5, 4, evBattery(3_000_000L)));
        stack.setTagCompound(root);

        BatteryCaseInventory inv = BatteryCaseBehavior.getInventory(stack);
        assertEquals(BatteryCaseInventory.SIZE, inv.getSlots());
        stack.setTagCompound(null);
        inv.save();
        NBTTagCompound persisted = stack.getTagCompound().getCompoundTag(BatteryCaseInventory.NBT_KEY);
        assertEquals(BatteryCaseInventory.SIZE, persisted.getInteger("Size"));
        assertTrue(findSlotInList(persisted.getTagList("Items", Constants.NBT.TAG_COMPOUND), 4).isEmpty());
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
