package gregtech.common.covers.detector;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IWorkable;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.util.world.DummySaveHandler;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.common.capabilities.Capability;

import codechicken.lib.raytracer.CuboidRayTraceResult;
import codechicken.lib.raytracer.IndexedCuboid6;
import codechicken.lib.vec.Cuboid6;
import codechicken.lib.vec.Vector3;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class CoverDetectorBaseAndActivityTest {

    private static final CoverDefinition ACT_DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_det_act"), CoverDetectorActivity::new, ItemStack.EMPTY);
    private static final CoverDefinition ACT_ADV_DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_det_act_adv"), CoverDetectorActivityAdvanced::new, ItemStack.EMPTY);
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
    void screwdriverClickTogglesInvertedBeforeSendingStatusMessage() {
        World world = minimalWorld(false);
        CoverableView view = mock(CoverableView.class);
        when(view.getWorld()).thenReturn(world);
        CoverDetectorActivity cover = new CoverDetectorActivity(ACT_DEF, view, EnumFacing.NORTH);
        List<String> keys = new ArrayList<>();
        EntityPlayer player = new EntityPlayer(world, new GameProfile(UUID.randomUUID(), "t")) {
            @Override public boolean isSpectator() { return false; }
            @Override public boolean isCreative() { return false; }
            @Override public void sendStatusMessage(ITextComponent msg, boolean actionBar) {
                keys.add(((TextComponentTranslation) msg).getKey());
            }
        };
        CuboidRayTraceResult hit = new CuboidRayTraceResult(
                Vector3.center, BlockPos.ORIGIN, EnumFacing.NORTH, new IndexedCuboid6(null, Cuboid6.full), 1.0);

        assertEquals(EnumActionResult.SUCCESS, cover.onScrewdriverClick(player, EnumHand.MAIN_HAND, hit));
        assertTrue(cover.isInverted());
        assertEquals("gregtech.cover.detector_base.message_inverted_state", keys.get(0));
        assertEquals(EnumActionResult.SUCCESS, cover.onScrewdriverClick(player, EnumHand.MAIN_HAND, hit));
        assertFalse(cover.isInverted());
        assertEquals("gregtech.cover.detector_base.message_normal_state", keys.get(1));
    }

    @Test
    void nbtAndInitialSyncRoundTripInvertedAndSignal() {
        CoverableView view = mock(CoverableView.class);
        CoverDetectorActivity src = new CoverDetectorActivity(ACT_DEF, view, EnumFacing.UP);
        src.setInverted(true);
        src.setRedstoneSignalOutput(11);
        NBTTagCompound tag = new NBTTagCompound();
        src.writeToNBT(tag);

        CoverDetectorActivity dst = new CoverDetectorActivity(ACT_DEF, view, EnumFacing.UP);
        dst.readFromNBT(tag);
        assertTrue(dst.isInverted());
        assertEquals(11, dst.getRedstoneSignalOutput());
        assertTrue(dst.canConnectRedstone());

        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        src.writeInitialSyncData(buf);
        CoverDetectorActivity synced = new CoverDetectorActivity(ACT_DEF, view, EnumFacing.UP);
        synced.readInitialSyncData(buf);
        assertTrue(synced.isInverted());

        PacketBuffer invBuf = new PacketBuffer(Unpooled.buffer());
        invBuf.writeBoolean(false);
        synced.readCustomData(GregtechDataCodes.UPDATE_INVERTED, invBuf);
        assertFalse(synced.isInverted());
    }

    @Test
    void activityDetectorChecksAttachAndOutputsBinarySignalOnInterval() {
        CoverableView view = mock(CoverableView.class);
        IWorkable workable = mock(IWorkable.class);
        when(view.getOffsetTimer()).thenReturn(20L);
        CoverDetectorActivity cover = new CoverDetectorActivity(ACT_DEF, view, EnumFacing.EAST);

        assertFalse(cover.canAttach(view, EnumFacing.EAST));
        when(view.getCapability(GregtechTileCapabilities.CAPABILITY_WORKABLE, null)).thenReturn(workable);
        assertTrue(cover.canAttach(view, EnumFacing.EAST));

        when(workable.isActive()).thenReturn(true);
        when(workable.isWorkingEnabled()).thenReturn(true);
        cover.update();
        assertEquals(15, cover.getRedstoneSignalOutput());

        cover.setInverted(true);
        cover.update();
        assertEquals(0, cover.getRedstoneSignalOutput());

        when(workable.isWorkingEnabled()).thenReturn(false);
        cover.update();
        assertEquals(15, cover.getRedstoneSignalOutput());
    }

    @Test
    void activityAdvancedOutputsScaledProgressAndZeroWhenDisabled() {
        CoverableView view = mock(CoverableView.class);
        IWorkable workable = mock(IWorkable.class);
        when(view.getCapability(GregtechTileCapabilities.CAPABILITY_WORKABLE, null)).thenReturn(workable);
        when(view.getOffsetTimer()).thenReturn(20L);
        CoverDetectorActivityAdvanced cover = new CoverDetectorActivityAdvanced(ACT_ADV_DEF, view, EnumFacing.WEST);

        when(workable.getMaxProgress()).thenReturn(0);
        cover.setRedstoneSignalOutput(9);
        cover.update();
        assertEquals(9, cover.getRedstoneSignalOutput());

        when(workable.getMaxProgress()).thenReturn(100);
        when(workable.getProgress()).thenReturn(50);
        when(workable.isWorkingEnabled()).thenReturn(true);
        cover.update();
        assertEquals(7, cover.getRedstoneSignalOutput());

        when(workable.isWorkingEnabled()).thenReturn(false);
        cover.update();
        assertEquals(0, cover.getRedstoneSignalOutput());
    }

    @Test
    void baseClampsAndRemoteScrewdriverClickReturnWithoutMutation() {
        World clientWorld = minimalWorld(true);
        CoverableView view = mock(CoverableView.class);
        when(view.getWorld()).thenReturn(clientWorld);
        CoverDetectorActivity cover = new CoverDetectorActivity(ACT_DEF, view, EnumFacing.SOUTH);
        EntityPlayer player = new EntityPlayer(clientWorld, new GameProfile(UUID.randomUUID(), "c")) {
            @Override public boolean isSpectator() { return false; }
            @Override public boolean isCreative() { return false; }
        };
        CuboidRayTraceResult hit = new CuboidRayTraceResult(
                Vector3.center, BlockPos.ORIGIN, EnumFacing.SOUTH, new IndexedCuboid6(null, Cuboid6.full), 1.0);

        assertEquals(EnumActionResult.SUCCESS, cover.onScrewdriverClick(player, EnumHand.MAIN_HAND, hit));
        assertFalse(cover.isInverted());
        assertEquals(5L, cover.clamp(10L, 0L, 5L));
        assertEquals(2, cover.clamp(1, 2, 5));
    }

    private static World minimalWorld(boolean remote) {
        return new World(new DummySaveHandler(), new WorldInfo(new NBTTagCompound()),
                new WorldProviderSurface(), new Profiler(), remote) {
            @Override public BlockPos getSpawnPoint() { return BlockPos.ORIGIN; }
            @Override protected IChunkProvider createChunkProvider() { return null; }
            @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return false; }
        };
    }
}
