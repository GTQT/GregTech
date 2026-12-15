package gregtech.api.metatileentity;

import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.PlungerTestFixtures;

import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class MetaTileEntityFluidContainerTest {

    private static Capability<IFluidHandlerItem> previousItemFluidCap;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void setUp() {
        previousItemFluidCap = CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
        if (CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY == null) {
            CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY =
                    Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        }
    }

    @AfterAll
    static void tearDown() {
        CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY = previousItemFluidCap;
    }

    @Test
    void fillContainerWithPlungerLosesSingleDurabilityAndEmptiesTank() {
        ItemStackHandler in = new ItemStackHandler(1);
        ItemStackHandler out = new ItemStackHandler(1);
        in.setStackInSlot(0, PlungerTestFixtures.plungerStack(64, 0, false));
        FluidTank tank = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000);
        StubContainerMte mte = new StubContainerMte(in, out);

        mte.fillContainerFromInternalTank(tank);

        assertEquals(0, tank.getFluidAmount());
        assertTrue(in.getStackInSlot(0).isEmpty());
        assertEquals(1, out.getStackInSlot(0).getCount());
        assertEquals(1, out.getStackInSlot(0).getItemDamage());
    }

    @Test
    void fillContainerDoesNotFabricateFullBucketWhenRealDrainReturnsZero() {
        ItemStackHandler in = new ItemStackHandler(1);
        ItemStackHandler out = new ItemStackHandler(1);
        in.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(1));
        FluidTank tank = PlungerTestFixtures.partialRealDrainTank(1000, 0);
        StubContainerMte mte = new StubContainerMte(in, out);

        mte.fillContainerFromInternalTank(tank);

        assertEquals(1000, tank.getFluidAmount());
        assertEquals(1, in.getStackInSlot(0).getCount());
        assertNull(FluidUtil.getFluidContained(in.getStackInSlot(0)));
        assertTrue(out.getStackInSlot(0).isEmpty());
    }

    @Test
    void fillContainerPartialRealDrainNeverDeliversFullBucket() {
        ItemStackHandler in = new ItemStackHandler(1);
        ItemStackHandler out = new ItemStackHandler(1);
        in.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(1));
        FluidTank tank = PlungerTestFixtures.partialRealDrainTank(1000, 400);
        StubContainerMte mte = new StubContainerMte(in, out);

        mte.fillContainerFromInternalTank(tank);

        assertEquals(1000, tank.getFluidAmount());
        assertEquals(1, in.getStackInSlot(0).getCount());
        assertNull(FluidUtil.getFluidContained(in.getStackInSlot(0)));
        assertTrue(out.getStackInSlot(0).isEmpty());
    }

    @Test
    void emptyContainerZeroRealFillPreservesWaterBucket() {
        ItemStackHandler in = new ItemStackHandler(1);
        ItemStackHandler out = new ItemStackHandler(1);
        in.setStackInSlot(0, PlungerTestFixtures.fullBucket1(FluidRegistry.WATER));
        FluidTank tank = FluidSyncTestFixtures.partialFillTank(0);
        StubContainerMte mte = new StubContainerMte(in, out);

        mte.fillInternalTankFromFluidContainer(tank);

        assertEquals(0, tank.getFluidAmount());
        assertEquals(1000, FluidSyncTestFixtures.fluidAmount(in.getStackInSlot(0), FluidRegistry.WATER));
        assertTrue(out.getStackInSlot(0).isEmpty());
    }

    @Test
    void emptyContainerLateExportRefusalRollsBackFluidAndPreservesInput() {
        ItemStackHandler in = new ItemStackHandler(1);
        ItemStackHandler out = PlungerTestFixtures.rejectRealInsertHandler(1);
        in.setStackInSlot(0, PlungerTestFixtures.fullBucket1(FluidRegistry.WATER));
        FluidTank tank = new FluidTank(4000);
        StubContainerMte mte = new StubContainerMte(in, out);

        mte.fillInternalTankFromFluidContainer(tank);

        assertEquals(0, tank.getFluidAmount());
        assertEquals(1000, FluidSyncTestFixtures.fluidAmount(in.getStackInSlot(0), FluidRegistry.WATER));
        assertTrue(out.getStackInSlot(0).isEmpty());
    }

    @Test
    void fillContainerLateExportRefusalRollsBackFluidAndRestoresStackedSixteenBuckets() {
        ItemStackHandler in = new ItemStackHandler(1);
        ItemStackHandler out = PlungerTestFixtures.rejectRealInsertHandler(1);
        in.setStackInSlot(0, PlungerTestFixtures.emptyBucket16(16));
        FluidTank tank = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000);
        StubContainerMte mte = new StubContainerMte(in, out);

        mte.fillContainerFromInternalTank(tank);

        assertEquals(1000, tank.getFluidAmount());
        assertEquals(16, in.getStackInSlot(0).getCount());
        assertNull(FluidUtil.getFluidContained(in.getStackInSlot(0)));
        assertTrue(out.getStackInSlot(0).isEmpty());
    }

    private static final class StubContainerMte extends MetaTileEntity {

        private StubContainerMte(IItemHandlerModifiable importItems, IItemHandlerModifiable exportItems) {
            super(new ResourceLocation("gregtech", "test_fluid_container_mte"));
            this.importItems = importItems;
            this.exportItems = exportItems;
        }

        @Override
        public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
            return new StubContainerMte(importItems, exportItems);
        }
    }
}
