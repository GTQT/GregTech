package gregtech.common.pipelike.fluidpipe.net;

import gregtech.api.GregTechAPI;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.FluidPipeProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.util.GTTransferUtils;
import gregtech.common.covers.CoverFluidRegulator;
import gregtech.common.covers.TransferMode;
import gregtech.common.pipelike.fluidpipe.tile.TileEntityFluidPipeTickable;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PipeTankListOverheatFillTest {

    private static IModuleManager previousModuleManager;
    private static MarkerMaterialRegistry previousMarkerRegistry;
    private static Material previousStone;
    private static Fluid hotLava;

    @BeforeAll
    static void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        previousMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        previousStone = Materials.Stone;
        if (Materials.Stone == null) {
            Materials.Stone = MarkerMaterials.Empty;
        }
        hotLava = RecipeUnitTestFixtures.testFluid("gt_unit_overheat_lava");
        hotLava.setTemperature(1300);
    }

    @AfterAll
    static void tearDown() {
        Materials.Stone = previousStone;
        GregTechAPI.markerMaterialRegistry = previousMarkerRegistry;
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    private static PipeTankList createOverheatingEmptyPipe(FluidTank pipeTank) {
        FluidPipeProperties props = new FluidPipeProperties(370, 3600, false, false, false, false);
        TileEntityFluidPipeTickable pipe = new TileEntityFluidPipeTickable() {
            @Override public boolean isFaceBlocked(EnumFacing side) { return false; }
            @Override public int getCapacityPerTank() { return 7200; }
            @Override public FluidPipeProperties getNodeData() { return props; }
            @Override public void receivedFrom(EnumFacing facing) {}
            @Override public void destroyPipe(FluidStack stack, boolean isBurning, boolean isLeaking,
                                              boolean isCorroding, boolean isShattering, boolean isMelting) {
                if (isBurning) {
                    stack.amount = Math.max(0, stack.amount / 4);
                }
            }
        };
        return new PipeTankList(pipe, EnumFacing.NORTH, pipeTank);
    }

    @Test
    void emptyPipeFirstFillOverheatReturnsReceivedAmountNotPostDestroyAmount() {
        FluidTank pipeTank = new FluidTank(7200);
        PipeTankList pipeList = createOverheatingEmptyPipe(pipeTank);

        int accepted = pipeList.fill(new FluidStack(hotLava, 1000), true);

        assertEquals(1000, accepted);
        assertEquals(250, pipeTank.getFluidAmount());
    }

    @Test
    void transferFluidsDoesNotRollBackOverheatDestroyedFluidIntoSource() {
        FluidTank source = new FluidTank(new FluidStack(hotLava, 1000), 4000);
        FluidTank pipeTank = new FluidTank(7200);
        PipeTankList pipeList = createOverheatingEmptyPipe(pipeTank);

        int moved = GTTransferUtils.transferFluids(source, pipeList, 1000);

        assertEquals(1000, moved);
        assertEquals(0, source.getFluidAmount());
        assertEquals(250, pipeTank.getFluidAmount());
    }

    @Test
    void regulatorUpdateDeductsFullReceivedAmountWithoutRollbackOnPipeOverheat() {
        FluidTank source = new FluidTank(new FluidStack(hotLava, 2000), 4000);
        FluidTank pipeTank = new FluidTank(7200);
        PipeTankList pipeList = createOverheatingEmptyPipe(pipeTank);
        CoverableView view = Mockito.mock(CoverableView.class);
        Mockito.when(view.getOffsetTimer()).thenReturn(1L);
        CoverDefinition def = new CoverDefinition(
                new ResourceLocation("gregtech", "test_pipe_overheat_reg"),
                (d, v, s) -> null,
                ItemStack.EMPTY);
        CoverFluidRegulator regulator = new CoverFluidRegulator(def, view, EnumFacing.NORTH, 1, 1000) {
            @Override
            protected int doTransferFluids(int transferLimit) {
                return doTransferFluidsInternal(source, pipeList, transferLimit);
            }
        };
        regulator.setTransferMode(TransferMode.TRANSFER_ANY);

        regulator.update();
        regulator.update();

        assertEquals(1000, source.getFluidAmount());
        assertEquals(250, pipeTank.getFluidAmount());
    }
}
