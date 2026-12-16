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
import static org.junit.jupiter.api.Assertions.assertNotNull;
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

    @Test
    void opaqueNegativeAndUnresolvedOverflowEntriesSurviveSaveAndReload() {
        ItemStack stack = newCaseStack();
        NBTTagCompound invTag = invTag(6, 0, evBattery(2_000_000L));
        NBTTagList list = invTag.getTagList("Items", Constants.NBT.TAG_COMPOUND);
        list.appendTag(rawEntry(-1, "missingmod:negative_item", 2));
        list.appendTag(rawEntry(4, "missingmod:mystery_item", 3));
        NBTTagCompound root = new NBTTagCompound();
        root.setTag(BatteryCaseInventory.NBT_KEY, invTag);
        stack.setTagCompound(root);

        assertEquals(500_000L, electricOf(stack).discharge(500_000L, GTValues.EV, true, true, false));
        ItemStack reloaded = new ItemStack(stack.writeToNBT(new NBTTagCompound()));
        BatteryCaseInventory reloadedInv = BatteryCaseBehavior.getInventory(reloaded);
        assertEquals(BatteryCaseInventory.SIZE, reloadedInv.getSlots());
        reloadedInv.save();

        NBTTagCompound persisted = reloaded.getTagCompound().getCompoundTag(BatteryCaseInventory.NBT_KEY);
        assertEquals(6, persisted.getInteger("Size"));
        NBTTagList saved = persisted.getTagList("Items", Constants.NBT.TAG_COMPOUND);
        NBTTagCompound neg = findRawSlot(saved, -1);
        NBTTagCompound missing = findRawSlot(saved, 4);
        assertNotNull(neg);
        assertEquals("missingmod:negative_item", neg.getString("id"));
        assertEquals(2, neg.getByte("Count"));
        assertNotNull(missing);
        assertEquals("missingmod:mystery_item", missing.getString("id"));
        assertEquals(3, missing.getByte("Count"));
    }

    private static NBTTagCompound rawEntry(int slot, String id, int count) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("Slot", slot);
        tag.setString("id", id);
        tag.setByte("Count", (byte) count);
        tag.setShort("Damage", (short) 0);
        return tag;
    }

    private static NBTTagCompound findRawSlot(NBTTagList list, int targetSlot) {
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            if (entry.getInteger("Slot") == targetSlot) return entry;
        }
        return null;
    }

    private static ItemStack findSlotInList(NBTTagList list, int targetSlot) {
        NBTTagCompound entry = findRawSlot(list, targetSlot);
        return entry == null ? ItemStack.EMPTY : new ItemStack(entry);
    }
}
