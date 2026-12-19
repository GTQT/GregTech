package gregtech.common.covers.detector;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.util.world.DummySaveHandler;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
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
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class CoverS2DetectorsMutantTest {

    private static Capability<IEnergyContainer> prevEnergyCap;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void setUpCap() {
        prevEnergyCap = GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER;
        GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER = mock(Capability.class, CALLS_REAL_METHODS);
    }

    @AfterAll
    static void tearDownCap() {
        GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER = prevEnergyCap;
    }

    @Test
    void detectorBaseScrewdriverNotifiesAndZeroSignalOmitsNbtKey() {
        World world = minimalWorld();
        CoverableView view = mock(CoverableView.class);
        when(view.getWorld()).thenReturn(world);
        CoverDefinition def = new CoverDefinition(
                new ResourceLocation("gregtech", "test_det_base_mut"), CoverDetectorActivity::new, ItemStack.EMPTY);
        CoverDetectorActivity cover = new CoverDetectorActivity(def, view, EnumFacing.NORTH);
        EntityPlayer player = new EntityPlayer(world, new GameProfile(UUID.randomUUID(), "m")) {
            @Override public boolean isSpectator() { return false; }
            @Override public boolean isCreative() { return false; }
        };
        CuboidRayTraceResult hit = new CuboidRayTraceResult(
                Vector3.center, BlockPos.ORIGIN, EnumFacing.NORTH, new IndexedCuboid6(null, Cuboid6.full), 1.0);
        cover.onScrewdriverClick(player, EnumHand.MAIN_HAND, hit);
        verify(view).writeCoverData(eq(cover), eq(GregtechDataCodes.UPDATE_INVERTED), any());
        verify(view).notifyBlockUpdate();
        verify(view).markDirty();
        NBTTagCompound tag = new NBTTagCompound();
        cover.writeToNBT(tag);
        assertFalse(tag.hasKey("RedstoneSignal"));
    }

    @Test
    void advancedEnergyDetectorPercentMathSettersAndNbtFieldsPersist() {
        CoverableView view = mock(CoverableView.class);
        IEnergyContainer container = mock(IEnergyContainer.class);
        when(view.getOffsetTimer()).thenReturn(20L);
        when(view.getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, null)).thenReturn(container);
        when(container.getEnergyCapacity()).thenReturn(1000L);
        CoverDefinition def = new CoverDefinition(
                new ResourceLocation("gregtech", "test_det_eu_mut"), CoverDetectorEnergyAdvanced::new,
                ItemStack.EMPTY);
        CoverDetectorEnergyAdvanced cover = new CoverDetectorEnergyAdvanced(def, view, EnumFacing.UP);
        cover.setUsePercent(true);
        cover.setMaxValue(60L);
        cover.setMinValue(40L);
        verify(view, times(3)).markDirty();
        when(container.getEnergyStored()).thenReturn(600L);
        cover.update();
        assertEquals(0, cover.getRedstoneSignalOutput());
        when(container.getEnergyStored()).thenReturn(500L);
        cover.update();
        assertEquals(0, cover.getRedstoneSignalOutput());
        when(container.getEnergyStored()).thenReturn(400L);
        cover.update();
        assertEquals(15, cover.getRedstoneSignalOutput());
        NBTTagCompound tag = new NBTTagCompound();
        cover.writeToNBT(tag);
        assertEquals(15, tag.getInteger("outputAmount"));
        assertTrue(tag.getBoolean("usePercent"));
    }

    @Test
    void advancedFluidAndItemDetectorsMarkDirtyOnSettersAndWriteFilterTag() {
        CoverableView view = mock(CoverableView.class);
        CoverDefinition fDef = new CoverDefinition(
                new ResourceLocation("gregtech", "test_det_f_mut"), CoverDetectorFluidAdvanced::new, ItemStack.EMPTY);
        CoverDetectorFluidAdvanced fluid = new CoverDetectorFluidAdvanced(fDef, view, EnumFacing.UP);
        assertFalse(fluid.isLatched());
        fluid.setMinValue(10L);
        fluid.setMaxValue(20L);
        fluid.setLatched(true);
        verify(view, times(3)).markDirty();
        NBTTagCompound fTag = new NBTTagCompound();
        fluid.writeToNBT(fTag);
        assertTrue(fTag.hasKey("filter"));

        CoverableView iView = mock(CoverableView.class);
        CoverDefinition iDef = new CoverDefinition(
                new ResourceLocation("gregtech", "test_det_i_mut"), CoverDetectorItemAdvanced::new, ItemStack.EMPTY);
        CoverDetectorItemAdvanced item = new CoverDetectorItemAdvanced(iDef, iView, EnumFacing.UP);
        assertFalse(item.isLatched());
        item.setMinValue(10L);
        item.setMaxValue(20L);
        item.setLatched(true);
        verify(iView, times(3)).markDirty();
    }

    private static World minimalWorld() {
        return new World(new DummySaveHandler(), new WorldInfo(new NBTTagCompound()),
                new WorldProviderSurface(), new Profiler(), false) {
            @Override public BlockPos getSpawnPoint() { return BlockPos.ORIGIN; }
            @Override protected IChunkProvider createChunkProvider() { return null; }
            @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return false; }
        };
    }
}
