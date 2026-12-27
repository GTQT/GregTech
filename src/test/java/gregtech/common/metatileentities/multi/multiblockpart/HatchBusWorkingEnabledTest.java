package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.IControllable;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.common.metatileentities.steam.multiblockpart.MetaTileEntitySteamItemBus;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants;

import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Isolated
@ExtendWith(HeadlessMteTestExtension.class)
class HatchBusWorkingEnabledTest {

    private static final ResourceLocation ID = new ResourceLocation("gregtech", "test_working_enabled");

    private static final class CountingHolder extends MetaTileEntityHolder {

        private int dirtyCount;

        CountingHolder(World world, MetaTileEntity machine) {
            if (world != null) setWorld(world);
            setRawMetaTileEntity(machine);
        }

        @Override
        public void markAsDirty() {
            dirtyCount++;
        }
    }

    private static Stream<MetaTileEntity> machines() {
        Stream<MetaTileEntity> directional = Stream.of(false, true).flatMap(export -> Stream.of(
                new MetaTileEntityItemBus(ID, 1, export),
                new MetaTileEntityHugeItemBus(ID, 1, export, 4),
                new MetaTileEntityFluidHatch(ID, 1, export),
                new MetaTileEntityMultiFluidHatch(ID, 1, 4, export),
                new MetaTileEntityDualHatch(ID, 1, export),
                new MetaTileEntityHugeDualHatch(ID, 1, export, 4),
                new MetaTileEntitySteamItemBus(ID, export)));
        return Stream.concat(directional, Stream.of(
                new MetaTileEntityComplexDualHatch(ID, 1),
                new MetaTileEntityMoldItemBus(ID, 1)));
    }

    private static Stream<Arguments> nonServerCases() throws IllegalAccessException {
        Stream<World> clientAndPreview = FluidHatchDirtyTrackingTest.worlds()
                .filter(row -> (int) row.get()[1] == 0)
                .map(row -> (World) row.get()[0]);
        return Stream.concat(Stream.of((World) null), clientAndPreview)
                .flatMap(world -> machines().map(machine -> Arguments.of(machine, world)));
    }

    @ParameterizedTest
    @MethodSource("machines")
    void serverMarksAndSendsExactlyOnceForEachChange(MetaTileEntity machine) {
        CountingHolder holder = new CountingHolder(new QueuedUnloadTestWorld(), machine);
        IControllable control = (IControllable) machine;
        assertTrue(control.isWorkingEnabled());
        control.setWorkingEnabled(true);
        assertEquals(0, holder.dirtyCount);
        assertNull(holder.getUpdatePacket());

        control.setWorkingEnabled(false);
        assertFalse(control.isWorkingEnabled());
        assertEquals(1, holder.dirtyCount);
        assertUpdate(holder, false);
        control.setWorkingEnabled(false);
        assertEquals(1, holder.dirtyCount);
        assertNull(holder.getUpdatePacket());

        control.setWorkingEnabled(true);
        assertTrue(control.isWorkingEnabled());
        assertEquals(2, holder.dirtyCount);
        assertUpdate(holder, true);
    }

    private static void assertUpdate(CountingHolder holder, boolean enabled) {
        SPacketUpdateTileEntity packet = holder.getUpdatePacket();
        assertNotNull(packet);
        NBTTagList updates = packet.getNbtCompound().getTagList("d", Constants.NBT.TAG_COMPOUND);
        assertEquals(1, updates.tagCount());
        String key = Integer.toString(GregtechDataCodes.WORKING_ENABLED);
        assertArrayEquals(new byte[] { (byte) (enabled ? 1 : 0) }, updates.getCompoundTagAt(0).getByteArray(key));
    }

    @ParameterizedTest
    @MethodSource("nonServerCases")
    void detachedClientAndPreviewTogglesOnlyUpdateLocalState(MetaTileEntity machine, World world) {
        CountingHolder holder = new CountingHolder(world, machine);
        assertSame(world, machine.getWorld());
        IControllable control = (IControllable) machine;
        control.setWorkingEnabled(false);
        assertFalse(control.isWorkingEnabled());
        control.setWorkingEnabled(true);
        assertTrue(control.isWorkingEnabled());
        assertEquals(0, holder.dirtyCount);
        assertNull(holder.getUpdatePacket());
    }

    @ParameterizedTest
    @MethodSource("machines")
    void savedToggleOverridesTheOppositeStateOnReload(MetaTileEntity machine) {
        IControllable control = (IControllable) machine;
        for (boolean enabled : new boolean[] { false, true }) {
            control.setWorkingEnabled(enabled);
            NBTTagCompound saved = machine.writeToNBT(new NBTTagCompound());
            assertTrue(saved.hasKey("workingEnabled", Constants.NBT.TAG_BYTE));
            assertEquals(enabled, saved.getBoolean("workingEnabled"));
            MetaTileEntity restored = machine.createMetaTileEntity(null);
            IControllable restoredControl = (IControllable) restored;
            restoredControl.setWorkingEnabled(!enabled);
            restored.readFromNBT(saved);
            assertEquals(enabled, restoredControl.isWorkingEnabled());
        }
    }

    @ParameterizedTest
    @MethodSource("machines")
    void missingKeyKeepsTheOriginalPerMachineDefaults(MetaTileEntity machine) {
        NBTTagCompound saved = machine.writeToNBT(new NBTTagCompound());
        saved.removeTag("workingEnabled");
        IControllable control = (IControllable) machine;
        boolean missingMeansOff = machine instanceof MetaTileEntityDualHatch ||
                machine instanceof MetaTileEntityHugeDualHatch;
        machine.readFromNBT(saved);
        assertEquals(!missingMeansOff, control.isWorkingEnabled());
        control.setWorkingEnabled(false);
        machine.readFromNBT(saved);
        assertFalse(control.isWorkingEnabled());
    }
}
