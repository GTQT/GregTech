package gregtech.common.covers;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IControllable;
import gregtech.api.capability.IGhostSlotConfigurable;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverWithUI;
import gregtech.api.cover.CoverableView;
import gregtech.api.util.world.DummySaveHandler;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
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
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import codechicken.lib.raytracer.CuboidRayTraceResult;
import codechicken.lib.raytracer.IndexedCuboid6;
import codechicken.lib.vec.Cuboid6;
import codechicken.lib.vec.Vector3;
import com.mojang.authlib.GameProfile;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class CoverShutterAndHatchTest {

    private static final CoverDefinition SHUTTER_DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_shutter"), CoverShutter::new, ItemStack.EMPTY);
    private static final CoverDefinition HATCH_DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_prog_hatch"), CoverProgrammableHatch::new, ItemStack.EMPTY);
    private static Capability<IControllable> prevCtrlCap;
    private static Capability<IItemHandler> prevItemCap;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void setUpCaps() {
        prevCtrlCap = GregtechTileCapabilities.CAPABILITY_CONTROLLABLE;
        prevItemCap = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
        GregtechTileCapabilities.CAPABILITY_CONTROLLABLE = mock(Capability.class, CALLS_REAL_METHODS);
        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = mock(Capability.class, CALLS_REAL_METHODS);
    }

    @AfterAll
    static void tearDownCaps() {
        GregtechTileCapabilities.CAPABILITY_CONTROLLABLE = prevCtrlCap;
        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = prevItemCap;
    }

    @Test
    void shutterCapabilitiesFlagsAndNbtReflectWorkingState() {
        CoverableView view = mock(CoverableView.class);
        CoverShutter shutter = new CoverShutter(SHUTTER_DEF, view, EnumFacing.NORTH);
        assertTrue(shutter.canAttach(view, EnumFacing.NORTH));
        assertFalse(shutter.shouldAutoConnectToPipes());
        assertFalse(shutter.canPipePassThrough());
        assertSame(shutter, shutter.getCapability(GregtechTileCapabilities.CAPABILITY_CONTROLLABLE, null));
        assertNull(shutter.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, mock(IItemHandler.class)));

        shutter.setWorkingEnabled(true);
        verify(view, never()).markDirty();
        shutter.setWorkingEnabled(false);
        verify(view, times(1)).markDirty();
        assertTrue(shutter.canPipePassThrough());

        NBTTagCompound tag = new NBTTagCompound();
        shutter.writeToNBT(tag);
        CoverShutter loaded = new CoverShutter(SHUTTER_DEF, view, EnumFacing.NORTH);
        loaded.readFromNBT(tag);
        assertFalse(loaded.isWorkingEnabled());
    }

    @Test
    void shutterSoftMalletTogglesMarksDirtyAndRejectsOtherClicks() {
        World world = minimalWorld(false);
        CoverableView view = mock(CoverableView.class);
        CoverShutter shutter = new CoverShutter(SHUTTER_DEF, view, EnumFacing.UP);
        List<String> keys = new ArrayList<>();
        EntityPlayer player = new EntityPlayer(world, new GameProfile(UUID.randomUUID(), "s")) {
            @Override public boolean isSpectator() { return false; }
            @Override public boolean isCreative() { return false; }
            @Override public void sendMessage(ITextComponent msg) {
                keys.add(((TextComponentTranslation) msg).getKey());
            }
        };
        CuboidRayTraceResult hit = new CuboidRayTraceResult(
                Vector3.center, BlockPos.ORIGIN, EnumFacing.UP, new IndexedCuboid6(null, Cuboid6.full), 1.0);

        assertEquals(EnumActionResult.FAIL, shutter.onRightClick(player, EnumHand.MAIN_HAND, hit));
        assertEquals(EnumActionResult.FAIL, shutter.onScrewdriverClick(player, EnumHand.MAIN_HAND, hit));
        assertEquals(EnumActionResult.SUCCESS, shutter.onSoftMalletClick(player, EnumHand.MAIN_HAND, hit));
        assertFalse(shutter.isWorkingEnabled());
        assertEquals("cover.shutter.message.disabled", keys.get(0));
        assertEquals(EnumActionResult.SUCCESS, shutter.onSoftMalletClick(player, EnumHand.MAIN_HAND, hit));
        assertEquals("cover.shutter.message.enabled", keys.get(1));
        verify(view, times(2)).markDirty();
    }
    @Test
    void programmableHatchCanAttachChecksSideParameter() {
        CoverableView view = mock(CoverableView.class);
        when(view.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.EAST))
                .thenReturn(new ItemStackHandler(1));
        CoverProgrammableHatch hatch = new CoverProgrammableHatch(HATCH_DEF, view, EnumFacing.NORTH);
        assertTrue(hatch.canAttach(view, EnumFacing.EAST));
        assertFalse(hatch.canAttach(view, EnumFacing.NORTH));
        assertFalse(hatch instanceof CoverWithUI);
    }
    @Test
    void processImportItemsHandlesWrappedBlankNullAndNonExtractable() {
        ItemStackHandler inv = new ItemStackHandler(3);
        inv.setStackInSlot(0, new ItemStack(Items.STICK, 1));
        inv.setStackInSlot(1, new ItemStack(Items.PAPER, 1));
        inv.setStackInSlot(2, new ItemStack(Items.IRON_INGOT, 1));
        IGhostSlotConfigurable cfg = mock(IGhostSlotConfigurable.class);
        when(cfg.hasGhostCircuitInventory()).thenReturn(true);
        CoverProgrammableHatch.processImportItems(inv, cfg, stack -> stack.getItem() == Items.STICK ? null :
                stack.getItem() == Items.PAPER ? ItemStack.EMPTY : new ItemStack(Items.GOLD_INGOT, 1));
        assertEquals(1, inv.getStackInSlot(0).getCount());
        assertTrue(inv.getStackInSlot(1).isEmpty());
        assertTrue(inv.getStackInSlot(2).isEmpty());
        verify(cfg).setGhostCustomStack(ItemStack.EMPTY);
        verify(cfg).setGhostCustomStack(argThat(s -> s.getItem() == Items.GOLD_INGOT));

        IItemHandlerModifiable locked = mock(IItemHandlerModifiable.class);
        IGhostSlotConfigurable cfg2 = mock(IGhostSlotConfigurable.class);
        when(cfg2.hasGhostCircuitInventory()).thenReturn(true);
        when(locked.getSlots()).thenReturn(1);
        when(locked.getStackInSlot(0)).thenReturn(new ItemStack(Items.IRON_INGOT));
        when(locked.extractItem(0, 1, true)).thenReturn(ItemStack.EMPTY);
        CoverProgrammableHatch.processImportItems(locked, cfg2, stack -> new ItemStack(Items.GOLD_INGOT));
        verify(cfg2, never()).setGhostCustomStack(any());
        verify(locked, never()).extractItem(0, 1, false);
    }

    @Test
    void processImportItemsSkipsWhenNoGhostCircuitOrEmptySlot() {
        ItemStackHandler inv = new ItemStackHandler(1);
        IGhostSlotConfigurable noGhost = mock(IGhostSlotConfigurable.class);
        when(noGhost.hasGhostCircuitInventory()).thenReturn(false);
        CoverProgrammableHatch.processImportItems(inv, noGhost, s -> new ItemStack(Items.GOLD_INGOT));
        verify(noGhost, never()).setGhostCustomStack(any());

        IGhostSlotConfigurable hasGhost = mock(IGhostSlotConfigurable.class);
        when(hasGhost.hasGhostCircuitInventory()).thenReturn(true);
        CoverProgrammableHatch.processImportItems(inv, hasGhost, s -> new ItemStack(Items.GOLD_INGOT));
        verify(hasGhost, never()).setGhostCustomStack(any());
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
