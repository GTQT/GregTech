package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.common.metatileentities.steam.multiblockpart.MetaTileEntitySteamFluidHatch;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeadlessServerWorld;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fml.relauncher.CoreModManager;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import com.cleanroommc.modularui.utils.fakeworld.DummyWorld;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.lang.reflect.Field;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

@Isolated
@ExtendWith(HeadlessMteTestExtension.class)
class FluidHatchDirtyTrackingTest {

    private int dirtyCount;

    private static Stream<Arguments> variants() {
        return Stream.of(Arguments.of(false, false), Arguments.of(false, true),
                Arguments.of(true, false), Arguments.of(true, true));
    }

    private MetaTileEntityFluidHatch hatch(boolean steam, boolean export) {
        ResourceLocation id = new ResourceLocation("gregtech", "test_dirty_hatch");
        MetaTileEntityFluidHatch hatch;
        if (steam) {
            hatch = new MetaTileEntitySteamFluidHatch(id, export) {
                @Override
                public void markDirty() {
                    super.markDirty();
                    dirtyCount++;
                }
            };
        } else {
            hatch = new MetaTileEntityFluidHatch(id, 1, export) {
                @Override
                public void markDirty() {
                    super.markDirty();
                    dirtyCount++;
                }
            };
        }
        dirtyCount = 0;
        return hatch;
    }

    private static World modularPreview() throws IllegalAccessException {
        // Without LaunchWrapper, DummyWorld looks up the SRG light field in a deobfuscated World.
        Field deobfuscated = ReflectionHelper.findField(CoreModManager.class, "deobfuscatedEnvironment", null);
        boolean previous = deobfuscated.getBoolean(null);
        try {
            deobfuscated.setBoolean(null, true);
            return DummyWorld.INSTANCE;
        } finally {
            deobfuscated.setBoolean(null, previous);
        }
    }

    static Stream<Arguments> worlds() throws IllegalAccessException {
        return Stream.of(Arguments.of(new QueuedUnloadTestWorld(true), 0),
                Arguments.of(modularPreview(), 0), Arguments.of(new HeadlessServerWorld(), 1));
    }

    @ParameterizedTest
    @MethodSource("worlds")
    void onlyLogicalServerTransfersDirtyAnAttachedHatch(World world, int perTransfer) {
        MetaTileEntityFluidHatch hatch = hatch(false, false);
        QueuedUnloadTestWorld.TestHolder holder = new QueuedUnloadTestWorld.TestHolder();
        holder.setWorld(world);
        holder.replace(hatch);
        assertSame(world, hatch.getWorld());
        assertEquals(1000, hatch.fluidTank.fill(new FluidStack(FluidRegistry.WATER, 1000), true));
        assertEquals(perTransfer, dirtyCount);
        FluidStack drained = hatch.fluidTank.drain(1000, true);
        assertNotNull(drained);
        assertEquals(1000, drained.amount);
        assertEquals(2 * perTransfer, dirtyCount);
    }

    @ParameterizedTest
    @MethodSource("variants")
    void transfersThroughTheHandlerAndTankDirtyOnceEach(boolean steam, boolean export) {
        MetaTileEntityFluidHatch hatch = hatch(steam, export);
        IFluidHandler handler = export ? hatch.getExportFluids() : hatch.getImportFluids();
        assertEquals(1000, handler.fill(new FluidStack(FluidRegistry.WATER, 1000), true));
        assertEquals(1, dirtyCount);
        FluidStack partial = hatch.fluidTank.drain(new FluidStack(FluidRegistry.WATER, 250), true);
        assertNotNull(partial);
        assertEquals(250, partial.amount);
        assertEquals(2, dirtyCount);
        FluidStack rest = handler.drain(1000, true);
        assertNotNull(rest);
        assertEquals(750, rest.amount);
        assertEquals(3, dirtyCount);
        assertNull(hatch.fluidTank.getFluid());
    }

