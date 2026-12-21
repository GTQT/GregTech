package gregtech.api.block.machines;

import gregtech.api.GTValues;
import gregtech.api.pipenet.tile.IPipeTile;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MachineItemBlockHelperTest {

    @Test
    void validateAdditionalCreativeTabRejectsNullAndRedundantTabs() {
        CreativeTabs machines = CreativeTabs.REDSTONE;
        CreativeTabs search = CreativeTabs.SEARCH;
        CreativeTabs custom = CreativeTabs.MISC;

        assertThrows(NullPointerException.class,
                () -> MachineItemBlockHelper.validateAdditionalCreativeTab(null, machines, search));
        IllegalArgumentException machineEx = assertThrows(IllegalArgumentException.class,
                () -> MachineItemBlockHelper.validateAdditionalCreativeTab(machines, machines, search));
        IllegalArgumentException searchEx = assertThrows(IllegalArgumentException.class,
                () -> MachineItemBlockHelper.validateAdditionalCreativeTab(search, machines, search));

        assertTrue(machineEx.getMessage().contains(machines.tabLabel));
        assertTrue(searchEx.getMessage().contains(search.tabLabel));
        MachineItemBlockHelper.validateAdditionalCreativeTab(custom, machines, search);
    }

    @Test
    void buildCreativeTabsAppendsPrimaryTabAfterAdditionalTabs() {
        Set<CreativeTabs> empty = Collections.emptySet();
        assertArrayEquals(new CreativeTabs[] { CreativeTabs.REDSTONE },
                MachineItemBlockHelper.buildCreativeTabs(empty, CreativeTabs.REDSTONE));

        Set<CreativeTabs> additional = new LinkedHashSet<>();
        additional.add(CreativeTabs.MISC);
        additional.add(CreativeTabs.TOOLS);
        assertArrayEquals(new CreativeTabs[] { CreativeTabs.MISC, CreativeTabs.TOOLS, CreativeTabs.REDSTONE },
                MachineItemBlockHelper.buildCreativeTabs(additional, CreativeTabs.REDSTONE));
    }

    @Test
    void resolveClickedPipePosAndConnectPipeIfAllowedRespectNeighborRules() {
        BlockPos placed = new BlockPos(10, 64, 20);
        assertEquals(new BlockPos(9, 64, 20),
                MachineItemBlockHelper.resolveClickedPipePos(placed, EnumFacing.EAST));
        assertEquals(new BlockPos(10, 63, 20),
                MachineItemBlockHelper.resolveClickedPipePos(placed, EnumFacing.UP));

        assertFalse(MachineItemBlockHelper.connectPipeIfAllowed(null, EnumFacing.NORTH));

        IPipeTile<?, ?> blockedPipe = Mockito.mock(IPipeTile.class);
        Mockito.when(blockedPipe.canConnectToNeighbor(EnumFacing.NORTH)).thenReturn(false);
        assertFalse(MachineItemBlockHelper.connectPipeIfAllowed(blockedPipe, EnumFacing.NORTH));
        Mockito.verify(blockedPipe).onNeighborChanged(EnumFacing.NORTH);

        IPipeTile<?, ?> openPipe = Mockito.mock(IPipeTile.class);
        Mockito.when(openPipe.canConnectToNeighbor(EnumFacing.SOUTH)).thenReturn(true);
        assertTrue(MachineItemBlockHelper.connectPipeIfAllowed(openPipe, EnumFacing.SOUTH));
        Mockito.verify(openPipe).onNeighborChanged(EnumFacing.SOUTH);
        Mockito.verify(openPipe).setConnection(EnumFacing.SOUTH, true, false);
    }

    @Test
    void hasMultipleDistinctFluidsAndContainerCheckHandleNullEmptyAndSameFluid() {
        Fluid water = RecipeUnitTestFixtures.testFluid("mib_test_water");
        Fluid emptyOil = RecipeUnitTestFixtures.testFluid("mib_test_zero_oil");
        IFluidHandlerItem nullProps = Mockito.mock(IFluidHandlerItem.class);
        Mockito.when(nullProps.getTankProperties()).thenReturn(null);
        assertFalse(MachineItemBlockHelper.hasFluidContainerItem(null));
        assertTrue(MachineItemBlockHelper.hasFluidContainerItem(nullProps));

        IFluidTankProperties emptyProp = tankProp(null);
        IFluidTankProperties zeroProp = tankProp(new FluidStack(emptyOil, 0));
        IFluidTankProperties waterA = tankProp(new FluidStack(water, 500));
        IFluidTankProperties waterB = tankProp(new FluidStack(water, 1000));
        IFluidHandlerItem sameFluid = Mockito.mock(IFluidHandlerItem.class);
        Mockito.when(sameFluid.getTankProperties())
                .thenReturn(new IFluidTankProperties[] { emptyProp, zeroProp, waterA, waterB });

        assertFalse(MachineItemBlockHelper.hasMultipleDistinctFluids(sameFluid));
        assertTrue(MachineItemBlockHelper.hasFluidContainerItem(sameFluid));
    }

    @Test
    void hasMultipleDistinctFluidsRejectsContainersWithTwoDifferentFluids() {
        Fluid water = RecipeUnitTestFixtures.testFluid("mib_test_water_2");
        Fluid oil = RecipeUnitTestFixtures.testFluid("mib_test_oil_2");
        IFluidTankProperties tankA = tankProp(new FluidStack(water, 1000));
        IFluidTankProperties tankB = tankProp(new FluidStack(oil, 250));
        IFluidHandlerItem mixed = Mockito.mock(IFluidHandlerItem.class);
        Mockito.when(mixed.getTankProperties()).thenReturn(new IFluidTankProperties[] { tankA, tankB });

        assertTrue(MachineItemBlockHelper.hasMultipleDistinctFluids(mixed));
        assertFalse(MachineItemBlockHelper.hasFluidContainerItem(mixed));
    }

    @Test
    void tryDrainFluidContainerRequiresExactBucketDrainAmount() {
        Fluid water = RecipeUnitTestFixtures.testFluid("mib_test_water_3");
        assertFalse(MachineItemBlockHelper.tryDrainFluidContainer(null));

        IFluidHandlerItem emptyHandler = Mockito.mock(IFluidHandlerItem.class);
        Mockito.when(emptyHandler.drain(MachineItemBlockHelper.CONTAINER_DRAIN_AMOUNT, true)).thenReturn(null);
        assertFalse(MachineItemBlockHelper.tryDrainFluidContainer(emptyHandler));

        FluidStack partial = new FluidStack(water, 999);
        IFluidHandlerItem partialHandler = Mockito.mock(IFluidHandlerItem.class);
        Mockito.when(partialHandler.drain(MachineItemBlockHelper.CONTAINER_DRAIN_AMOUNT, true)).thenReturn(partial);
        assertFalse(MachineItemBlockHelper.tryDrainFluidContainer(partialHandler));

        FluidStack full = new FluidStack(water, 1000);
        IFluidHandlerItem fullHandler = Mockito.mock(IFluidHandlerItem.class);
        Mockito.when(fullHandler.drain(MachineItemBlockHelper.CONTAINER_DRAIN_AMOUNT, true)).thenReturn(full);
        assertTrue(MachineItemBlockHelper.tryDrainFluidContainer(fullHandler));
    }

    @Test
    void creatorModIdTooltipKeysAndDebugFormattingWork() {
        assertEquals(GTValues.MODID, MachineItemBlockHelper.resolveCreatorModId(null));
        assertEquals("gtqtcore",
                MachineItemBlockHelper.resolveCreatorModId(new ResourceLocation("gtqtcore", "test_mte")));

        assertEquals("gregtech.machine.lathe.lv.tooltip",
                MachineItemBlockHelper.buildTooltipKey("gregtech.machine.lathe.lv"));
        assertFalse(MachineItemBlockHelper.shouldCheckTierlessTooltip("a.tooltip", null));
        assertFalse(MachineItemBlockHelper.shouldCheckTierlessTooltip("a.tooltip", "a.tooltip"));
        assertTrue(MachineItemBlockHelper.shouldCheckTierlessTooltip("a.lv.tooltip", "a.tooltip"));

        assertEquals("MetaTileEntity Id: gregtech:macerator.lv",
                MachineItemBlockHelper.formatDebugMetaTileEntityId(
                        new ResourceLocation("gregtech", "macerator.lv")));
    }

    private static IFluidTankProperties tankProp(FluidStack contents) {
        IFluidTankProperties prop = Mockito.mock(IFluidTankProperties.class);
        Mockito.when(prop.getContents()).thenReturn(contents);
        return prop;
    }
}
