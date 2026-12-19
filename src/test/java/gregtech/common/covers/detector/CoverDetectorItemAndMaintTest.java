package gregtech.common.covers.detector;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.metatileentity.multiblock.IMaintenance;
import gregtech.common.ConfigHolder;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

import io.netty.buffer.Unpooled;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

@ExtendWith(HeadlessMteTestExtension.class)
class CoverDetectorItemAndMaintTest {

    private static final CoverDefinition ITEM_DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_det_item_2"), CoverDetectorItem::new, ItemStack.EMPTY);
    private static final CoverDefinition ITEM_ADV_DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_det_item_adv_2"), CoverDetectorItemAdvanced::new, ItemStack.EMPTY);
    private static final CoverDefinition MAINT_DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_det_maint"), CoverDetectorMaintenance::new, ItemStack.EMPTY);
    private static Capability<IItemHandler> prevItemCap;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void setUpCap() {
        prevItemCap = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = mock(Capability.class, CALLS_REAL_METHODS);
    }

    @AfterAll
    static void tearDownCap() {
        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = prevItemCap;
    }

    @Test
    void itemDetectorHandlesZeroSlotsAndUnevenSlotLimits() {
        CoverableView view = mock(CoverableView.class);
        IItemHandler handler = mock(IItemHandler.class);
        when(view.getOffsetTimer()).thenReturn(20L);
        when(view.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null)).thenReturn(true);
        when(view.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null)).thenReturn(handler);
        CoverDetectorItem cover = new CoverDetectorItem(ITEM_DEF, view, EnumFacing.NORTH);
        assertTrue(cover.canAttach(view, EnumFacing.NORTH));

        when(handler.getSlots()).thenReturn(0);
        cover.setRedstoneSignalOutput(4);
        cover.update();
        assertEquals(4, cover.getRedstoneSignalOutput());

        when(handler.getSlots()).thenReturn(2);
        when(handler.getSlotLimit(0)).thenReturn(64);
        when(handler.getSlotLimit(1)).thenReturn(16);
        when(handler.getStackInSlot(0)).thenReturn(new ItemStack(Items.IRON_INGOT, 40));
        when(handler.getStackInSlot(1)).thenReturn(ItemStack.EMPTY);
        cover.update();
        assertEquals(7, cover.getRedstoneSignalOutput());
    }

    @Test
    void advancedItemDetectorRestoresLatchedSignalAndDropsFilterOnRemoval() {
        CoverableView view = mock(CoverableView.class);
        IItemHandler handler = mock(IItemHandler.class);
        when(view.getOffsetTimer()).thenReturn(20L);
        when(view.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null)).thenReturn(handler);
        AtomicReference<IItemHandlerModifiable> dropped = new AtomicReference<>();
        CoverDetectorItemAdvanced cover = new CoverDetectorItemAdvanced(ITEM_ADV_DEF, view, EnumFacing.UP) {
            @Override
            protected void dropInventoryContents(@NotNull IItemHandlerModifiable inventory) {
                dropped.set(inventory);
            }
        };
        NBTTagCompound tag = new NBTTagCompound();
        tag.setLong("min", 10L);
        tag.setLong("max", 30L);
        tag.setBoolean("isLatched", true);
        tag.setInteger("RedstoneSignal", 15);
        cover.readFromNBT(tag);
        when(handler.getSlots()).thenReturn(1);
        when(handler.getStackInSlot(0)).thenReturn(new ItemStack(Items.IRON_INGOT, 20));
        cover.update();
        assertEquals(15, cover.getRedstoneSignalOutput());

        cover.onRemoval();
        assertSame(cover.itemFilter, dropped.get());
    }

    @Test
    void advancedItemDetectorReadsLegacyIntNbtAndSyncs() {
        CoverableView view = mock(CoverableView.class);
        CoverDetectorItemAdvanced cover = new CoverDetectorItemAdvanced(ITEM_ADV_DEF, view, EnumFacing.EAST);
        NBTTagCompound intTag = new NBTTagCompound();
        intTag.setInteger("min", 5);
        intTag.setInteger("max", 50);
        intTag.setBoolean("isLatched", true);
        cover.readFromNBT(intTag);
        assertEquals(5L, cover.getMinValue());
        assertEquals(50L, cover.getMaxValue());
        assertTrue(cover.isLatched());

        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        cover.writeInitialSyncData(buf);
        CoverDetectorItemAdvanced synced = new CoverDetectorItemAdvanced(ITEM_ADV_DEF, view, EnumFacing.EAST);
        synced.readInitialSyncData(buf);
        assertEquals(5L, synced.getMinValue());
        assertEquals(50L, synced.getMaxValue());
        assertTrue(synced.isLatched());
        synced.setMinValue(100L);
        assertEquals(49L, synced.getMinValue());
        synced.setMaxValue(10L);
        assertEquals(50L, synced.getMaxValue());
        synced.setLatched(false);
        assertFalse(synced.isLatched());
    }

    @Test
    void maintenanceDetectorChecksConfigAndClearsNonFifteenSignal() {
        boolean prev = ConfigHolder.machines.enableMaintenance;
        try {
            CoverableView view = mock(CoverableView.class, withSettings().extraInterfaces(IMaintenance.class));
            IMaintenance maint = (IMaintenance) view;
            when(view.getOffsetTimer()).thenReturn(20L);
            when(maint.hasMaintenanceMechanics()).thenReturn(true);
            CoverDetectorMaintenance cover = new CoverDetectorMaintenance(MAINT_DEF, view, EnumFacing.WEST);

            ConfigHolder.machines.enableMaintenance = false;
            assertFalse(cover.canAttach(view, EnumFacing.WEST));
            ConfigHolder.machines.enableMaintenance = true;
            assertTrue(cover.canAttach(view, EnumFacing.WEST));
            when(maint.hasMaintenanceProblems()).thenReturn(false);
            cover.setRedstoneSignalOutput(7);
            cover.update();
            assertEquals(0, cover.getRedstoneSignalOutput());
            when(maint.hasMaintenanceProblems()).thenReturn(true);
            cover.update();
            assertEquals(15, cover.getRedstoneSignalOutput());
            cover.setInverted(true);
            cover.update();
            assertEquals(0, cover.getRedstoneSignalOutput());
            when(view.getOffsetTimer()).thenReturn(3L);
            cover.update();
        } finally {
            ConfigHolder.machines.enableMaintenance = prev;
        }
    }

    @Test
    void itemAndMaintenanceDetectorsGuardOffIntervalAndMissingCapability() {
        CoverableView view = mock(CoverableView.class);
        CoverDetectorItem item = new CoverDetectorItem(ITEM_DEF, view, EnumFacing.NORTH);
        assertFalse(item.canAttach(view, EnumFacing.NORTH));
        when(view.getOffsetTimer()).thenReturn(1L);
        item.setRedstoneSignalOutput(6);
        item.update();
        assertEquals(6, item.getRedstoneSignalOutput());
        boolean prev = ConfigHolder.machines.enableMaintenance;
        try {
            ConfigHolder.machines.enableMaintenance = true;
            CoverableView noMech = mock(CoverableView.class, withSettings().extraInterfaces(IMaintenance.class));
            assertFalse(new CoverDetectorMaintenance(MAINT_DEF, noMech, EnumFacing.NORTH)
                    .canAttach(noMech, EnumFacing.NORTH));
            assertFalse(new CoverDetectorMaintenance(MAINT_DEF, view, EnumFacing.NORTH)
                    .canAttach(view, EnumFacing.NORTH));
        } finally {
            ConfigHolder.machines.enableMaintenance = prev;
        }
    }
}
