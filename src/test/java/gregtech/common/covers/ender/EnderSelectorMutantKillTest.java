package gregtech.common.covers.ender;

import gregtech.api.cover.CoverableView;
import gregtech.api.util.virtualregistry.EntryTypes;
import gregtech.api.util.virtualregistry.VirtualChest;
import gregtech.api.util.virtualregistry.VirtualEnderRegistry;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static gregtech.common.covers.ender.CoverEnderLinkLifecycleTest.newItemCover;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class EnderSelectorMutantKillTest {

    private static final UUID OWNER = new UUID(5L, 50L);
    private static final UUID OTHER = new UUID(6L, 60L);
    private static Capability<IItemHandler> prevItemCap;

    @BeforeAll
    static void setUpCap() {
        prevItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
    }

    @BeforeEach
    void beginSession() {
        VirtualEnderRegistry.beginTestSession();
    }

    @AfterEach
    void endSession() {
        VirtualEnderRegistry.endTestSession();
    }

    @AfterAll
    static void tearDownCap() {
        ItemHandlerTestSupport.restoreItemHandlerCapability(prevItemCap);
    }

    static EnderSelectorSyncHandler.PageSnapshot oneRowSnapshot(String name, String desc, boolean canEdit) {
        EnderSelectorSyncHandler.RowSnapshot row = new EnderSelectorSyncHandler.RowSnapshot(
                11L, 0x00000002, name, desc, 3, false,
                EnderSelectorSyncHandler.PREVIEW_EMPTY, ItemStack.EMPTY, 0, null);
        return new EnderSelectorSyncHandler.PageSnapshot(
                2, 4, 15, 0x00000001, canEdit, false, Collections.singletonList(row));
    }

    @Test
    void handleSelectDeleteAndEditEnforceGuardsAndEntryIdChecks() {
        VirtualChest empty = VirtualEnderRegistry.getOrCreateEntry(OWNER, EntryTypes.ENDER_ITEM, "EILink#00000002");
        VirtualChest nonEmpty = VirtualEnderRegistry.getOrCreateEntry(OWNER, EntryTypes.ENDER_ITEM, "EILink#00000003");
        nonEmpty.insertItem(0, new ItemStack(Items.APPLE, 1), false);
        CoverEnderItemLink cover = newItemCover(new AtomicLong(0L), null);
        cover.applyServerBindingChange(0x00000001, true, OWNER, false);

        EnderSelectorSyncHandler<VirtualChest> ownerSh =
                new EnderSelectorSyncHandler<>(cover, EntryTypes.ENDER_ITEM, OWNER);
        EnderSelectorSyncHandler<VirtualChest> otherSh =
                new EnderSelectorSyncHandler<>(cover, EntryTypes.ENDER_ITEM, OTHER);

        assertFalse(otherSh.handleSelect(empty.getEntryId(), 2, "EILink#00000002"));
        assertFalse(ownerSh.handleSelect(empty.getEntryId(), 2, "EILink#00000099"));
        assertEquals(VirtualEnderRegistry.EditStatus.DENIED,
                otherSh.handleEditDescription(empty.getEntryId(), "EILink#00000002", 0, "x").getStatus());
        assertEquals(1, ownerSh.handleDelete(nonEmpty.getEntryId(), "EILink#00000003"));
        assertEquals(1, ownerSh.handleDelete(empty.getEntryId() + 1L, "EILink#00000002"));
        assertEquals(0, ownerSh.handleDelete(empty.getEntryId(), "EILink#00000002"));
        assertNull(VirtualEnderRegistry.getEntry(OWNER, EntryTypes.ENDER_ITEM, "EILink#00000002"));

        CoverableView host = cover.getCoverableView();
        when(host.isValid()).thenReturn(false);
        assertFalse(ownerSh.handleSelect(nonEmpty.getEntryId(), 3, "EILink#00000003"));
        assertEquals(VirtualEnderRegistry.EditStatus.DENIED,
                ownerSh.handleEditDescription(nonEmpty.getEntryId(), "EILink#00000003", 0, "x").getStatus());
    }

    @Test
    void clientEditStateGettersBeginCancelAndTerminalResultsWork() {
        CoverEnderItemLink cover = newItemCover(new AtomicLong(0L), null);
        EnderSelectorSyncHandler<VirtualChest> sh =
                new EnderSelectorSyncHandler<>(cover, EntryTypes.ENDER_ITEM, OWNER);
        EnderSelectorSyncHandler.PageSnapshot empty = EnderSelectorSyncHandler.PageSnapshot.empty();
        assertNotNull(empty);
        assertEquals(0, empty.page);
        sh.applyClientPageSnapshot(oneRowSnapshot("EILink#00000002", "saved-desc", true));
        assertEquals(2, sh.getClientPage());
        assertTrue(sh.isClientCanEdit());

        sh.beginEdit(0);
        sh.applyClientEditResult(VirtualEnderRegistry.EditStatus.NOT_FOUND, 11L, 0, "");
        assertFalse(sh.isEditing());
        assertEquals("", sh.getDraftValue().getStringValue());
        sh.beginEdit(0);
        assertEquals("saved-desc", sh.getDraftValue().getStringValue());
        assertNull(sh.getStatusLangKey());
        assertFalse(sh.isStatusError());
        sh.applyClientEditResult(VirtualEnderRegistry.EditStatus.DENIED, 11L, 0, "");
        assertFalse(sh.isEditing());
        assertEquals("", sh.getDraftValue().getStringValue());
        sh.applyClientPageSnapshot(oneRowSnapshot("EILink#00000002", "d", false));
        assertFalse(sh.isClientCanEdit());
    }
}
