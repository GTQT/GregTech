package gregtech.common.covers.ender;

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
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Cuboid6;
import codechicken.lib.vec.Matrix4;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CoverAbstractEnderLinkStateTest {

    private static final UUID OWNER = new UUID(10L, 20L);
    private static final UUID TEAM = new UUID(10L, 30L);
    private static final UUID STRANGER = new UUID(99L, 99L);

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @AfterEach
    void tearDownSession() {
        VirtualEnderRegistry.endTestSession();
    }

    private static CoverAbstractEnderLink<VirtualTank> createLink(CoverableView host, boolean sameTeam) {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_abs_ender"),
                (d, v, s) -> null, ItemStack.EMPTY);
        CoverAbstractEnderLink<VirtualTank> link = new CoverAbstractEnderLink<VirtualTank>(
                def, host, EnumFacing.NORTH) {
            @Override protected EntryTypes<VirtualTank> getType() { return EntryTypes.ENDER_FLUID; }
            @Override protected String identifier() { return "EFLink#"; }
            @Override protected void onActiveEntryChanged(@Nullable VirtualTank entry) {}
            @Override protected boolean isSameTeam(@NotNull UUID owner, @NotNull UUID other) { return sameTeam; }
            @Override public boolean canAttach(@NotNull CoverableView coverable, @NotNull EnumFacing side) { return true; }
            @Override public void update() {}
            @Override public void renderCover(@NotNull CCRenderState r, @NotNull Matrix4 t, IVertexOperation[] p,
                                              @NotNull Cuboid6 b, @NotNull BlockRenderLayer l) {}
        };
        when(host.isValid()).thenReturn(true);
        when(host.getCoverAtSide(EnumFacing.NORTH)).thenReturn(link);
        return link;
    }

    @Test
    void workingAndIoSettersAreIdempotentAndMarkDirtyOnlyOnChange() {
        CoverableView host = mock(CoverableView.class);
        CoverAbstractEnderLink<VirtualTank> link = createLink(host, false);

        link.setWorkingEnabled(true);
        link.setIoEnabled(false);
        verify(host, times(0)).markDirty();

        link.setWorkingEnabled(false);
        link.setIoEnabled(true);
        link.setWorkingEnabled(false);
        link.setIoEnabled(true);
        verify(host, times(2)).markDirty();
    }

    @Test
    void updateColorAndUiColorRespectHexValidationSessionAndClientRules() {
        CoverableView host = mock(CoverableView.class);
        when(host.getWorld()).thenReturn(new QueuedUnloadTestWorld(true));
        CoverAbstractEnderLink<VirtualTank> link = createLink(host, false);

        link.updateColor("ZZZZZZ");
        assertEquals(VirtualEntry.DEFAULT_COLOR, link.getColorStr());
        link.updateColor("0000A1B2");
        assertEquals("0000A1B2", link.getColorStr());
        assertEquals("EFLink#0000A1B2", link.createName());
        assertFalse(link.isDisabledColor());
        assertTrue(link.isLinked());

        VirtualEnderRegistry.beginTestSession();
        when(host.getWorld()).thenReturn(new QueuedUnloadTestWorld(false));
        link.onUiColorChanged("0000B3C4", OWNER, false);
        assertEquals("0000B3C4", link.getColorStr());
        assertEquals("EFLink#0000B3C4", link.createName());
        link.onUiColorChanged("invalid", OWNER, false);
        assertEquals("0000B3C4", link.getColorStr());
    }

    @Test
    void canAccessAndNbtFallbackHandleMalformedUuidOwnerAndTeammate() {
        CoverableView host = mock(CoverableView.class);
        CoverAbstractEnderLink<VirtualTank> teamLink = createLink(host, true);
        assertTrue(teamLink.canAccess(STRANGER));

        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean("Private", true);
        tag.setString("PlacedUUID", "not-a-uuid");
        teamLink.readFromNBT(tag);
        assertNull(teamLink.getPlayerUUID());
        assertTrue(teamLink.isWorkingEnabled());
        assertFalse(teamLink.canAccess(STRANGER));

        tag.setString("PlacedUUID", OWNER.toString());
        tag.setBoolean("WorkingAllowed", false);
        tag.setInteger("Frequency", 0x00000055);
        teamLink.readFromNBT(tag);
        assertFalse(teamLink.isWorkingEnabled());
        assertTrue(teamLink.canAccess(OWNER));
        assertTrue(teamLink.canAccess(TEAM));
        assertFalse(teamLink.canAccess(null));

        CoverAbstractEnderLink<VirtualTank> soloLink = createLink(host, false);
        soloLink.readFromNBT(tag);
        assertFalse(soloLink.canAccess(STRANGER));
    }

    @Test
    void attachedCheckRejectsInvalidHostAndMismatchedCover() {
        CoverableView host = mock(CoverableView.class);
        CoverAbstractEnderLink<VirtualTank> link = createLink(host, false);
        assertTrue(link.isAttachedToHost());

        when(host.getCoverAtSide(EnumFacing.NORTH)).thenReturn(null);
        assertFalse(link.isAttachedToHost());
        when(host.isValid()).thenReturn(false);
        assertFalse(link.isAttachedToHost());
    }
}
