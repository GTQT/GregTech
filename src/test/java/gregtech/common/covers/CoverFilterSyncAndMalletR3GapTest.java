package gregtech.common.covers;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.api.util.world.DummySaveHandler;
import gregtech.common.covers.filter.IFilter;
import gregtech.common.covers.filter.SimpleFluidFilter;
import gregtech.common.covers.filter.SimpleItemFilter;
import gregtech.testutil.ItemHandlerTestSupport;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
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
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.items.IItemHandler;

import codechicken.lib.raytracer.CuboidRayTraceResult;
import codechicken.lib.raytracer.IndexedCuboid6;
import codechicken.lib.vec.Cuboid6;
import codechicken.lib.vec.Vector3;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class CoverFilterSyncAndMalletR3GapTest {

    private static IModuleManager prevModuleManager;
    private static Capability<IItemHandler> prevItemCap;
    private static ItemStack itemFilterStack;
    private static ItemStack fluidFilterStack;

    @BeforeAll
    static void init() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        prevItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
        StandardMetaItem meta = new StandardMetaItem();
        meta.setRegistryName(new ResourceLocation("gt_issue12_s1_r3_sync", "meta_item"));
        meta.addItem(1, "item_filter").addComponents(IFilter.factory(SimpleItemFilter::new));
        meta.addItem(2, "fluid_filter").addComponents(IFilter.factory(SimpleFluidFilter::new));
        ForgeRegistries.ITEMS.register(meta);
        itemFilterStack = new ItemStack(meta, 1, 1);
        fluidFilterStack = new ItemStack(meta, 1, 2);
    }

    @AfterAll
    static void restore() {
        ItemHandlerTestSupport.restoreItemHandlerCapability(prevItemCap);
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    private static CoverDefinition def(String name) {
        return new CoverDefinition(new ResourceLocation("gregtech", name), (d, v, s) -> null, new ItemStack(Items.PAPER));
    }

    private static World spawnWorld(boolean remote) {
        return new World(new DummySaveHandler(), new WorldInfo(new NBTTagCompound()),
                new WorldProviderSurface(), new Profiler(), remote) {
            @Override protected IChunkProvider createChunkProvider() { return null; }
            @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return false; }
            @Override public BlockPos getSpawnPoint() { return BlockPos.ORIGIN; }
        };
    }

    private static EntityPlayer recordingPlayer(World world, List<String> messages) {
        return new EntityPlayer(world, new GameProfile(new UUID(1L, 2L), "s1")) {
            @Override public boolean isSpectator() { return false; }
            @Override public boolean isCreative() { return false; }
            @Override public void sendStatusMessage(ITextComponent component, boolean actionBar) {
                messages.add(((TextComponentTranslation) component).getKey());
            }
        };
    }

    private static CoverFluidFilter fluidFilter(String name) {
        return new CoverFluidFilter(def(name), mock(CoverableView.class), EnumFacing.NORTH, "t", null);
    }

    private static CoverItemFilter itemFilter(String name) {
        return new CoverItemFilter(def(name), mock(CoverableView.class), EnumFacing.NORTH, "t", null);
    }

    @Test
    void fluidAndItemFilterWriteAndReadInitialSyncDataWithInstalledFilter() {
        CoverFluidFilter fSrc = fluidFilter("test_ff_sync");
        fSrc.getFilterContainer().setFilterStack(fluidFilterStack.copy());
        fSrc.setFilterMode(FluidFilterMode.FILTER_DRAIN);
        fSrc.allowFlow = true;
        CoverFluidFilter fDst = fluidFilter("test_ff_sync2");
        CoverItemFilter iSrc = itemFilter("test_if_sync");
        iSrc.getFilterContainer().setFilterStack(itemFilterStack.copy());
        CoverItemFilter iDst = itemFilter("test_if_sync2");

        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            fSrc.writeInitialSyncData(buf);
            fDst.readInitialSyncData(buf);
            assertEquals(FluidFilterMode.FILTER_DRAIN, fDst.getFilterMode());
            assertTrue(fDst.allowFlow);
            assertTrue(fDst.getFilterContainer().hasFilter());
            buf.clear();
            iSrc.writeInitialSyncData(buf);
            iDst.readInitialSyncData(buf);
            assertTrue(iDst.getFilterContainer().hasFilter());
        } finally {
            buf.release();
        }
    }

    @Test
    void itemAndFluidVoidingSoftMalletTogglesStateMarksDirtyAndSendsMessage() {
        CoverableView view = mock(CoverableView.class);
        List<String> messages = new ArrayList<>();
        EntityPlayer serverPlayer = recordingPlayer(spawnWorld(false), messages);
        EntityPlayer clientPlayer = recordingPlayer(spawnWorld(true), messages);
        CuboidRayTraceResult hit = new CuboidRayTraceResult(
                Vector3.center, BlockPos.ORIGIN, EnumFacing.NORTH, new IndexedCuboid6(null, Cuboid6.full), 1.0);

        CoverItemVoiding iv = new CoverItemVoiding(def("test_iv_mallet"), view, EnumFacing.NORTH);
        assertEquals(EnumActionResult.SUCCESS, iv.onSoftMalletClick(serverPlayer, EnumHand.MAIN_HAND, hit));
        assertTrue(iv.isWorkingEnabled());
        assertEquals(EnumActionResult.SUCCESS, iv.onSoftMalletClick(serverPlayer, EnumHand.MAIN_HAND, hit));
        assertFalse(iv.isWorkingEnabled());
        assertEquals(EnumActionResult.SUCCESS, iv.onSoftMalletClick(clientPlayer, EnumHand.MAIN_HAND, hit));

        CoverFluidVoiding fv = new CoverFluidVoiding(def("test_fv_mallet"), view, EnumFacing.NORTH);
        assertEquals(EnumActionResult.SUCCESS, fv.onSoftMalletClick(serverPlayer, EnumHand.MAIN_HAND, hit));
        assertTrue(fv.isWorkingEnabled());
        assertEquals(EnumActionResult.SUCCESS, fv.onSoftMalletClick(serverPlayer, EnumHand.MAIN_HAND, hit));
        assertFalse(fv.isWorkingEnabled());
        assertEquals(EnumActionResult.SUCCESS, fv.onSoftMalletClick(clientPlayer, EnumHand.MAIN_HAND, hit));
        assertEquals("cover.voiding.message.enabled", messages.get(0));
        assertEquals("cover.voiding.message.disabled", messages.get(1));
        assertEquals("cover.voiding.message.enabled", messages.get(2));
        assertEquals("cover.voiding.message.disabled", messages.get(3));
        assertEquals(4, messages.size());
        verify(view, atLeastOnce()).markDirty();
    }
}
