package gregtech.common.covers.ender;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.util.virtualregistry.EntryTypes;
import gregtech.api.util.virtualregistry.VirtualEnderRegistry;
import gregtech.api.util.virtualregistry.VirtualEntry;
import gregtech.api.util.virtualregistry.entries.VirtualTank;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Cuboid6;
import codechicken.lib.vec.Matrix4;
import io.netty.buffer.Unpooled;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CoverAbstractEnderLinkMutantKillR4Test {

    private static final UUID OWNER = new UUID(11L, 22L);

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @AfterEach
    void tearDownSession() {
        VirtualEnderRegistry.endTestSession();
    }

    private static CoverAbstractEnderLink<VirtualTank> createLink(CoverableView host, List<VirtualTank> events) {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_abs_mk"),
                (d, v, s) -> null, ItemStack.EMPTY);
        CoverAbstractEnderLink<VirtualTank> link = new CoverAbstractEnderLink<VirtualTank>(
                def, host, EnumFacing.NORTH) {
            @Override protected EntryTypes<VirtualTank> getType() { return EntryTypes.ENDER_FLUID; }
            @Override protected String identifier() { return "EFLink#"; }
            @Override protected void onActiveEntryChanged(@Nullable VirtualTank entry) { events.add(entry); }
            @Override protected boolean isSameTeam(@NotNull UUID owner, @NotNull UUID other) { return false; }
            @Override public boolean canAttach(@NotNull CoverableView c, @NotNull EnumFacing s) { return true; }
            @Override public void update() {}
            @Override public void renderCover(@NotNull CCRenderState r, @NotNull Matrix4 t, IVertexOperation[] p,
                                              @NotNull Cuboid6 b, @NotNull BlockRenderLayer l) {}
        };
        when(host.isValid()).thenReturn(true);
        when(host.getCoverAtSide(EnumFacing.NORTH)).thenReturn(link);
        return link;
    }

    @Test
    void disabledColorPrivateChecksAndEntryColorSyncWorkExactly() {
        VirtualEnderRegistry.beginTestSession();
        CoverableView host = mock(CoverableView.class);
        when(host.getWorld()).thenReturn(new QueuedUnloadTestWorld(false));
        List<VirtualTank> events = new ArrayList<>();
        CoverAbstractEnderLink<VirtualTank> link = createLink(host, events);

        assertTrue(link.isDisabledColor());
        assertFalse(link.hasValidBindingConfig());
        assertFalse(link.isLinked());
        assertFalse(link.isPrivate());

        assertTrue(link.applyServerBindingChange(0x00001234, true, OWNER, true));
        assertTrue(link.isPrivate());
        assertTrue(link.hasValidBindingConfig());
        assertEquals(0x00001234, VirtualEnderRegistry.getEntry(OWNER, EntryTypes.ENDER_FLUID, "EFLink#00001234")
                .getColor());
        verify(host, times(1)).markDirty();
        verify(host, times(1)).writeCoverData(eq(link), eq(GregtechDataCodes.UPDATE_PRIVATE), any());

        assertTrue(link.applyServerBindingChange(0x00001234, true, OWNER, true));
        verify(host, times(1)).markDirty();
        verify(host, times(1)).writeCoverData(eq(link), eq(GregtechDataCodes.UPDATE_PRIVATE), any());
        assertTrue(link.applyServerBindingChange(0x00001234, false, OWNER, true));
        verify(host, times(2)).markDirty();
    }

    @Test
    void nbtPersistsAllFieldsAndResetsMissingFrequency() {
        CoverableView host = mock(CoverableView.class);
        List<VirtualTank> events = new ArrayList<>();
        CoverAbstractEnderLink<VirtualTank> link = createLink(host, events);
        link.setIoEnabled(true);
        link.setWorkingEnabled(false);
        link.color = 0x00004321;

        NBTTagCompound tag = new NBTTagCompound();
        link.writeToNBT(tag);
        assertTrue(tag.getBoolean("IOAllowed"));
        assertFalse(tag.getBoolean("WorkingAllowed"));
        assertFalse(tag.getBoolean("Private"));
        assertEquals(0x00004321, tag.getInteger("Frequency"));

        tag.removeTag("Frequency");
        events.clear();
        link.readFromNBT(tag);
        assertEquals(VirtualEntry.DEFAULT_COLOR_INT, link.getColor());
        assertEquals(1, events.size());
    }

    @Test
    void customDataUpdatesPrivateBindingAndSuperCoverNbt() {
        CoverableView host = mock(CoverableView.class);
        List<VirtualTank> events = new ArrayList<>();
        CoverAbstractEnderLink<VirtualTank> link = createLink(host, events);
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            buf.writeBoolean(false);
            buf.writeBoolean(true);
            buf.writeInt(0x0000ABCD);
            link.readCustomData(GregtechDataCodes.UPDATE_PRIVATE, buf);
            assertTrue(link.isPrivate());
            assertEquals(0x0000ABCD, link.getColor());

            buf.clear();
            NBTTagCompound nbt = new NBTTagCompound();
            nbt.setInteger("Frequency", 0x0000BEEF);
            buf.writeCompoundTag(nbt);
            link.readCustomData(GregtechDataCodes.UPDATE_COVER_NBT, buf);
            assertEquals(0x0000BEEF, link.getColor());
        } finally {
            buf.release();
        }
    }

    @Test
    void resolveServerEntryClearsActiveEntryWhenInvalidatedOrDetached() {
        VirtualEnderRegistry.beginTestSession();
        CoverableView host = mock(CoverableView.class);
        when(host.getWorld()).thenReturn(new QueuedUnloadTestWorld(false));
        List<VirtualTank> events = new ArrayList<>();
        CoverAbstractEnderLink<VirtualTank> link = createLink(host, events);
        link.applyServerBindingChange(0x00007777, false, null, true);
        events.clear();

        when(host.isValid()).thenReturn(false);
        assertFalse(link.applyServerBindingChange(0x00008888, false, null, true));
        assertNull(link.resolveServerEntry(false));
        assertFalse(events.isEmpty());
    }
}
