package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.api.GTValues;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;

@ExtendWith(HeadlessMteTestExtension.class)
class HatchRunSettingsPersistenceTest {

    private static final ResourceLocation ID = new ResourceLocation("gregtech", "test_run_settings");
    private int dirtyCalls;

    @Test
    void accelerateHatchPersistsOnlyEffectiveChanges() {
        MetaTileEntityAccelerateHatch hatch = new MetaTileEntityAccelerateHatch(ID, GTValues.LV) {
            @Override public void markDirty() { dirtyCalls++; }
        };
        hatch.setCurrentPercentage(100);
        assertEquals(1, dirtyCalls);
        hatch.setCurrentPercentage(101);
        assertEquals(1, dirtyCalls);
        MetaTileEntityAccelerateHatch restored = new MetaTileEntityAccelerateHatch(ID, GTValues.LV);
        restored.readFromNBT(hatch.writeToNBT(new NBTTagCompound()));
        assertEquals(100, restored.getCurrentPercentage());
    }

    @Test
    void overclockHatchPersistsOnlyEffectiveChanges() {
        MetaTileEntityOverclockHatch hatch = new MetaTileEntityOverclockHatch(ID, GTValues.UHV) {
            @Override public void markDirty() { dirtyCalls++; }
        };
        hatch.setCurrentDivisor(2);
        assertEquals(1, dirtyCalls);
        hatch.setCurrentDivisor(1);
        assertEquals(1, dirtyCalls);
        MetaTileEntityOverclockHatch restored = new MetaTileEntityOverclockHatch(ID, GTValues.UHV);
        restored.readFromNBT(hatch.writeToNBT(new NBTTagCompound()));
        assertEquals(2, restored.getCurrentDivisor());
    }

    @Test
    void parallelHatchPersistsOnlyEffectiveChanges() {
        MetaTileEntityParallelHatch hatch = new MetaTileEntityParallelHatch(ID, GTValues.LV) {
            @Override public void markDirty() { dirtyCalls++; }
        };
        hatch.setCurrentParallel(1);
        assertEquals(1, dirtyCalls);
        hatch.setCurrentParallel(0);
        assertEquals(1, dirtyCalls);
        MetaTileEntityParallelHatch restored = new MetaTileEntityParallelHatch(ID, GTValues.LV);
        restored.readFromNBT(hatch.writeToNBT(new NBTTagCompound()));
        assertEquals(1, restored.getCurrentParallel());
    }

    @Test
    void threadHatchPersistsOnlyEffectiveChanges() {
        MetaTileEntityThreadHatch hatch = new MetaTileEntityThreadHatch(ID, GTValues.LV) {
            @Override public void markDirty() { dirtyCalls++; }
        };
        hatch.setCurrentThread(1);
        assertEquals(1, dirtyCalls);
        hatch.setCurrentThread(0);
        assertEquals(1, dirtyCalls);
        MetaTileEntityThreadHatch restored = new MetaTileEntityThreadHatch(ID, GTValues.LV);
        restored.readFromNBT(hatch.writeToNBT(new NBTTagCompound()));
        assertEquals(1, restored.getCurrentThread());
    }
}
