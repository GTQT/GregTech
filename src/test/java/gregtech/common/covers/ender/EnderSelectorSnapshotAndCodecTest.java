package gregtech.common.covers.ender;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.modules.IModuleManager;
import gregtech.api.util.virtualregistry.EntryTypes;
import gregtech.api.util.virtualregistry.VirtualEnderRegistry;
import gregtech.api.util.virtualregistry.entries.VirtualTank;
import gregtech.common.covers.ender.EnderSelectorSyncHandler.PageSnapshot;
import gregtech.common.covers.ender.EnderSelectorSyncHandler.RowSnapshot;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EnderSelectorSnapshotAndCodecTest {

    private static IModuleManager prevModuleManager;
    private static Fluid water;

    @BeforeAll
    static void init() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        water = RecipeUnitTestFixtures.testFluid("gt_unit_es_water");
    }

    @AfterEach
    void tearDownSession() {
        VirtualEnderRegistry.endTestSession();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    @Test
    void pageSnapshotCodecRoundTripsEmptyItemAndFluidRows() {
        RowSnapshot empty = new RowSnapshot(1L, 0x00000001, "EFLink#00000001", "", 0, true,
                EnderSelectorSyncHandler.PREVIEW_EMPTY, ItemStack.EMPTY, 0, null);
        RowSnapshot item = new RowSnapshot(2L, 0x00000002, "EILink#00000002", "iron", 3, false,
                EnderSelectorSyncHandler.PREVIEW_ITEM, new ItemStack(Items.IRON_INGOT, 12), 2, null);
        RowSnapshot fluid = new RowSnapshot(3L, 0x00000003, "EFLink#00000003", "water", 1, true,
                EnderSelectorSyncHandler.PREVIEW_FLUID, ItemStack.EMPTY, 0, new FluidStack(water, 750));
        RowSnapshot nullFluid = new RowSnapshot(4L, 0x00000004, "EFLink#00000004", null, 0, false,
                EnderSelectorSyncHandler.PREVIEW_FLUID, ItemStack.EMPTY, 0, null);
        PageSnapshot src = new PageSnapshot(1, 3, 9, 0x00000002, true, false,
                Arrays.asList(empty, item, fluid, nullFluid));

        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            EnderSelectorSyncHandler.writePageSnapshot(buf, src);
            PageSnapshot decoded = EnderSelectorSyncHandler.readPageSnapshot(buf);
            assertTrue(src.sameAs(decoded));
            assertEquals(12, decoded.rows.get(1).previewItem.getCount());
            assertEquals(2, decoded.rows.get(1).occupiedSlots);
            assertEquals(750, decoded.rows.get(2).previewFluid.amount);
            assertNull(decoded.rows.get(3).description);
            assertNull(decoded.rows.get(3).previewFluid);
        } finally {
            buf.release();
        }
    }

    @Test
    void readPageSnapshotClampsNegativeCountsAndExcessRows() {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            buf.writeInt(0);
            buf.writeInt(0);
            buf.writeInt(-5);
            buf.writeInt(0x112233);
            buf.writeBoolean(false);
            buf.writeBoolean(true);
            buf.writeVarInt(10);
            for (int i = 0; i < 4; i++) {
                buf.writeLong(i);
                buf.writeInt(i);
                buf.writeString("n" + i);
                buf.writeString("d" + i);
                buf.writeInt(0);
                buf.writeBoolean(false);
                buf.writeByte(EnderSelectorSyncHandler.PREVIEW_EMPTY);
            }
            PageSnapshot decoded = EnderSelectorSyncHandler.readPageSnapshot(buf);
            assertEquals(1, decoded.totalPages);
            assertEquals(0, decoded.totalEntries);
            assertEquals(EnderSelectorSyncHandler.PAGE_SIZE, decoded.rows.size());
        } finally {
            buf.release();
        }
    }

    @Test
    void sameAsDetectsMetadataAndRowMutations() {
        RowSnapshot base = new RowSnapshot(1L, 0x10, "A", "d", 1, true,
                EnderSelectorSyncHandler.PREVIEW_EMPTY, ItemStack.EMPTY, 0, null);
        RowSnapshot diffRev = new RowSnapshot(1L, 0x10, "A", "d", 2, true,
                EnderSelectorSyncHandler.PREVIEW_EMPTY, ItemStack.EMPTY, 0, null);
        PageSnapshot p1 = new PageSnapshot(0, 1, 1, 0x10, true, false, Collections.singletonList(base));
        PageSnapshot p2 = new PageSnapshot(0, 1, 1, 0x10, true, false, Collections.singletonList(diffRev));
        PageSnapshot p3 = new PageSnapshot(1, 1, 1, 0x10, true, false, Collections.singletonList(base));

        assertFalse(p1.sameAs(null));
        assertFalse(p1.sameAs(p2));
        assertFalse(p1.sameAs(p3));
        assertFalse(p1.sameAs(PageSnapshot.empty()));
        assertTrue(base.sameAs(base));
    }

    @Test
    void computeServerPageSnapshotBuildsFluidPreviewAndFiltersByPrefix() {
        VirtualEnderRegistry.beginTestSession();
        VirtualTank filled = VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_FLUID, "EFLink#00000001");
        filled.fill(new FluidStack(water, 500), true);
        VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_FLUID, "EFLink#00000002");
        VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_FLUID, "OTHER#00000003");

        CoverableView host = mock(CoverableView.class);
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_es_fluid"),
                CoverEnderFluidLink::new, ItemStack.EMPTY);
        CoverEnderFluidLink cover = new CoverEnderFluidLink(def, host, EnumFacing.NORTH);
        when(host.isValid()).thenReturn(true);
        when(host.getCoverAtSide(EnumFacing.NORTH)).thenReturn(cover);

        EnderSelectorSyncHandler<VirtualTank> sh = new EnderSelectorSyncHandler<>(cover, EntryTypes.ENDER_FLUID, null);
        PageSnapshot snap = sh.computeServerPageSnapshot(0);
        assertEquals(2, snap.totalEntries);
        assertEquals(EnderSelectorSyncHandler.PREVIEW_FLUID, snap.rows.get(0).previewKind);
        assertNotNull(snap.rows.get(0).previewFluid);
        assertEquals(500, snap.rows.get(0).previewFluid.amount);
        assertEquals(EnderSelectorSyncHandler.PREVIEW_EMPTY, snap.rows.get(1).previewKind);
        assertNull(snap.rows.get(1).previewFluid);
    }
}
