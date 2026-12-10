package gregtech.common.metatileentities.converter;

import gregtech.api.GTValues;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.impl.EnergyContainerHandler;
import gregtech.common.ConfigHolder;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeadlessServerWorld;

import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.energy.IEnergyStorage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EnergyDirtyTrackingTest {

    @RegisterExtension
    static final HeadlessMteTestExtension HEADLESS = new HeadlessMteTestExtension();

    @Test
    void converterMarksDirtyOnlyWhenEuPacketsChangeStoredEnergy() {
        DirtyTrackingConverter converter = new DirtyTrackingConverter();
        ConverterTrait trait = converter.trait();
        trait.setFeToEu(false);
        IEnergyContainer container = trait.getEnergyEUContainer();
        long voltage = trait.getVoltage();

        assertEquals(0L, container.acceptEnergyFromNetwork(converter.getFrontFacing(), voltage, 1L));
        assertEquals(0, converter.dirtyCount);
        assertEquals(1L, container.acceptEnergyFromNetwork(converter.getFrontFacing().getOpposite(), voltage, 1L));
        assertEquals(voltage, container.getEnergyStored());
        assertEquals(1, converter.dirtyCount);
        assertEquals(0L, container.acceptEnergyFromNetwork(converter.getFrontFacing().getOpposite(), voltage, 1L));
        assertEquals(1, converter.dirtyCount);
    }

    @Test
    void converterMarksDirtyOnlyWhenFeIsReceivedWithoutSimulation() {
        DirtyTrackingConverter converter = new DirtyTrackingConverter();
        IEnergyStorage fe = converter.trait().getEnergyFEContainer();
        IEnergyContainer eu = converter.trait().getEnergyEUContainer();
        int ratio = ConfigHolder.compat.energy.feToEuRatio;

        assertEquals(ratio, fe.receiveEnergy(ratio, true));
        assertEquals(0, converter.dirtyCount);
        assertEquals(0L, eu.getEnergyStored());
        assertEquals(0, fe.receiveEnergy(ratio - 1, false));
        assertEquals(0, converter.dirtyCount);
        assertEquals(0L, eu.getEnergyStored());

        assertEquals(ratio, fe.receiveEnergy(ratio, false));
        assertEquals(1, converter.dirtyCount);
        assertEquals(1L, eu.getEnergyStored());
    }

    @Test
    void handlerMarksDirtyOnlyWhenEnergyChangesWithinCapacity() {
        DirtyTrackingConverter owner = new DirtyTrackingConverter();
        EnergyContainerHandler handler = EnergyContainerHandler.receiverContainer(owner, 32L, 32L, 1L);

        assertEquals(0L, handler.changeEnergy(-1L));
        assertEquals(0L, handler.getEnergyStored());
        assertEquals(0, owner.dirtyCount);

        assertEquals(32L, handler.changeEnergy(32L));
        assertEquals(1, owner.dirtyCount);
        assertEquals(0L, handler.changeEnergy(1L));
        assertEquals(32L, handler.getEnergyStored());
        assertEquals(1, owner.dirtyCount);
    }

    private static final class DirtyTrackingConverter extends MetaTileEntityConverter {

        private final World world = new HeadlessServerWorld();
        private int dirtyCount;

        private DirtyTrackingConverter() {
            super(new ResourceLocation("gregtech", "test_energy_dirty_tracking"), GTValues.LV, 1);
        }

        private ConverterTrait trait() {
            return converterTrait;
        }

        @Override
        public World getWorld() {
            return world;
        }

        @Override
        public void markDirty() {
            dirtyCount++;
        }
    }
}
