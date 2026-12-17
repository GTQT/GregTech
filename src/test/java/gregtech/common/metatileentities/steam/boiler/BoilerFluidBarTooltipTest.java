package gregtech.common.metatileentities.steam.boiler;

import gregtech.api.mui.sync.GTFluidSyncHandler;
import gregtech.common.items.armor.CoalJetpack;

import net.minecraft.init.Bootstrap;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;

import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.cleanroommc.modularui.api.drawable.IRichTextBuilder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;

class BoilerFluidBarTooltipTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void emptyDisplayBarAddsPurposeEmptyStateAndCapacityLines() {
        FluidTank emptyTank = new FluidTank(16000);
        GTFluidSyncHandler sync = new GTFluidSyncHandler(emptyTank)
                .showAmountOnSlot(false)
                .drawAlwaysFull(false)
                .accessibility(false, false);

        List<IDrawable> lines = captureTooltipLines(sync, "gregtech.gui.boiler.water_tank");

        assertFalse(sync.drawAlwaysFull());
        assertEquals(3, lines.size());
    }

    @Test
    void nonEmptyOrLockedTankSkipsEmptyDisplayBarTooltipAndPreservesDefaultDrawMode() {
        FluidTank filledTank = new FluidTank(new FluidStack(FluidRegistry.WATER, 4000), 16000);
        GTFluidSyncHandler filledSync = new GTFluidSyncHandler(filledTank);
        assertTrue(filledSync.drawAlwaysFull());
        assertTrue(captureTooltipLines(filledSync, "gregtech.gui.boiler.water_tank").isEmpty());

        FluidTank lockedEmptyTank = new FluidTank(16000);
        GTFluidSyncHandler lockedSync = new GTFluidSyncHandler(lockedEmptyTank).handleLocking(
                () -> new FluidStack(FluidRegistry.WATER, 1), s -> {}, b -> {}, () -> true);
        assertTrue(captureTooltipLines(lockedSync, "gregtech.gui.boiler.steam_tank").isEmpty());
    }

    @Test
    void coalJetpackTemperatureBalanceThresholdsRemainUnchanged() {
        assertEquals(373, CoalJetpack.MIN_FLIGHT_TEMPERATURE);
        assertEquals(100, CoalJetpack.MIN_STEAM_TEMPERATURE);
        assertEquals(500, CoalJetpack.MAX_TEMPERATURE);
    }

    @SuppressWarnings("unchecked")
    private static List<IDrawable> captureTooltipLines(GTFluidSyncHandler sync, String titleKey) {
        List<IDrawable> lines = new ArrayList<>();
        IRichTextBuilder<?> builder = Mockito.mock(IRichTextBuilder.class);
        Mockito.when(builder.addLine(any(IDrawable.class))).thenAnswer(inv -> {
            lines.add(inv.getArgument(0, IDrawable.class));
            return builder;
        });
        SteamBoiler.appendEmptyTankTooltip(builder, sync, titleKey);
        return lines;
    }
}
