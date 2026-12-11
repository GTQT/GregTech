package gregtech.api.mui.sync;

import gregtech.api.capability.impl.GTFluidHandlerItemStack;
import gregtech.common.covers.filter.readers.SimpleFluidFilterReader;
import gregtech.testutil.FluidSyncTestFixtures;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fml.relauncher.Side;

import com.cleanroommc.modularui.api.IPacketWriter;
import com.cleanroommc.modularui.utils.MouseData;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTFluidSyncPhantomMultiViewerTest {

    private static Item eightBucketCell;

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
        eightBucketCell = new Item() {
            @Override
            public @Nullable ICapabilityProvider initCapabilities(@NotNull ItemStack stack,
                                                                  @Nullable NBTTagCompound nbt) {
                return new GTFluidHandlerItemStack(stack, 8_000);
            }
        };
    }

    private static GTFluidSyncHandler newSilentPhantomHandler(FluidTank sharedTank, boolean showAmount) {
        return new GTFluidSyncHandler(sharedTank) {
            @Override
            protected void sendClientPacket(int id, @NotNull IPacketWriter writer) {}
        }.phantom(true).showAmount(showAmount, showAmount);
    }

    @Test
    void secondViewerSwitchingUnitFilterUpdatesFirstViewerServerPhantomFluid() {
        FluidTank sharedFilterTank = new FluidTank(new FluidStack(FluidRegistry.WATER, 1), 1);
        GTFluidSyncHandler viewerOne = newSilentPhantomHandler(sharedFilterTank, false);
        GTFluidSyncHandler viewerTwo = newSilentPhantomHandler(sharedFilterTank, false);
        viewerOne.detectAndSendChanges(true);
        viewerTwo.detectAndSendChanges(true);

        viewerTwo.setFluid(new FluidStack(FluidRegistry.LAVA, 1));
        viewerOne.detectAndSendChanges(false);

        viewerOne.tryScrollPhantom(new MouseData(Side.CLIENT, -1, false, false, false));
        assertNull(sharedFilterTank.getFluid());
        viewerOne.tryScrollPhantom(new MouseData(Side.CLIENT, 1, false, false, false));
        assertNotNull(sharedFilterTank.getFluid());
        assertSame(FluidRegistry.LAVA, sharedFilterTank.getFluid().getFluid());
        assertEquals(1, sharedFilterTank.getFluidAmount());
    }

    @Test
    void sameTickScrollAndFluidTagUpdateRefreshRememberedPhantomFluid() {
        FluidTank sharedTank = new FluidTank(new FluidStack(FluidRegistry.WATER, 1_000), 4_000);
        GTFluidSyncHandler viewerOne = newSilentPhantomHandler(sharedTank, true);
        GTFluidSyncHandler viewerTwo = newSilentPhantomHandler(sharedTank, true);

        FluidStack taggedWater = new FluidStack(FluidRegistry.WATER, 1_000);
        taggedWater.tag = new NBTTagCompound();
        taggedWater.tag.setString("potion", "swiftness");
        viewerTwo.setFluid(taggedWater);
        assertEquals("swiftness", viewerTwo.getPhantomFluid().tag.getString("potion"));

        viewerOne.tryScrollPhantom(new MouseData(Side.CLIENT, -1_000, false, false, false));
        assertNull(sharedTank.getFluid());
        viewerOne.tryScrollPhantom(new MouseData(Side.CLIENT, 250, false, false, false));
        assertNotNull(sharedTank.getFluid());
        assertNotNull(sharedTank.getFluid().tag);
        assertEquals("swiftness", sharedTank.getFluid().tag.getString("potion"));
        assertEquals(250, sharedTank.getFluidAmount());
    }

    @Test
    void simpleFluidFilterAndPhantomClickClampToTankCapacityAndRejectZeroCapacity() {
        SimpleFluidFilterReader reader = new SimpleFluidFilterReader(new ItemStack(Items.PAPER), 1);
        reader.setMaxTransferRate(1_280);
        reader.onTransferRateChange();
        SimpleFluidFilterReader.WritableFluidTank filterTank = reader.getFluidTank(0);

        ItemStack fullCell = new ItemStack(eightBucketCell);
        fullCell.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)
                .fill(new FluidStack(FluidRegistry.WATER, 8_000), true);
        EntityPlayer player = FluidSyncTestFixtures.newPlayer(false);
        player.inventory.setItemStack(fullCell);
        PanelSyncManager syncMgr = Mockito.mock(PanelSyncManager.class);
        Mockito.when(syncMgr.getPlayer()).thenReturn(player);

        assertEquals(1_280, filterTank.fill(new FluidStack(FluidRegistry.WATER, 8_000), false));
        assertTrue(filterTank.isEmpty());
        GTFluidSyncHandler filterHandler = new GTFluidSyncHandler(filterTank).phantom(true).showAmount(true, true);
        filterHandler.init("f:0", syncMgr);
        filterHandler.tryClickPhantom(new MouseData(Side.CLIENT, 0, false, false, false));
        assertEquals(1_280, filterTank.getFluidAmount());

        FluidTank zeroCap = new FluidTank(0);
        GTFluidSyncHandler zeroHandler = new GTFluidSyncHandler(zeroCap).phantom(true).showAmount(true, true);
        zeroHandler.init("f:1", syncMgr);
        zeroHandler.tryClickPhantom(new MouseData(Side.CLIENT, 0, false, false, false));
        assertNull(zeroCap.getFluid());
    }
}
