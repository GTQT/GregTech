package gregtech.api.util.virtualregistry;

import gregtech.api.util.virtualregistry.entries.VirtualTank;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VirtualRegistryMapValidationTest {

    @BeforeAll
    static void init() {
        Bootstrap.register();
    }

    private static NBTTagCompound validChestRoot(String name, String color) {
        VirtualChest chest = new VirtualChest();
        chest.setColor(color);
        chest.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));
        NBTTagCompound bucket = new NBTTagCompound();
        bucket.setTag(name, chest.serializeNBT());
        NBTTagCompound root = new NBTTagCompound();
        root.setTag(EntryTypes.ENDER_ITEM.toString(), bucket);
        return root;
    }

    private static NBTTagCompound validTankRoot(String name, String color, int capacity) {
        VirtualTank tank = new VirtualTank(capacity);
        tank.setColor(color);
        tank.setFluid(new FluidStack(FluidRegistry.WATER, 100));
        NBTTagCompound bucket = new NBTTagCompound();
        bucket.setTag(name, tank.serializeNBT());
        NBTTagCompound root = new NBTTagCompound();
        root.setTag(EntryTypes.ENDER_FLUID.toString(), bucket);
        return root;
    }

    @Test
    void crudAndInvalidateAllWorkAsExpected() {
        VirtualRegistryMap map = new VirtualRegistryMap();
        assertTrue(map.isEmpty());
        assertNull(map.getEntry(EntryTypes.ENDER_ITEM, "a"));
        assertFalse(map.contains(EntryTypes.ENDER_ITEM, "a"));
        assertNull(map.deleteEntry(EntryTypes.ENDER_ITEM, "a"));
        assertTrue(map.getEntryNames(EntryTypes.ENDER_ITEM).isEmpty());
        VirtualChest c1 = new VirtualChest();
        c1.setColor("00FF0000");
        map.addEntry("b", c1);
        map.addEntry("a", new VirtualChest());
        assertEquals(new TreeSet<>(Arrays.asList("a", "b")), map.getEntryNames(EntryTypes.ENDER_ITEM));
        assertEquals(2, map.entryCount());
        assertTrue(map.contains(EntryTypes.ENDER_ITEM, "b"));
        assertFalse(map.contains(EntryTypes.ENDER_ITEM, "missing"));
        assertEquals(c1, map.deleteEntry(EntryTypes.ENDER_ITEM, "b"));
        assertTrue(map.contains(EntryTypes.ENDER_ITEM, "a"));
        assertEquals(VirtualEntry.class, map.deleteEntry(EntryTypes.ENDER_ITEM, "a").getClass().getSuperclass());
        assertTrue(map.isEmpty());
        map.addEntry("a", new VirtualChest());
        map.invalidateAll();
        assertTrue(map.isEmpty());
        VirtualRegistryMap roundTripped = new VirtualRegistryMap(validChestRoot("k#0000FF00", "0000FF00"));
        assertEquals(1, roundTripped.entryCount());
        roundTripped.clear();
        assertTrue(roundTripped.isEmpty());
    }

    @Test
    void deserializeStrictRejectsInvalidBucketsColorsAndLimits() {
        NBTTagCompound badBucket = new NBTTagCompound();
        badBucket.setInteger("x", 1);
        assertThrows(IllegalArgumentException.class, () -> VirtualRegistryMap.deserializeStrict(badBucket, new int[1], 5));
        NBTTagCompound unknown = new NBTTagCompound();
        unknown.setTag("gregtech:unknown", new NBTTagCompound());
        assertThrows(IllegalArgumentException.class, () -> VirtualRegistryMap.deserializeStrict(unknown, new int[1], 5));
        NBTTagCompound ok = validChestRoot("box#0000FF00", "0000FF00");
        assertEquals(1, VirtualRegistryMap.deserializeStrict(ok, new int[1], 5).entryCount());
        assertThrows(IllegalArgumentException.class, () -> VirtualRegistryMap.deserializeStrict(ok, new int[1], 0));
        assertThrows(IllegalArgumentException.class, () -> VirtualRegistryMap.deserializeStrict(
                validChestRoot("box#FFFFFFFF", "FFFFFFFF"), new int[1], 5));
        assertThrows(IllegalArgumentException.class, () -> VirtualRegistryMap.deserializeStrict(
                validChestRoot("box#0000AA00", "0000BB00"), new int[1], 5));
        assertThrows(IllegalArgumentException.class, () -> VirtualRegistryMap.deserializeStrict(
                validChestRoot("box#NOTHEX00", "NOTHEX00"), new int[1], 5));
        assertEquals(1, VirtualRegistryMap.deserializeStrict(
                validChestRoot("box", "0000FF00"), new int[1], 5).entryCount());
        NBTTagCompound nonComp = validChestRoot("box#0000FF00", "0000FF00");
        nonComp.getCompoundTag(EntryTypes.ENDER_ITEM.toString()).setInteger("box#0000FF00", 1);
        assertThrows(IllegalArgumentException.class, () -> VirtualRegistryMap.deserializeStrict(nonComp, new int[1], 5));
        NBTTagCompound badDesc = validChestRoot("box#0000FF00", "0000FF00");
        NBTTagCompound badDescEntry = badDesc.getCompoundTag(EntryTypes.ENDER_ITEM.toString()).getCompoundTag("box#0000FF00");
        badDescEntry.setInteger(VirtualEntry.DESC_KEY, 9);
        assertThrows(IllegalArgumentException.class, () -> VirtualRegistryMap.deserializeStrict(badDesc, new int[1], 5));
        badDescEntry.setString(VirtualEntry.DESC_KEY, new String(new char[VirtualEntry.MAX_DESCRIPTION_LENGTH + 1]).replace('\0', 'a'));
        assertThrows(IllegalArgumentException.class, () -> VirtualRegistryMap.deserializeStrict(badDesc, new int[1], 5));
    }

    @Test
    void deserializeStrictRejectsInvalidChestAndTankPayloads() {
        NBTTagCompound root = validChestRoot("box#0000FF00", "0000FF00");
        NBTTagCompound entry = root.getCompoundTag(EntryTypes.ENDER_ITEM.toString()).getCompoundTag("box#0000FF00");
        entry.getCompoundTag("handler").setInteger("Size", 5);
        assertThrows(IllegalArgumentException.class, () -> VirtualRegistryMap.deserializeStrict(root, new int[1], 5));
        entry.getCompoundTag("handler").setInteger("Size", VirtualChest.DEFAULT_SIZE);
        NBTTagList badItems = new NBTTagList();
        badItems.appendTag(new NBTTagInt(1));
        entry.getCompoundTag("handler").setTag("Items", badItems);
        assertThrows(IllegalArgumentException.class, () -> VirtualRegistryMap.deserializeStrict(root, new int[1], 5));
        entry.getCompoundTag("handler").setInteger("Items", 1);
        assertThrows(IllegalArgumentException.class, () -> VirtualRegistryMap.deserializeStrict(root, new int[1], 5));
        NBTTagCompound emptyTank = validTankRoot("t#00112233", "00112233", 1000);
        emptyTank.getCompoundTag(EntryTypes.ENDER_FLUID.toString()).getCompoundTag("t#00112233").removeTag("fluid");
        assertEquals(1, VirtualRegistryMap.deserializeStrict(emptyTank, new int[1], 5).entryCount());
        assertEquals(1, VirtualRegistryMap.deserializeStrict(
                validTankRoot("t#00112233", "00112233", 1000), new int[1], 5).entryCount());
        NBTTagCompound zeroFluid = validTankRoot("t#00112233", "00112233", 1000);
        zeroFluid.getCompoundTag(EntryTypes.ENDER_FLUID.toString()).getCompoundTag("t#00112233").getCompoundTag("fluid").setInteger("Amount", 0);
        assertThrows(IllegalArgumentException.class, () -> VirtualRegistryMap.deserializeStrict(zeroFluid, new int[1], 5));
        assertThrows(IllegalArgumentException.class, () -> VirtualRegistryMap.deserializeStrict(
                validTankRoot("t#00112233", "00112233", 50), new int[1], 5));
        assertThrows(IllegalArgumentException.class, () -> VirtualRegistryMap.deserializeStrict(
                validTankRoot("t#00112233", "00112233", 0), new int[1], 5));
        assertThrows(IllegalArgumentException.class, () -> VirtualRegistryMap.deserializeStrict(
                validTankRoot("t#00112233", "00112233", VirtualTank.DEFAULT_CAPACITY * 1025), new int[1], 5));
    }

    @Test
    void deserializeStrictValidatesMissingTagsAndLenientDeserializeSkipsUnknown() {
        NBTTagCompound lenient = new NBTTagCompound();
        lenient.setTag("gregtech:unknown", new NBTTagCompound());
        lenient.setTag("unknown_short", new NBTTagCompound());
        NBTTagCompound itemsBucket = new NBTTagCompound();
        itemsBucket.setTag("bad#FFFFFFFF", new VirtualChest().serializeNBT());
        lenient.setTag(EntryTypes.ENDER_ITEM.toString(), itemsBucket);
        assertTrue(new VirtualRegistryMap(lenient).isEmpty());
        NBTTagCompound root = validChestRoot("box#0000FF00", "0000FF00");
        NBTTagCompound entry = root.getCompoundTag(EntryTypes.ENDER_ITEM.toString()).getCompoundTag("box#0000FF00");
        entry.removeTag(VirtualEntry.COLOR_KEY);
        assertThrows(IllegalArgumentException.class, () -> VirtualRegistryMap.deserializeStrict(root, new int[1], 5));
        entry.setString(VirtualEntry.COLOR_KEY, "0000FF00");
        entry.removeTag("handler");
        assertThrows(IllegalArgumentException.class, () -> VirtualRegistryMap.deserializeStrict(root, new int[1], 5));
        NBTTagCompound tankRoot = validTankRoot("t#00112233", "00112233", 1000);
        NBTTagCompound tEntry = tankRoot.getCompoundTag(EntryTypes.ENDER_FLUID.toString()).getCompoundTag("t#00112233");
        tEntry.removeTag("capacity");
        assertThrows(IllegalArgumentException.class, () -> VirtualRegistryMap.deserializeStrict(tankRoot, new int[1], 5));
        tEntry.setInteger("capacity", 1000);
        tEntry.setInteger("fluid", 42);
        assertThrows(IllegalArgumentException.class, () -> VirtualRegistryMap.deserializeStrict(tankRoot, new int[1], 5));
        tEntry.setTag("fluid", new NBTTagCompound());
        assertThrows(IllegalArgumentException.class, () -> VirtualRegistryMap.deserializeStrict(tankRoot, new int[1], 5));
    }

    @Test
    void deserializeStrictValidatesChestItemSlotsAndFields() {
        NBTTagCompound cRoot = validChestRoot("box#0000FF00", "0000FF00");
        NBTTagCompound h = cRoot.getCompoundTag(EntryTypes.ENDER_ITEM.toString())
                .getCompoundTag("box#0000FF00").getCompoundTag("handler");
        h.removeTag("Items");
        assertThrows(IllegalArgumentException.class, () -> VirtualRegistryMap.deserializeStrict(cRoot, new int[1], 5));
        NBTTagList badSlot = new NBTTagList();
        badSlot.appendTag(new NBTTagCompound());
        h.setTag("Items", badSlot);
        assertThrows(IllegalArgumentException.class, () -> VirtualRegistryMap.deserializeStrict(cRoot, new int[1], 5));
        badSlot.getCompoundTagAt(0).setInteger("Slot", -1);
        assertThrows(IllegalArgumentException.class, () -> VirtualRegistryMap.deserializeStrict(cRoot, new int[1], 5));
        badSlot.getCompoundTagAt(0).setInteger("Slot", 0);
        badSlot.getCompoundTagAt(0).setString("id", "");
        assertThrows(IllegalArgumentException.class, () -> VirtualRegistryMap.deserializeStrict(cRoot, new int[1], 5));
        badSlot.getCompoundTagAt(0).setString("id", "minecraft:iron_ingot");
        badSlot.getCompoundTagAt(0).setByte("Count", (byte) 0);
        assertThrows(IllegalArgumentException.class, () -> VirtualRegistryMap.deserializeStrict(cRoot, new int[1], 5));
        badSlot.getCompoundTagAt(0).setByte("Count", (byte) 1);
        badSlot.appendTag(badSlot.getCompoundTagAt(0).copy());
        assertThrows(IllegalArgumentException.class, () -> VirtualRegistryMap.deserializeStrict(cRoot, new int[1], 5));
        badSlot.removeTag(1);
        badSlot.getCompoundTagAt(0).setString("id", "no:such_item_xyz");
        assertThrows(IllegalArgumentException.class, () -> VirtualRegistryMap.deserializeStrict(cRoot, new int[1], 5));
    }
}
