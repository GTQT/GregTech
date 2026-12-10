package gregtech.api.metatileentity;

import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeadlessServerWorld;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class MetaTileEntityHolderValidateTest {

    @Test
    void validateDoesNotFireWhenHolderIsAlreadyValid() {
        TrackingMachine machine = new TrackingMachine();
        MetaTileEntityHolder holder = placedHolder(machine);

        assertTrue(holder.isValid());
        holder.validate();

        assertEquals(0, machine.validateCount);
        assertTrue(holder.isValid());
    }

    @Test
    void validateForwardsOnceAfterInvalidateWithValidHolder() {
        TrackingMachine machine = new TrackingMachine();
        MetaTileEntityHolder holder = placedHolder(machine);

        holder.invalidate();
        assertEquals(1, machine.invalidateCount);
        assertFalse(holder.isValid());

        holder.validate();
        assertEquals(1, machine.validateCount);
        assertTrue(machine.validDuringValidate);
        assertTrue(holder.isValid());

        holder.validate();
        assertEquals(1, machine.validateCount);
    }

    @Test
    void validateClearsInvalidFlagWhenMetaTileEntityIsNull() {
        MetaTileEntityHolder holder = new MetaTileEntityHolder();
        holder.invalidate();
        assertTrue(holder.isInvalid());

        holder.validate();
        assertFalse(holder.isInvalid());
    }

    private static MetaTileEntityHolder placedHolder(MetaTileEntity machine) {
        MetaTileEntityHolder holder = new MetaTileEntityHolder();
        holder.setWorld(new HeadlessServerWorld());
        holder.setPos(BlockPos.ORIGIN);
        holder.setRawMetaTileEntity(machine);
        return holder;
    }

    private static final class TrackingMachine extends MetaTileEntity {

        private int invalidateCount;
        private int validateCount;
        private boolean validDuringValidate;

        private TrackingMachine() {
            super(new ResourceLocation("gregtech", "test_holder_validate_machine"));
        }

        @Override
        public MetaTileEntity createMetaTileEntity(IGregTechTileEntity holder) {
            return new TrackingMachine();
        }

        @Override
        public void invalidate() {
            invalidateCount++;
            super.invalidate();
        }

        @Override
        public void validate() {
            validateCount++;
            validDuringValidate = isValid();
        }
    }
}
