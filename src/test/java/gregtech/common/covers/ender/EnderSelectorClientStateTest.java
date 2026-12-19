package gregtech.common.covers.ender;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.util.virtualregistry.EntryTypes;
import gregtech.api.util.virtualregistry.VirtualEnderRegistry;
import gregtech.api.util.virtualregistry.VirtualEnderRegistry.EditStatus;
import gregtech.api.util.virtualregistry.VirtualEntry;
import gregtech.api.util.virtualregistry.entries.VirtualTank;
import gregtech.common.covers.ender.EnderSelectorSyncHandler.PageSnapshot;
import gregtech.common.covers.ender.EnderSelectorSyncHandler.RowSnapshot;

import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EnderSelectorClientStateTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @AfterEach
    void tearDownSession() {
        VirtualEnderRegistry.endTestSession();
    }

    private static EnderSelectorSyncHandler<VirtualTank> createHandler(CoverEnderFluidLink cover) {
        return new EnderSelectorSyncHandler<>(cover, EntryTypes.ENDER_FLUID, null);
    }

    private static CoverEnderFluidLink createCover() {
        CoverableView host = mock(CoverableView.class);
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_es_client"),
                CoverEnderFluidLink::new, ItemStack.EMPTY);
        CoverEnderFluidLink cover = new CoverEnderFluidLink(def, host, EnumFacing.NORTH);
        when(host.isValid()).thenReturn(true);
        when(host.getCoverAtSide(EnumFacing.NORTH)).thenReturn(cover);
        return cover;
    }

    private static PageSnapshot editableSnapshot(long entryId, int color, boolean canEdit, boolean corrupted) {
        RowSnapshot row = new RowSnapshot(entryId, color, "EFLink#00000001", "init", 2, true,
                EnderSelectorSyncHandler.PREVIEW_EMPTY, ItemStack.EMPTY, 0, null);
        return new PageSnapshot(0, 2, 5, color, canEdit, corrupted, Collections.singletonList(row));
    }

    @Test
    void applyClientPageSnapshotCancelsEditWhenReadOnlyAndFlagsCorruption() {
        EnderSelectorSyncHandler<VirtualTank> sh = createHandler(createCover());
        sh.applyClientPageSnapshot(editableSnapshot(10L, 0x00000001, true, false));
        assertEquals(0, sh.getClientPage());
        assertEquals(2, sh.getClientTotalPages());
        assertTrue(sh.isClientCanEdit());
        assertFalse(sh.isClientCorrupted());
        assertTrue(sh.hasRow(0));
        assertFalse(sh.hasRow(-1));
        assertFalse(sh.hasRow(1));
        assertNull(sh.getRow(1));
        assertTrue(sh.canDeleteRow(0));
        assertFalse(sh.canDeleteRow(1));

        sh.beginEdit(0);
        assertTrue(sh.isEditing());
        assertEquals(0x00000001, sh.getEditingColor());
        sh.applyClientPageSnapshot(editableSnapshot(10L, 0x00000001, false, true));
        assertFalse(sh.isEditing());
        assertTrue(sh.isClientCorrupted());
        assertTrue(sh.isStatusError());
        assertEquals("cover.generic.ender.corrupted_warning", sh.getStatusLangKey());
    }

    @Test
    void applyClientEditResultHandlesAllStatusesAndIgnoresMismatchedEntryId() {
        EnderSelectorSyncHandler<VirtualTank> sh = createHandler(createCover());
        sh.applyClientPageSnapshot(editableSnapshot(10L, 0x00000001, true, false));
        sh.beginEdit(0);
        sh.applyClientEditResult(EditStatus.DENIED, 999L, 3, "ignored");
        assertTrue(sh.isEditing());
        sh.applyClientEditResult(EditStatus.INVALID, 10L, 2, "bad");
        assertEquals("cover.generic.ender.edit_invalid", sh.getStatusLangKey());
        sh.applyClientEditResult(EditStatus.UPDATED, 10L, 3, "ok");
        assertFalse(sh.isEditing());
        assertNull(sh.getStatusLangKey());
        sh.beginEdit(0);
        sh.applyClientEditResult(EditStatus.NOT_FOUND, 10L, 0, "");
        assertEquals("cover.generic.ender.edit_not_found", sh.getStatusLangKey());
        sh.beginEdit(0);
        sh.applyClientEditResult(EditStatus.DENIED, 10L, 0, "");
        assertEquals("cover.generic.ender.edit_denied", sh.getStatusLangKey());
        sh.beginEdit(0);
        sh.applyClientEditResult(EditStatus.UNCHANGED, 10L, 2, "init");
        assertFalse(sh.isEditing());
        assertEquals(VirtualEntry.DEFAULT_COLOR_INT, sh.getEditingColor());
    }

    @Test
    void handleDeleteAndEditRejectWrongPrefixActiveChannelAndMissingEntries() {
        VirtualEnderRegistry.beginTestSession();
        CoverEnderFluidLink cover = createCover();
        cover.applyServerBindingChange(0x00000001, false, null, true);
        VirtualTank active = VirtualEnderRegistry.getEntry(null, EntryTypes.ENDER_FLUID, "EFLink#00000001");
        VirtualTank otherPrefix = VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_FLUID, "OTHER#00000002");

        EnderSelectorSyncHandler<VirtualTank> sh = createHandler(cover);
        assertEquals(1, sh.handleDelete(active.getEntryId(), "EFLink#00000001"));
        assertEquals(1, sh.handleDelete(otherPrefix.getEntryId(), "OTHER#00000002"));
        assertEquals(1, sh.handleDelete(999L, null));
        assertEquals(EditStatus.DENIED, sh.handleEditDescription(otherPrefix.getEntryId(), "OTHER#00000002", 0, "x")
                .getStatus());
        assertEquals(EditStatus.DENIED, sh.handleEditDescription(active.getEntryId(), null, 0, "x").getStatus());
    }
}
