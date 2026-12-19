package gregtech.common.metatileentities.multi.electric;

import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.drawable.IRichTextBuilder;
import com.cleanroommc.modularui.drawable.text.BaseKey;
import com.cleanroommc.modularui.drawable.text.CompoundKey;
import com.cleanroommc.modularui.drawable.text.LangKey;
import com.cleanroommc.modularui.drawable.text.StringKey;
import gregtech.api.capability.IHPCAComputationProvider;
import gregtech.api.capability.IHPCACoolantProvider;
import gregtech.api.metatileentity.multiblock.ui.KeyManager;
import gregtech.api.metatileentity.multiblock.ui.Operation;
import gregtech.api.metatileentity.multiblock.ui.UISyncer;
import gregtech.common.metatileentities.multi.electric.MetaTileEntityHPCA.HPCAGridHandler;
import net.minecraft.util.text.TextFormatting;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HPCAGridHandlerInfoTest {

    @Test
    void addInfoReportsLowCoolingCoolantAndBridgingEnabled() {
        HPCAGridHandler handler = new HPCAGridHandler(null);
        IHPCAComputationProvider comp = mock(IHPCAComputationProvider.class);
        when(comp.getCWUPerTick()).thenReturn(8);
        when(comp.getCoolingPerTick()).thenReturn(20);
        IHPCACoolantProvider active = coolant(true, 10, 50, true);
        handler.onStructureForm(Arrays.asList(comp, active));

        List<IDrawable> lines = collectInfo(handler);
        assertEquals(5, lines.size());
        BaseKey coolingVal = (BaseKey) ((LangKey) lines.get(1)).getArgsSupplier().get()[0];
        assertEquals(TextFormatting.RED.toString(), coolingVal.getFormatting().getFormatting());
        Object coolantArg = ((LangKey) lines.get(3)).getArgsSupplier().get()[0];
        assertTrue(coolantArg instanceof CompoundKey);
        assertEquals("gregtech.multiblock.hpca.info_bridging_enabled",
                ((LangKey) lines.get(4)).getKeySupplier().get());
    }

    @Test
    void addInfoReportsExactCoolingNoCoolantAndBridgingDisabled() {
        HPCAGridHandler handler = new HPCAGridHandler(null);
        IHPCAComputationProvider comp = mock(IHPCAComputationProvider.class);
        when(comp.getCWUPerTick()).thenReturn(4);
        when(comp.getCoolingPerTick()).thenReturn(10);
        handler.onStructureForm(Arrays.asList(comp, coolant(false, 10, 0, false)));

        List<IDrawable> lines = collectInfo(handler);
        assertEquals(5, lines.size());
        BaseKey coolingVal = (BaseKey) ((LangKey) lines.get(1)).getArgsSupplier().get()[0];
        assertEquals(TextFormatting.GREEN.toString(), coolingVal.getFormatting().getFormatting());
        IKey coolantArg = (IKey) ((LangKey) lines.get(3)).getArgsSupplier().get()[0];
        assertTrue(coolantArg instanceof StringKey);
        assertEquals("0", ((StringKey) coolantArg).get());
        assertEquals("gregtech.multiblock.hpca.info_bridging_disabled",
                ((LangKey) lines.get(4)).getKeySupplier().get());
    }

    @Test
    void addWarningsDistinguishesExactSingleBridgeAndNoCoolingDeficit() {
        HPCAGridHandler handler = new HPCAGridHandler(null);
        IHPCAComputationProvider comp = mock(IHPCAComputationProvider.class);
        when(comp.getCoolingPerTick()).thenReturn(10);
        handler.onStructureForm(Arrays.asList(comp, coolant(false, 10, 0, true)));

        UISyncer syncer = mock(UISyncer.class);
        when(syncer.syncInt(anyInt())).thenAnswer(inv -> inv.getArgument(0));
        when(syncer.syncBoolean(anyBoolean())).thenAnswer(inv -> inv.getArgument(0));
        List<Operation> ops = new ArrayList<>();
        KeyManager km = ops::add;
        handler.addWarnings(km, syncer);
        assertEquals(0, ops.size());

        handler.onStructureForm(Arrays.asList(comp, coolant(false, 10, 0, true), coolant(false, 0, 0, true)));
        handler.addWarnings(km, syncer);
        assertEquals(2, ops.size());
    }

    private static List<IDrawable> collectInfo(HPCAGridHandler handler) {
        UISyncer syncer = mock(UISyncer.class);
        when(syncer.syncInt(anyInt())).thenAnswer(inv -> inv.getArgument(0));
        when(syncer.syncBoolean(anyBoolean())).thenAnswer(inv -> inv.getArgument(0));
        List<Operation> ops = new ArrayList<>();
        KeyManager km = ops::add;
        handler.addInfo(km, syncer);

        List<IDrawable> captured = new ArrayList<>();
        @SuppressWarnings("rawtypes")
        IRichTextBuilder builder = mock(IRichTextBuilder.class);
        doAnswer(inv -> {
            captured.add(inv.getArgument(0));
            return builder;
        }).when(builder).addLine(any(IDrawable.class));
        when(builder.spaceLine(anyInt())).thenReturn(builder);
        for (Operation op : ops) {
            op.accept(builder);
        }
        return captured;
    }

    private static IHPCACoolantProvider coolant(boolean active, int cooling, int perTick, boolean bridge) {
        IHPCACoolantProvider p = mock(IHPCACoolantProvider.class);
        when(p.isActiveCooler()).thenReturn(active);
        when(p.getCoolingAmount()).thenReturn(cooling);
        when(p.getMaxCoolantPerTick()).thenReturn(perTick);
        when(p.isBridge()).thenReturn(bridge);
        return p;
    }
}