    @ParameterizedTest
    @MethodSource("variants")
    void simulationDoesNotChangeContentsOrDirtyTheHatch(boolean steam, boolean export) {
        FluidTank tank = hatch(steam, export).fluidTank;
        FluidStack water = new FluidStack(FluidRegistry.WATER, 1000);
        assertEquals(1000, tank.fill(water, false));
        assertNull(tank.getFluid());
        assertEquals(0, dirtyCount);
        assertEquals(1000, tank.fill(water, true));
        assertEquals(1, dirtyCount);
        assertNotNull(tank.drain(500, false));
        assertNotNull(tank.drain(water, false));
        assertEquals(1000, tank.fill(water, false));
        assertEquals(1000, tank.getFluidAmount());
        assertEquals(1, dirtyCount);
    }

    @ParameterizedTest
    @MethodSource("variants")
    void fullTankAndRejectedTransfersDoNotDirtyTheHatch(boolean steam, boolean export) {
        FluidTank tank = hatch(steam, export).fluidTank;
        assertNull(tank.drain(1000, true));
        assertEquals(0, tank.fill(null, true));
        assertEquals(0, tank.fill(new FluidStack(FluidRegistry.WATER, 0), true));
        assertEquals(0, dirtyCount);
        int capacity = tank.getCapacity();
        assertEquals(capacity, tank.fill(new FluidStack(FluidRegistry.WATER, capacity), true));
        assertEquals(1, dirtyCount);
        assertEquals(0, tank.fill(new FluidStack(FluidRegistry.WATER, 1), true));
        assertEquals(0, tank.fill(new FluidStack(FluidRegistry.LAVA, 1), true));
        assertNull(tank.drain(0, true));
        assertEquals(capacity, tank.getFluidAmount());
        assertEquals(1, dirtyCount);
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void lockedExportRejectsNullWithoutChangingItsFilter(boolean steam) {
        MetaTileEntityFluidHatch hatch = hatch(steam, true);
        NBTTagCompound data = hatch.writeToNBT(new NBTTagCompound());
        data.setBoolean("IsLocked", true);
        data.setTag("LockedFluid", new FluidStack(FluidRegistry.WATER, 1).writeToNBT(new NBTTagCompound()));
        hatch.readFromNBT(data);
        assertFalse(hatch.fluidTank.test(null));
        assertEquals(0, hatch.fluidTank.fill(null, false));
        assertEquals(0, hatch.fluidTank.fill(null, true));
        assertEquals(0, hatch.fluidTank.fill(new FluidStack(FluidRegistry.LAVA, 1), true));
        assertEquals(1, hatch.fluidTank.fill(new FluidStack(FluidRegistry.WATER, 1), false));
        assertNull(hatch.fluidTank.getFluid());
        assertEquals(0, dirtyCount);
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void emptyExportLockOnlyBindsOnTheFirstCommittedFill(boolean steam) {
        MetaTileEntityFluidHatch hatch = hatch(steam, true);
        NBTTagCompound data = hatch.writeToNBT(new NBTTagCompound());
        data.setBoolean("IsLocked", true);
        hatch.readFromNBT(data);
        assertEquals(0, hatch.fluidTank.fill(null, true));
        assertEquals(0, hatch.fluidTank.fill(new FluidStack(FluidRegistry.LAVA, 0), true));
        assertEquals(1000, hatch.fluidTank.fill(new FluidStack(FluidRegistry.LAVA, 1000), false));
        assertNull(hatch.getLockedFluid());
        assertEquals(0, dirtyCount);
        assertEquals(1000, hatch.fluidTank.fill(new FluidStack(FluidRegistry.WATER, 1000), true));
        FluidStack lock = hatch.getLockedFluid();
        assertNotNull(lock);
        assertSame(FluidRegistry.WATER, lock.getFluid());
        assertEquals(1, lock.amount);
        assertEquals(1, dirtyCount);
    }
}
