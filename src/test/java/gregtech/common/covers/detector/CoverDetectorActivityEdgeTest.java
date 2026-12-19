package gregtech.common.covers.detector;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IWorkable;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CoverDetectorActivityEdgeTest {

    private static Capability<IWorkable> prevWorkableCap;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void setUpCap() {
        prevWorkableCap = GregtechTileCapabilities.CAPABILITY_WORKABLE;
        GregtechTileCapabilities.CAPABILITY_WORKABLE = mock(Capability.class, CALLS_REAL_METHODS);
    }

    @AfterAll
    static void tearDownCap() {
        GregtechTileCapabilities.CAPABILITY_WORKABLE = prevWorkableCap;
    }

    @Test
    void activityDetectorsGuardOffIntervalNullAndInactiveWorkable() {
        CoverDefinition actDef = new CoverDefinition(
                new ResourceLocation("gregtech", "test_act_edge"), CoverDetectorActivity::new, ItemStack.EMPTY);
        CoverDefinition actAdvDef = new CoverDefinition(
                new ResourceLocation("gregtech", "test_act_adv_edge"), CoverDetectorActivityAdvanced::new,
                ItemStack.EMPTY);
        CoverableView view = mock(CoverableView.class);
        CoverDetectorActivity act = new CoverDetectorActivity(actDef, view, EnumFacing.NORTH);
        CoverDetectorActivityAdvanced adv = new CoverDetectorActivityAdvanced(actAdvDef, view, EnumFacing.NORTH);
        when(view.getOffsetTimer()).thenReturn(1L);
        act.update();
        adv.update();
        when(view.getOffsetTimer()).thenReturn(20L);
        act.update();
        adv.update();
        assertEquals(0, act.getRedstoneSignalOutput());
        assertEquals(0, adv.getRedstoneSignalOutput());

        IWorkable workable = mock(IWorkable.class);
        when(view.getCapability(GregtechTileCapabilities.CAPABILITY_WORKABLE, null)).thenReturn(workable);
        when(workable.isActive()).thenReturn(false);
        when(workable.isWorkingEnabled()).thenReturn(true);
        act.update();
        assertEquals(0, act.getRedstoneSignalOutput());
    }

    @Test
    void advancedItemDetectorWriteToNbtPersistsThresholdsAndLatched() {
        CoverDefinition advDef = new CoverDefinition(
                new ResourceLocation("gregtech", "test_item_adv_nbt"), CoverDetectorItemAdvanced::new,
                ItemStack.EMPTY);
        CoverableView view = mock(CoverableView.class);
        CoverDetectorItemAdvanced cover = new CoverDetectorItemAdvanced(advDef, view, EnumFacing.UP);
        cover.setMaxValue(120L);
        cover.setMinValue(15L);
        cover.setLatched(true);
        NBTTagCompound out = new NBTTagCompound();
        cover.writeToNBT(out);

        assertEquals(15L, out.getLong("min"));
        assertEquals(120L, out.getLong("max"));
        assertEquals(true, out.getBoolean("isLatched"));
        assertEquals(true, out.hasKey("filter"));
    }
}
