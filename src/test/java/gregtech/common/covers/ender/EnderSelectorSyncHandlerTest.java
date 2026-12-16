package gregtech.common.covers.ender;

import gregtech.api.util.virtualregistry.EntryTypes;
import gregtech.api.util.virtualregistry.VirtualChest;
import gregtech.api.util.virtualregistry.VirtualEnderRegistry;
import gregtech.api.util.virtualregistry.VirtualEntry;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static gregtech.common.covers.ender.CoverEnderLinkLifecycleTest.newItemCover;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class EnderSelectorSyncHandlerTest {

    private static final UUID OWNER = new UUID(1L, 100L);
    private static final UUID OTHER = new UUID(2L, 200L);
    private static Capability<IItemHandler> prevItemCap;

    @BeforeAll
    static void setUpCap() {
        prevItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
    }

    @BeforeEach
    void setUpSession() {
        VirtualEnderRegistry.beginTestSession();
    }

    @AfterEach
    void tearDownSession() {
        VirtualEnderRegistry.endTestSession();
    }

    @AfterAll
    static void tearDownCap() {
        ItemHandlerTestSupport.restoreItemHandlerCapability(prevItemCap);
    }

    @Test
    void sortsChannelsPaginatesClampsOnDeleteAndReportsItemPreview() {
        for (int i = 5; i >= 1; i--) {
            VirtualChest c = VirtualEnderRegistry.getOrCreateEntry(OWNER, EntryTypes.ENDER_ITEM,
                    "EILink#" + VirtualEntry.formatColor(i));
            c.setDescription("ch-" + i);
        }
        VirtualChest c2 = VirtualEnderRegistry.getEntry(OWNER, EntryTypes.ENDER_ITEM, "EILink#00000002");
        assertNotNull(c2);
        c2.insertItem(3, new ItemStack(Items.DIAMOND, 5), false);

        CoverEnderItemLink cover = newItemCover(new AtomicLong(0L), null);
        cover.applyServerBindingChange(0x00000001, true, OWNER, false);

        EnderSelectorSyncHandler<VirtualChest> ownerSh = new EnderSelectorSyncHandler<>(cover, EntryTypes.ENDER_ITEM, OWNER);
        var p0 = ownerSh.computeServerPageSnapshot(0);
        assertEquals(2, p0.totalPages);
        assertEquals(4, p0.rows.size());
        assertEquals("EILink#00000001", p0.rows.get(0).name);
        assertFalse(p0.rows.get(0).canDelete);
        assertFalse(p0.rows.get(1).canDelete);
        assertEquals(1, p0.rows.get(1).occupiedSlots);
        assertEquals(5, p0.rows.get(1).previewItem.getCount());
        assertTrue(p0.rows.get(2).canDelete);

        var p1 = ownerSh.computeServerPageSnapshot(1);
        assertEquals(1, p1.rows.size());
        assertEquals(0, ownerSh.handleDelete(p1.rows.get(0).entryId, p1.rows.get(0).name));
        assertEquals(0, ownerSh.computeServerPageSnapshot(1).page);
    }

    @Test
    void conflictKeepsClientDraftIntactAndUpdatesBaseRevision() {
        VirtualEnderRegistry.getOrCreateEntry(OWNER, EntryTypes.ENDER_ITEM, "EILink#00000001")
                .setDescription("initial");
        CoverEnderItemLink cover = newItemCover(new AtomicLong(0L), null);
        cover.applyServerBindingChange(0x00000001, true, OWNER, false);

        EnderSelectorSyncHandler<VirtualChest> sh = new EnderSelectorSyncHandler<>(cover, EntryTypes.ENDER_ITEM, OWNER);
        var p0 = sh.computeServerPageSnapshot(0);
        sh.applyClientPageSnapshot(p0);
        sh.beginEdit(0);
        sh.getDraftValue().setStringValue("my-draft");

        sh.applyClientEditResult(VirtualEnderRegistry.EditStatus.CONFLICT,
                p0.rows.get(0).entryId, 2, "other-player-edit");

        assertTrue(sh.isEditing());
        assertEquals("my-draft", sh.getDraftValue().getStringValue());
        assertEquals(2, sh.getEditingBaseRevision());
        assertEquals("cover.generic.ender.edit_conflict", sh.getStatusLangKey());
        assertEquals("other-player-edit", sh.getStatusArg());
    }

    @Test
    void privateCoverDeniesUnauthorizedViewerRowsAndMutations() {
        VirtualChest c = VirtualEnderRegistry.getOrCreateEntry(OWNER, EntryTypes.ENDER_ITEM, "EILink#00000001");
        CoverEnderItemLink cover = newItemCover(new AtomicLong(0L), null);
        cover.applyServerBindingChange(0x00000001, true, OWNER, false);

        EnderSelectorSyncHandler<VirtualChest> otherSh = new EnderSelectorSyncHandler<>(cover, EntryTypes.ENDER_ITEM, OTHER);
        var denied = otherSh.computeServerPageSnapshot(0);
        assertFalse(denied.canEdit);
        assertTrue(denied.rows.isEmpty());
        assertFalse(otherSh.handleSelect(c.getEntryId(), 0x00000001, "EILink#00000001"));
        assertEquals(2, otherSh.handleDelete(c.getEntryId(), "EILink#00000001"));
        assertEquals(VirtualEnderRegistry.EditStatus.DENIED,
                otherSh.handleEditDescription(c.getEntryId(), "EILink#00000001", 0, "hack").getStatus());
    }

    @Test
    void staleSelectionRejectsDeletedChannelAndChangedPrivacyScopeWithoutRecreating() {
        VirtualChest pub = VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000010");
        long pubId = pub.getEntryId();
        CoverEnderItemLink cover = newItemCover(new AtomicLong(0L), null);
        EnderSelectorSyncHandler<VirtualChest> sh = new EnderSelectorSyncHandler<>(cover, EntryTypes.ENDER_ITEM, OWNER);

        assertTrue(VirtualEnderRegistry.tryDeleteEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000010", e -> true));
        assertFalse(sh.handleSelect(pubId, 0x00000010, "EILink#00000010"));
        assertNull(VirtualEnderRegistry.getEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000010"));

        VirtualChest pub2 = VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000020");
        cover.applyServerBindingChange(0xFFFFFFFF, true, OWNER, false);
        assertFalse(sh.handleSelect(pub2.getEntryId(), 0x00000020, "EILink#00000020"));
        assertNull(VirtualEnderRegistry.getEntry(OWNER, EntryTypes.ENDER_ITEM, "EILink#00000020"));

        cover.applyServerBindingChange(0x00000021, false, OWNER, true);
        assertTrue(VirtualEnderRegistry.tryDeleteEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000021", e -> true));
        cover.onUiColorChanged("00000021", OWNER, false);
        assertNull(VirtualEnderRegistry.getEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000021"));
    }

    @Test
    void detachedCoverRejectsOldWindowAndFilterSlotAndCorruptedBlocksTransfer(@TempDir Path dir) throws IOException {
        VirtualChest c = VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000030");
        CoverEnderItemLink coverA = newItemCover(new AtomicLong(0L), null);
        CoverEnderItemLink replacement = newItemCover(new AtomicLong(0L), null);
        EnderSelectorSyncHandler<VirtualChest> sh = new EnderSelectorSyncHandler<>(coverA, EntryTypes.ENDER_ITEM, OWNER);
        ModularSlot filterSlot = coverA.getItemFilterContainer().createFilterSlot(
                () -> coverA.isAttachedToHost() && coverA.canAccess(OWNER));
        when(coverA.getCoverableView().getCoverAtSide(EnumFacing.NORTH)).thenReturn(replacement);
        assertFalse(coverA.applyServerBindingChange(0x00000030, false, OWNER, true));
        assertFalse(sh.handleSelect(c.getEntryId(), 0x00000030, "EILink#00000030"));
        assertEquals(2, sh.handleDelete(c.getEntryId(), "EILink#00000030"));
        assertEquals(VirtualEnderRegistry.EditStatus.DENIED,
                sh.handleEditDescription(c.getEntryId(), "EILink#00000030", 0, "stale").getStatus());
        assertFalse(filterSlot.isItemValid(new ItemStack(Items.PAPER)));
        assertFalse(filterSlot.canTakeStack(null));
        assertFalse(filterSlot.canDragIntoSlot());

        Files.write(dir.resolve("gregtech.virtual_entry_data.dat"), new byte[] { 1, 2, 3 });
        VirtualEnderRegistry.endTestSession();
        VirtualEnderRegistry.beginTestSession(dir);
        ItemStackHandler hostInv = new ItemStackHandler(1);
        hostInv.setStackInSlot(0, new ItemStack(Items.DIAMOND, 16));
        CoverEnderItemLink faultCover = newItemCover(new AtomicLong(20L), hostInv);
        faultCover.setIoEnabled(true);
        faultCover.updateColor("00000040");
        faultCover.update();
        assertFalse(faultCover.isLinked());
        assertEquals(16, hostInv.getStackInSlot(0).getCount());
    }
}
