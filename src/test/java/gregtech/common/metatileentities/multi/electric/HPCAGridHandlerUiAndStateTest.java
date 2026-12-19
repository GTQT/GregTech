package gregtech.common.metatileentities.multi.electric;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.drawable.UITexture;
import com.cleanroommc.modularui.drawable.text.LangKey;
import gregtech.api.capability.IHPCAComponentHatch;
import gregtech.api.capability.IHPCAComputationProvider;
import gregtech.api.capability.IHPCACoolantProvider;
import gregtech.api.metatileentity.multiblock.ui.KeyManager;
import gregtech.api.metatileentity.multiblock.ui.Operation;
import gregtech.api.metatileentity.multiblock.ui.UISyncer;
import gregtech.api.mui.GTGuiTextures;
import gregtech.common.metatileentities.multi.electric.MetaTileEntityHPCA.HPCAGridHandler;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HPCAGridHandlerUiAndStateTest {

    @Test
    void onStructureFormPartitionsComponentsAndClearRemovesThem() {
        HPCAGridHandler handler = new HPCAGridHandler(null);
        IHPCAComputationProvider comp = mock(IHPCAComputationProvider.class);
        when(comp.getCWUPerTick()).thenReturn(16);
        when(comp.getCoolingPerTick()).thenReturn(12);
        IHPCAComponentHatch bridge = mock(IHPCAComponentHatch.class);
        when(bridge.isBridge()).thenReturn(true);

        handler.onStructureForm(Collections.singletonList(coolant(false, 4, 0)));
        assertFalse(handler.hasHPCABridge());
        assertFalse(handler.hasActiveCoolers());
        handler.onStructureForm(Arrays.asList(comp, coolant(false, 4, 0), coolant(true, 10, 32), bridge));
        assertTrue(handler.hasHPCABridge() && handler.hasActiveCoolers());
        assertEquals(16, handler.getMaxCWUt());
        assertEquals(14, handler.getMaxCoolingAmount());
        assertEquals(12, handler.getMaxCoolingDemand());
        assertEquals(32, handler.getMaxCoolantDemand());
        handler.clearClientComponents();
        assertSame(GTGuiTextures.BLANK_TRANSPARENT, handler.getComponentTexture(0));
    }

    @Test
    void reFormResetsAllocatedComputationAndComponentSets() {
        HPCAGridHandler handler = new HPCAGridHandler(null);
        IHPCAComputationProvider comp = mock(IHPCAComputationProvider.class);
        when(comp.getCWUPerTick()).thenReturn(16);
        IHPCAComponentHatch bridge = mock(IHPCAComponentHatch.class);
        when(bridge.isBridge()).thenReturn(true);

        handler.onStructureForm(Arrays.asList(comp, coolant(true, 10, 32), bridge));
        assertEquals(10, handler.allocateCWUt(10, false));
        handler.onStructureForm(Collections.emptyList());
        assertEquals(0, handler.getAllocatedCWUt());
        assertEquals(0, handler.getMaxCWUt());
        assertEquals(0, handler.getMaxCoolantDemand());
        assertFalse(handler.hasHPCABridge());
        assertFalse(handler.hasActiveCoolers());
    }

    @Test
    void componentTextureAndKeyResolvePresentAndOutOfBoundsSlots() {
        HPCAGridHandler handler = new HPCAGridHandler(null);
        UITexture icon = mock(UITexture.class);
        IHPCAComponentHatch comp = mock(IHPCAComponentHatch.class);
        when(comp.getComponentIcon()).thenReturn(icon);
        when(comp.getTileName()).thenReturn("hpca.test.tile");
        handler.onStructureForm(Collections.singletonList(comp));

        assertSame(icon, handler.getComponentTexture(0));
        assertSame(GTGuiTextures.BLANK_TRANSPARENT, handler.getComponentTexture(1));
        assertSame(IKey.EMPTY, handler.getComponentKey(1));
        IKey presentKey = handler.getComponentKey(0);
        assertTrue(presentKey instanceof LangKey);
        assertEquals("hpca.test.tile", ((LangKey) presentKey).getKeySupplier().get());
    }

    @Test
    void addWarningsHandlesHealthyAndAllWarningConditions() {
        HPCAGridHandler handler = new HPCAGridHandler(null);
        UISyncer syncer = passThroughSyncer();
        List<Operation> ops = new ArrayList<>();
        KeyManager km = ops::add;

        IHPCAComputationProvider comp = mock(IHPCAComputationProvider.class);
        when(comp.getCoolingPerTick()).thenReturn(5);
        IHPCACoolantProvider passive = coolant(false, 10, 0);
        handler.onStructureForm(Arrays.asList(comp, passive));
        handler.addWarnings(km, syncer);
        assertEquals(0, ops.size());

        IHPCAComponentHatch b1 = mock(IHPCAComponentHatch.class);
        when(b1.isBridge()).thenReturn(true);
        IHPCAComponentHatch b2 = mock(IHPCAComponentHatch.class);
        when(b2.isBridge()).thenReturn(true);
        handler.onStructureForm(Arrays.asList(b1, b2));
        handler.addWarnings(km, syncer);
        assertEquals(3, ops.size());
    }

    @Test
    void addWarningsAndErrorsReportNoCompLowCoolingAndDamagedComponent() {
        HPCAGridHandler handler = new HPCAGridHandler(null);
        UISyncer syncer = passThroughSyncer();
        List<Operation> ops = new ArrayList<>();
        KeyManager km = ops::add;

        IHPCAComputationProvider damaged = mock(IHPCAComputationProvider.class);
        when(damaged.getCoolingPerTick()).thenReturn(15);
        when(damaged.isDamaged()).thenReturn(true);
        IHPCAComponentHatch healthy = mock(IHPCAComponentHatch.class);
        when(healthy.isDamaged()).thenReturn(false);

        handler.onStructureForm(Arrays.asList(healthy, damaged));
        handler.addWarnings(km, syncer);
        assertEquals(2, ops.size());
        ops.clear();
        handler.addErrors(km, syncer);
        assertEquals(1, ops.size());
        ops.clear();
        handler.onStructureForm(Collections.singletonList(healthy));
        handler.addErrors(km, syncer);
        assertEquals(0, ops.size());
    }

    @Test
    void attemptDamageHPCADamagesOnlyDamageableCandidate() {
        HPCAGridHandler handler = new HPCAGridHandler(null);
        boolean[] safeFlag = new boolean[1];
        boolean[] dmgFlag = new boolean[1];
        IHPCAComponentHatch safe = mock(IHPCAComponentHatch.class);
        when(safe.canBeDamaged()).thenReturn(false);
        doAnswer(inv -> { safeFlag[0] = inv.getArgument(0); return null; }).when(safe).setDamaged(anyBoolean());
        IHPCAComponentHatch fragile = mock(IHPCAComponentHatch.class);
        when(fragile.canBeDamaged()).thenReturn(true);
        doAnswer(inv -> { dmgFlag[0] = inv.getArgument(0); return null; }).when(fragile).setDamaged(anyBoolean());

        handler.onStructureForm(Arrays.asList(safe, fragile));
        int damagedOnFirst = 0;
        for (int i = 0; i < 12; i++) {
            dmgFlag[0] = false;
            handler.attemptDamageHPCA();
            if (dmgFlag[0]) damagedOnFirst++;
        }
        assertTrue(damagedOnFirst < 12);
        for (int i = 0; i < 5000 && !dmgFlag[0]; i++) handler.attemptDamageHPCA();
        assertFalse(safeFlag[0]);
        assertTrue(dmgFlag[0]);
        handler.onStructureForm(Collections.singletonList(safe));
        handler.attemptDamageHPCA();
        assertFalse(safeFlag[0]);
    }

    private static IHPCACoolantProvider coolant(boolean active, int cooling, int perTick) {
        IHPCACoolantProvider p = mock(IHPCACoolantProvider.class);
        when(p.isActiveCooler()).thenReturn(active);
        when(p.getCoolingAmount()).thenReturn(cooling);
        when(p.getMaxCoolantPerTick()).thenReturn(perTick);
        return p;
    }

    private static UISyncer passThroughSyncer() {
        UISyncer syncer = mock(UISyncer.class);
        when(syncer.syncInt(anyInt())).thenAnswer(inv -> inv.getArgument(0));
        when(syncer.syncBoolean(anyBoolean())).thenAnswer(inv -> inv.getArgument(0));
        return syncer;
    }
}
