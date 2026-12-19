package gregtech.common.covers;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.common.covers.CoverPump.BucketMode;
import gregtech.common.covers.CoverPump.PumpMode;
import gregtech.testutil.RecipeUnitTestFixtures;
import gregtech.api.modules.IModuleManager;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CoverPumpRateAndSyncTest {

    private static IModuleManager prevModuleManager;
    private static Capability<IFluidHandler> prevFluidCap;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void init() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        prevFluidCap = CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY;
        if (CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY == null) {
            CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = mock(Capability.class, CALLS_REAL_METHODS);
        }
    }

    @AfterAll
    static void restore() {
        CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = prevFluidCap;
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    private static CoverPump createPump(CoverableView view, int maxRate) {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_pump_rate"),
                (d, v, s) -> null, ItemStack.EMPTY);
        return new CoverPump(def, view, EnumFacing.NORTH, 1, maxRate);
    }

    @Test
    void bucketModeAlignsAndAdjustsWithoutDoubleMultiplyOrOverflow() {
        CoverableView view = mock(CoverableView.class);
        CoverPump pump = createPump(view, 5_000_000);
        pump.setTransferRate(2_148_500);

        pump.setBucketMode(BucketMode.BUCKET);
        assertEquals(2148, pump.getTransferRate());
        pump.adjustTransferRate(2);
        assertEquals(2150, pump.getTransferRate());
        pump.setTransferRate(Integer.MAX_VALUE);
        assertEquals(5000, pump.getTransferRate());

        pump.setBucketMode(BucketMode.MILLI_BUCKET);
        pump.setTransferRate(500);
        pump.setBucketMode(BucketMode.BUCKET);
        assertEquals(1, pump.transferRate);
        verify(view, atLeastOnce()).markDirty();
    }

    @Test
    void stringTransferRateUsesLongParsingAndBucketConversion() {
        CoverPump pump = createPump(mock(CoverableView.class), 10_000);
        pump.getFluidFilterContainer().setMaxTransferSize(Integer.MAX_VALUE);

        pump.setStringTransferRate("750");
        assertEquals("750", pump.getStringTransferRate());
        pump.setBucketMode(BucketMode.BUCKET);
        pump.setStringTransferRate("2147483");
        assertEquals("2147483", pump.getStringTransferRate());
        assertEquals(2_147_483_000, pump.getFluidFilterContainer().getTransferSize());
        pump.setStringTransferRate("2147484");
        assertEquals(Integer.MAX_VALUE, pump.getFluidFilterContainer().getTransferSize());
        assertThrows(NumberFormatException.class, () -> pump.setStringTransferRate("bad"));
    }

    @Test
    void metadataAndCanAttachCheckProvidedSide() {
        CoverableView view = mock(CoverableView.class);
        when(view.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, EnumFacing.SOUTH)).thenReturn(true);
        CoverPump pump = createPump(view, 1280);

        assertFalse(pump.canAttach(view, EnumFacing.NORTH));
        assertTrue(pump.canAttach(view, EnumFacing.SOUTH));
        assertTrue(pump.canInteractWithOutputSide());
        assertEquals(1, pump.getMaxTransferRate());
        assertEquals(5, pump.getUpdateTime());
        assertTrue(pump.createThroughputRow());
        assertTrue(pump.createUpdateTimeRow());
        assertTrue(pump.createFilterRow());
        assertTrue(pump.createManualIOModeRow());
        assertTrue(pump.createPumpModeRow());
    }

    @Test
    void nbtRoundTripPreservesAllPumpFields() {
        CoverableView view = mock(CoverableView.class);
        CoverPump src = createPump(view, 10_000);
        src.setTransferRate(3450);
        src.setPumpMode(PumpMode.IMPORT);
        src.setBucketMode(BucketMode.BUCKET);
        src.setManualImportExportMode(ManualImportExportMode.FILTERED);
        src.setWorkingEnabled(false);

        NBTTagCompound tag = new NBTTagCompound();
        src.writeToNBT(tag);
        CoverPump nbtDst = createPump(view, 10_000);
        nbtDst.readFromNBT(tag);
        assertEquals(3, nbtDst.getTransferRate());
        assertEquals(PumpMode.IMPORT, nbtDst.getPumpMode());
        assertEquals(BucketMode.BUCKET, nbtDst.getBucketMode());
        assertEquals(ManualImportExportMode.FILTERED, nbtDst.getManualImportExportMode());
        assertFalse(nbtDst.isWorkingEnabled());
    }

    @Test
    void initialSyncAndCustomDataUpdatePumpModeAndScheduleRender() {
        CoverableView view = mock(CoverableView.class);
        CoverPump src = createPump(view, 10_000);
        src.setPumpMode(PumpMode.IMPORT);
        CoverPump syncDst = createPump(view, 10_000);
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            src.writeInitialSyncData(buf);
            syncDst.readInitialSyncData(buf);
            assertEquals(PumpMode.IMPORT, syncDst.getPumpMode());
            buf.clear();
            buf.writeEnumValue(PumpMode.EXPORT);
            syncDst.readCustomData(GregtechDataCodes.UPDATE_COVER_MODE, buf);
            assertEquals(PumpMode.EXPORT, syncDst.getPumpMode());
            verify(view, atLeastOnce()).scheduleRenderUpdate();
        } finally {
            buf.release();
        }
    }

    @Test
    void pumpEnumsExposeExpectedLocalizationAndImportFlags() {
        assertTrue(PumpMode.IMPORT.isImport());
        assertFalse(PumpMode.EXPORT.isImport());
        assertEquals("cover.pump.mode.import", PumpMode.IMPORT.getName());
        assertEquals("cover.bucket.mode.bucket", BucketMode.BUCKET.getName());
    }
}
