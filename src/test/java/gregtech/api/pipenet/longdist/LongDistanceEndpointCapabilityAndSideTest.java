package gregtech.api.pipenet.longdist;

import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.modules.IModuleManager;
import gregtech.common.metatileentities.storage.MetaTileEntityLongDistanceEndpoint;
import gregtech.common.pipelike.fluidpipe.longdistance.MetaTileEntityLDFluidEndpoint;
import gregtech.common.pipelike.itempipe.longdistance.LDItemPipeType;
import gregtech.common.pipelike.itempipe.longdistance.MetaTileEntityLDItemEndpoint;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LongDistanceEndpointCapabilityAndSideTest {

    private static IModuleManager previousModuleManager;
    private static Fluid testFluid;

    @BeforeAll
    static void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        testFluid = RecipeUnitTestFixtures.testFluid("gt_unit_ld_pipe_water");
    }

    @AfterAll
    static void tearDown() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void endpointTryGetIoHelpersAndOrdinalDecodingGuardInvalidInputs() {
        BlockPos pos = new BlockPos(10, 64, 10);
        AtomicBoolean queriedUnloaded = new AtomicBoolean(false);
        assertNull(ILDEndpoint.tryGet(null, pos));
        assertNull(ILDEndpoint.tryGetLoaded(null, p -> true, p -> null));
        assertNull(ILDEndpoint.tryGetLoaded(pos, p -> false, p -> { queriedUnloaded.set(true); return null; }));
        assertFalse(queriedUnloaded.get());
        assertNull(ILDEndpoint.tryGetLoaded(pos, p -> true, p -> new Object()));
        assertNull(ILDEndpoint.tryGetLoaded(pos, p -> true, p -> Mockito.mock(IGregTechTileEntity.class)));

        ILDEndpoint ep = endpoint(pos, ILDEndpoint.IOType.NONE, EnumFacing.NORTH, true);
        assertFalse(ep.isInput());
        assertFalse(ep.isOutput());
        assertTrue(endpoint(pos, ILDEndpoint.IOType.INPUT, EnumFacing.NORTH, true).isInput());
        assertTrue(endpoint(pos, ILDEndpoint.IOType.OUTPUT, EnumFacing.NORTH, true).isOutput());
        assertFalse(MetaTileEntityLongDistanceEndpoint.isTargetBlockLoaded(ep, pos));
        assertEquals(ILDEndpoint.IOType.INPUT, MetaTileEntityLongDistanceEndpoint.decodeIoType((byte) 1, pos));
        assertEquals(ILDEndpoint.IOType.OUTPUT, MetaTileEntityLongDistanceEndpoint.decodeIoType((byte) 2, pos));
        assertEquals(ILDEndpoint.IOType.NONE, MetaTileEntityLongDistanceEndpoint.decodeIoType((byte) -1, pos));
        assertEquals(ILDEndpoint.IOType.NONE, MetaTileEntityLongDistanceEndpoint.decodeIoType((byte) 3, pos));
    }

    @Test
    void resolveLinkedCapabilityShortCircuitsClientSideWrongFaceNonInputAndBadLinks() {
        IItemHandler fallback = new ItemStackHandler(1);
        Capability<IItemHandler> cap = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
        AtomicBoolean linkQueried = new AtomicBoolean(false);

        assertSame(fallback, MetaTileEntityLongDistanceEndpoint.resolveLinkedCapability(
                false, EnumFacing.NORTH, EnumFacing.NORTH, true, cap,
                () -> { linkQueried.set(true); return null; }, (e, p) -> true, (e, f) -> null,
                MetaTileEntityLDItemEndpoint.ItemHandlerWrapper::new, fallback));
        assertSame(fallback, MetaTileEntityLongDistanceEndpoint.resolveLinkedCapability(
                true, EnumFacing.SOUTH, EnumFacing.NORTH, true, cap,
                () -> { linkQueried.set(true); return null; }, (e, p) -> true, (e, f) -> null,
                MetaTileEntityLDItemEndpoint.ItemHandlerWrapper::new, fallback));
        assertSame(fallback, MetaTileEntityLongDistanceEndpoint.resolveLinkedCapability(
                true, EnumFacing.NORTH, EnumFacing.NORTH, false, cap,
                () -> { linkQueried.set(true); return null; }, (e, p) -> true, (e, f) -> null,
                MetaTileEntityLDItemEndpoint.ItemHandlerWrapper::new, fallback));
        assertFalse(linkQueried.get());

        ILDEndpoint invalidEp = endpoint(BlockPos.ORIGIN, ILDEndpoint.IOType.OUTPUT, EnumFacing.NORTH, false);
        ILDEndpoint nullPosEp = endpoint(null, ILDEndpoint.IOType.OUTPUT, EnumFacing.NORTH, true);
        assertSame(fallback, resolveItem(null, (e, p) -> true, (e, f) -> null, fallback));
        assertSame(fallback, resolveItem(invalidEp, (e, p) -> true, (e, f) -> null, fallback));
        assertSame(fallback, resolveItem(nullPosEp, (e, p) -> true, (e, f) -> null, fallback));
    }

    @Test
    void resolveLinkedCapabilityNeverTouchesNeighborWhenEndpointOrNeighborChunkIsUnloaded() {
        BlockPos outPos = new BlockPos(16, 64, 0);
        ILDEndpoint outEp = endpoint(outPos, ILDEndpoint.IOType.OUTPUT, EnumFacing.EAST, true);
        IItemHandler fallback = new ItemStackHandler(1);
        AtomicBoolean neighborTouched = new AtomicBoolean(false);

        assertSame(fallback, resolveItem(outEp, (e, p) -> false,
                (e, f) -> { neighborTouched.set(true); return null; }, fallback));
        assertSame(fallback, resolveItem(outEp, (e, p) -> p.equals(outPos),
                (e, f) -> { neighborTouched.set(true); return null; }, fallback));
        assertFalse(neighborTouched.get());

        ICapabilityProvider emptyNeighbor = Mockito.mock(ICapabilityProvider.class);
        assertSame(fallback, resolveItem(outEp, (e, p) -> true, (e, f) -> null, fallback));
        assertSame(fallback, resolveItem(outEp, (e, p) -> true, (e, f) -> emptyNeighbor, fallback));
    }

    @Test
    void wrappedFluidAndItemCapabilitiesAllowInsertionAndBlockReverseExtraction() {
        BlockPos outPos = new BlockPos(32, 64, 0);
        ILDEndpoint outEp = endpoint(outPos, ILDEndpoint.IOType.OUTPUT, EnumFacing.NORTH, true);
        ItemStackHandler targetInv = new ItemStackHandler(1);
        ICapabilityProvider itemProvider = Mockito.mock(ICapabilityProvider.class);
        Mockito.when(itemProvider.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.NORTH)).thenReturn(targetInv);
        IItemHandler itemWrapper = resolveItem(outEp, (e, p) -> true, (e, f) -> itemProvider, new ItemStackHandler(1));
        assertTrue(itemWrapper.insertItem(0, new ItemStack(Items.IRON_INGOT, 4), false).isEmpty());
        assertEquals(4, targetInv.getStackInSlot(0).getCount());
        assertTrue(itemWrapper.extractItem(0, 4, false).isEmpty());

        FluidTank targetTank = new FluidTank(4000);
        ICapabilityProvider fluidProvider = Mockito.mock(ICapabilityProvider.class);
        Mockito.when(fluidProvider.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, EnumFacing.NORTH)).thenReturn(targetTank);
        IFluidHandler fluidWrapper = MetaTileEntityLongDistanceEndpoint.resolveLinkedCapability(
                true, EnumFacing.NORTH, EnumFacing.NORTH, true,
                CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, () -> outEp, (e, p) -> true, (e, f) -> fluidProvider,
                MetaTileEntityLDFluidEndpoint.FluidHandlerWrapper::new, new FluidTank(0));
        assertEquals(1000, fluidWrapper.fill(new FluidStack(testFluid, 1000), true));
        assertNull(fluidWrapper.drain(1000, true));
        assertNull(fluidWrapper.drain(new FluidStack(testFluid, 1000), true));
    }

    @Test
    void clientOnlyRenderAndTooltipMethodsAreAnnotatedWithSideOnlyClient() throws NoSuchMethodException {
        assertSideOnlyClient(MetaTileEntityLDFluidEndpoint.class.getDeclaredMethod(
                "renderMetaTileEntity", CCRenderState.class, Matrix4.class, IVertexOperation[].class));
        assertSideOnlyClient(MetaTileEntityLDItemEndpoint.class.getDeclaredMethod(
                "renderMetaTileEntity", CCRenderState.class, Matrix4.class, IVertexOperation[].class));
        assertSideOnlyClient(MetaTileEntityLongDistanceEndpoint.class.getDeclaredMethod(
                "addInformation", ItemStack.class, World.class, List.class, boolean.class));
        assertSideOnlyClient(MetaTileEntityLongDistanceEndpoint.class.getDeclaredMethod(
                "addToolUsages", ItemStack.class, World.class, List.class, boolean.class));
        assertSideOnlyClient(BlockLongDistancePipe.class.getDeclaredMethod(
                "addInformation", ItemStack.class, World.class, List.class, ITooltipFlag.class));
    }

    private static ILDEndpoint endpoint(BlockPos pos, ILDEndpoint.IOType io, EnumFacing front, boolean valid) {
        ILDEndpoint ep = Mockito.mock(ILDEndpoint.class);
        Mockito.when(ep.pos()).thenReturn(pos);
        Mockito.when(ep.getIoType()).thenReturn(io);
        Mockito.when(ep.isInput()).thenCallRealMethod();
        Mockito.when(ep.isOutput()).thenCallRealMethod();
        Mockito.when(ep.getPipeType()).thenReturn(LDItemPipeType.INSTANCE);
        Mockito.when(ep.getFrontFacing()).thenReturn(front);
        Mockito.when(ep.getOutputFacing()).thenReturn(front.getOpposite());
        Mockito.when(ep.isValid()).thenReturn(valid);
        return ep;
    }

    private static IItemHandler resolveItem(
            ILDEndpoint outEp, BiPredicate<ILDEndpoint, BlockPos> loadedCheck,
            BiFunction<ILDEndpoint, EnumFacing, ICapabilityProvider> neighborLookup, IItemHandler fallback) {
        return MetaTileEntityLongDistanceEndpoint.resolveLinkedCapability(
                true, EnumFacing.NORTH, EnumFacing.NORTH, true,
                CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, () -> outEp,
                loadedCheck, neighborLookup, MetaTileEntityLDItemEndpoint.ItemHandlerWrapper::new, fallback);
    }

    private static void assertSideOnlyClient(Method method) {
        SideOnly sideOnly = method.getAnnotation(SideOnly.class);
        assertNotNull(sideOnly, () -> "Missing @SideOnly on " + method);
        assertEquals(Side.CLIENT, sideOnly.value());
    }
}
