package gregtech.common.metatileentities.converter;

import gregtech.api.GTValues;
import gregtech.api.capability.IEnergyContainer;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeadlessServerWorld;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConverterEnergyDirectionTest {

    @RegisterExtension
    static final HeadlessMteTestExtension HEADLESS = new HeadlessMteTestExtension();

    @Test
    void feToEuOutputsOnlyOnFrontFacingAndRejectsNullSide() {
        TestConverter converter = new TestConverter();
        converter.trait().setFeToEu(true);
        IEnergyContainer eu = converter.trait().getEnergyEUContainer();
        EnumFacing front = converter.getFrontFacing();

        assertTrue(eu.outputsEnergy(front));
        assertFalse(eu.outputsEnergy(null));
        assertFalse(eu.inputsEnergy(null));
        for (EnumFacing side : EnumFacing.VALUES) {
            assertFalse(eu.inputsEnergy(side));
            assertEquals(side == front, eu.outputsEnergy(side));
        }
    }

    @Test
    void euToFeNeverOutputsAndInputsOnlyOnNonFrontFacings() {
        TestConverter converter = new TestConverter();
        converter.trait().setFeToEu(false);
        IEnergyContainer eu = converter.trait().getEnergyEUContainer();
        EnumFacing front = converter.getFrontFacing();

        assertFalse(eu.outputsEnergy(null));
        for (EnumFacing side : EnumFacing.VALUES) {
            assertFalse(eu.outputsEnergy(side));
            assertEquals(side != front, eu.inputsEnergy(side));
        }
    }

    private static final class TestConverter extends MetaTileEntityConverter {

        private final World world = new HeadlessServerWorld();

        private TestConverter() {
            super(new ResourceLocation("gregtech", "test_converter_direction"), GTValues.LV, 1);
        }

        private ConverterTrait trait() {
            return converterTrait;
        }

        @Override
        public World getWorld() {
            return world;
        }
    }
}
