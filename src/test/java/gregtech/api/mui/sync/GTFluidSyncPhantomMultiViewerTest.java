package gregtech.api.mui.sync;

import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fml.relauncher.Side;

import com.cleanroommc.modularui.api.IPacketWriter;
import com.cleanroommc.modularui.utils.MouseData;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class GTFluidSyncPhantomMultiViewerTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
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
}
