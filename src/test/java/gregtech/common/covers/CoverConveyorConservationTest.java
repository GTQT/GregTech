package gregtech.common.covers;

import gregtech.api.capability.impl.ItemHandlerProxy;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.util.ItemStackHashStrategy;
import gregtech.common.covers.CoverConveyor.ConveyorMode;
import gregtech.common.covers.CoverConveyor.GroupItemInfo;
import gregtech.common.covers.CoverConveyor.TypeItemInfo;
import gregtech.testutil.ItemTransferTestDoubles;
import gregtech.testutil.ItemTransferTestDoubles.PartialAcceptTarget;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.items.ItemStackHandler;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.objects.ObjectOpenCustomHashSet;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoverConveyorConservationTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    private static CoverConveyor createConveyor() {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_conveyor_cons"),
                (d, v, s) -> null, ItemStack.EMPTY);
        CoverConveyor conveyor = new CoverConveyor(def, Mockito.mock(CoverableView.class), EnumFacing.EAST, 1, 64);
        conveyor.setConveyorMode(ConveyorMode.EXPORT);
        return conveyor;
    }

    @Test
    void transferAnyAccountsActualDeliveredAndReturnsRemainderToOutputProxy() {
        CoverConveyor conveyor = createConveyor();
        ItemStackHandler exportItems = new ItemStackHandler(1);
        exportItems.setStackInSlot(0, new ItemStack(Items.STICK, 8));
        ItemHandlerProxy proxy = new ItemHandlerProxy(new ItemStackHandler(0), exportItems);
        PartialAcceptTarget target = ItemTransferTestDoubles.partialAcceptTarget(1, 4, Items.STICK);

        int delivered = conveyor.doTransferItems(target, proxy, 64);

        assertEquals(4, delivered);
        assertEquals(4, target.getStackInSlot(0).getCount());
        assertEquals(4, exportItems.getStackInSlot(0).getCount());
    }

    @Test
    void groupModeAccountsActualDeliveredAndReturnsRemainderToSplitProxy() {
        CoverConveyor conveyor = createConveyor();
        ItemStackHandler importItems = new ItemStackHandler(1);
        ItemStackHandler exportItems = new ItemStackHandler(1);
        exportItems.setStackInSlot(0, new ItemStack(Items.STICK, 8));
        ItemHandlerProxy proxy = new ItemHandlerProxy(importItems, exportItems);
        PartialAcceptTarget target = ItemTransferTestDoubles.partialAcceptTarget(1, 3, Items.STICK);

        Set<ItemStack> types = new ObjectOpenCustomHashSet<>(ItemStackHashStrategy.comparingAllButCount());
        types.add(new ItemStack(Items.STICK));
        GroupItemInfo info = new GroupItemInfo(-1, types, 8);
        Map<Integer, GroupItemInfo> map = new Int2ObjectOpenHashMap<>();
        map.put(-1, info);

        int delivered = conveyor.moveInventoryItems(proxy, target, map, 64);

        assertEquals(3, delivered);
        assertEquals(5, info.totalCount);
        assertTrue(map.containsKey(-1));
        assertEquals(3, target.getStackInSlot(0).getCount());
        assertEquals(5, exportItems.getStackInSlot(0).getCount());
        assertTrue(importItems.getStackInSlot(0).isEmpty());
    }

    @Test
    void exactTransferRejectsDifferingNbtAndDamageSubstitution() {
        ItemStackHandler source = new ItemStackHandler(2);
        ItemStack taggedA = new ItemStack(Items.STICK, 4);
        taggedA.setTagCompound(new NBTTagCompound());
        taggedA.getTagCompound().setInteger("k", 1);
        ItemStack taggedB = new ItemStack(Items.STICK, 4);
        taggedB.setTagCompound(new NBTTagCompound());
        taggedB.getTagCompound().setInteger("k", 2);
        source.setStackInSlot(0, taggedA);
        source.setStackInSlot(1, taggedB);
        ItemStackHandler target = new ItemStackHandler(2);
        TypeItemInfo info = new TypeItemInfo(taggedA.copy(), -1, new IntArrayList(new int[] { 0, 1 }), 8);

        assertFalse(CoverConveyor.moveInventoryItemsExact(source, target, info));
        assertTrue(target.getStackInSlot(0).isEmpty());
        assertEquals(4, source.getStackInSlot(0).getCount());
        assertEquals(4, source.getStackInSlot(1).getCount());
    }

    @Test
    void exactTransferRejectsDifferingCapabilitySubstitution() {
        ItemStack capA = ItemTransferTestDoubles.capStack(1, 4);
        ItemStack capB = ItemTransferTestDoubles.capStack(2, 4);
        assertFalse(capA.areCapsCompatible(capB));

        ItemStackHandler source = new ItemStackHandler(2);
        source.setStackInSlot(0, capA);
        source.setStackInSlot(1, capB);
        ItemStackHandler target = new ItemStackHandler(2);
        TypeItemInfo info = new TypeItemInfo(capA.copy(), -1, new IntArrayList(new int[] { 0, 1 }), 8);

        assertFalse(CoverConveyor.moveInventoryItemsExact(source, target, info));
        assertTrue(target.getStackInSlot(0).isEmpty());
        assertEquals(4, source.getStackInSlot(0).getCount());
        assertEquals(4, source.getStackInSlot(1).getCount());
    }

    @Test
    void exactTransferAbortsAndRestoresWhenRealExtractSubstitutesMismatchedNbt() {
        ItemStack expected = new ItemStack(Items.STICK, 4);
        expected.setTagCompound(new NBTTagCompound());
        expected.getTagCompound().setInteger("v", 1);
        ItemStack wrong = new ItemStack(Items.STICK, 4);
        wrong.setTagCompound(new NBTTagCompound());
        wrong.getTagCompound().setInteger("v", 2);

        ItemStackHandler lyingSource = new ItemStackHandler(2) {
            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                if (slot == 1 && simulate) return expected.copy();
                return super.extractItem(slot, amount, simulate);
            }
        };
        lyingSource.setStackInSlot(0, expected.copy());
        lyingSource.setStackInSlot(1, wrong.copy());
        ItemStackHandler target = new ItemStackHandler(2);
        TypeItemInfo info = new TypeItemInfo(expected.copy(), -1, new IntArrayList(new int[] { 0, 1 }), 8);

        assertFalse(CoverConveyor.moveInventoryItemsExact(lyingSource, target, info));
        assertTrue(target.getStackInSlot(0).isEmpty());
        assertEquals(4, lyingSource.getStackInSlot(0).getCount());
        assertEquals(4, lyingSource.getStackInSlot(1).getCount());
        assertEquals(2, lyingSource.getStackInSlot(1).getTagCompound().getInteger("v"));
    }
}
