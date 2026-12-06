package gregtech.common.covers;

import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.modules.IModuleManager;
import gregtech.common.covers.filter.SimpleFluidFilter;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CoverFluidRegulatorExactTest {

    private IModuleManager previousModuleManager;

    @BeforeEach
    void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterEach
    void tearDown() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void fallbackPropertiesReturnIndependentFluidStack() {
        FluidStack contents = new FluidStack(FluidRegistry.WATER, 800);
        contents.tag = new NBTTagCompound();
        contents.tag.setInteger("value", 1);
        IFluidTank customTank = mock(IFluidTank.class);
        when(customTank.getFluid()).thenReturn(contents);
        FluidTankList tanks = new FluidTankList(true, customTank);

        FluidStack reported = tanks.getTankProperties()[0].getContents();
        reported.amount = 200;
        reported.tag.setInteger("value", 2);

        assertEquals(800, customTank.getFluid().amount);
        assertEquals(1, customTank.getFluid().tag.getInteger("value"));
    }

    @Test
    void fullDestinationLeavesSourceContentsUnchanged() {
        FluidStack contents = new FluidStack(FluidRegistry.WATER, 800);
        IFluidTankProperties property = mock(IFluidTankProperties.class);
        when(property.getContents()).thenReturn(contents);
        FluidTank source = new FluidTank(contents, 1000) {
            @Override
            public IFluidTankProperties[] getTankProperties() {
                return new IFluidTankProperties[] { property };
            }
        };
        FluidTank destination = new FluidTank(FluidRegistry.WATER, 1000, 1000);

        int moved = CoverFluidRegulator.doTransferExact(1000, source, destination, fluid -> true, 250,
                (fluid, quota) -> quota);

        assertEquals(0, moved);
        assertEquals(800, source.getFluidAmount());
        assertEquals(1000, destination.getFluidAmount());
    }

    @Test
    void blacklistQuotaAppliesAfterEmptyTank() {
        SimpleFluidFilter blacklist = new SimpleFluidFilter(new ItemStack(Items.PAPER));
        blacklist.setBlacklistFilter(true);
        blacklist.getFilterReader().getFluidTank(0).setFluid(new FluidStack(FluidRegistry.LAVA, 1));
        FluidTank emptyTank = new FluidTank(1000);
        FluidTank waterTank = new FluidTank(FluidRegistry.WATER, 800, 1000);
        FluidTankList source = new FluidTankList(true, emptyTank, waterTank);
        FluidTank destination = new FluidTank(1000);

        int moved = CoverFluidRegulator.doTransferExact(1000, source, destination, blacklist::test, 250,
                blacklist::getTransferLimit);

        assertEquals(250, moved);
        assertEquals(0, emptyTank.getFluidAmount());
        assertEquals(550, waterTank.getFluidAmount());
        assertEquals(250, destination.getFluidAmount());
    }

    @Test
    void distinctFluidAggregationKeepsExactTotalAboveIntegerMax() {
        FluidTank tankA = new FluidTank(FluidRegistry.WATER, 1_500_000_000, Integer.MAX_VALUE);
        FluidTank tankB = new FluidTank(FluidRegistry.WATER, 1_500_000_000, Integer.MAX_VALUE);
        FluidTankList hugeSource = new FluidTankList(true, tankA, tankB);

        var summed = CoverFluidRegulator.collectDistinctFluids(
                hugeSource, IFluidTankProperties::canDrain, fluid -> true);

        assertEquals(1, summed.size());
        assertEquals(3_000_000_000L, summed.getLong(new FluidStack(FluidRegistry.WATER, 1)));
    }

    @Test
    void retainExactTransfersSurplusAboveIntegerMax() {
        FluidTank tankA = new FluidTank(FluidRegistry.WATER, 1_500_000_000, Integer.MAX_VALUE);
        FluidTank tankB = new FluidTank(FluidRegistry.WATER, 1_500_000_000, Integer.MAX_VALUE);
        FluidTankList source = new FluidTankList(true, tankA, tankB);
        FluidTank destination = new FluidTank(Integer.MAX_VALUE);
        CoverDefinition definition = new CoverDefinition(new ResourceLocation("gregtech", "test_regulator"),
                (type, view, side) -> new CoverFluidRegulator(type, view, side, 0, Integer.MAX_VALUE), ItemStack.EMPTY);
        CoverFluidRegulator cover = (CoverFluidRegulator) definition.createCover(
                mock(CoverableView.class), EnumFacing.NORTH);

        int moved = cover.doKeepExact(Integer.MAX_VALUE, source, destination, fluid -> true, Integer.MAX_VALUE, false);

        assertEquals(852_516_353, moved);
        assertEquals(moved, destination.getFluidAmount());
        assertEquals(Integer.MAX_VALUE, (long) tankA.getFluidAmount() + tankB.getFluidAmount());
    }
}
