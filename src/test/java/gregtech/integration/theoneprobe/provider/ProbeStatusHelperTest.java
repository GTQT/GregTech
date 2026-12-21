package gregtech.integration.theoneprobe.provider;

import gregtech.api.GTValues;

import net.minecraft.util.text.TextFormatting;

import mcjty.theoneprobe.api.TextStyleClass;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProbeStatusHelperTest {

    @Test
    void decodesMaintenanceProblemBitmaskAndMapsAllToolKeys() {
        assertArrayEquals(new int[0], ProbeStatusHelper.missingMaintenanceToolIndices(0b111111));
        assertArrayEquals(new int[] { 0, 1, 2, 3, 4, 5 }, ProbeStatusHelper.missingMaintenanceToolIndices(0));
        assertArrayEquals(new int[] { 1, 4 }, ProbeStatusHelper.missingMaintenanceToolIndices(0b101101));

        assertEquals("gregtech.top.maintenance.wrench", ProbeStatusHelper.maintenanceToolKey(0));
        assertEquals("gregtech.top.maintenance.screwdriver", ProbeStatusHelper.maintenanceToolKey(1));
        assertEquals("gregtech.top.maintenance.soft_mallet", ProbeStatusHelper.maintenanceToolKey(2));
        assertEquals("gregtech.top.maintenance.hard_hammer", ProbeStatusHelper.maintenanceToolKey(3));
        assertEquals("gregtech.top.maintenance.wire_cutter", ProbeStatusHelper.maintenanceToolKey(4));
        assertEquals("gregtech.top.maintenance.crowbar", ProbeStatusHelper.maintenanceToolKey(5));
        assertNull(ProbeStatusHelper.maintenanceToolKey(-1));
        assertNull(ProbeStatusHelper.maintenanceToolKey(6));
    }

    @Test
    void formatsColorChannelsUsingClientSideTopLocalizationTokens() {
        assertEquals("{*item.dyePowder.white.name*}",
                ProbeStatusHelper.formatColorChannelEntry(null, "white"));
        assertEquals(TextFormatting.RED + "{*item.dyePowder.red.name*}",
                ProbeStatusHelper.formatColorChannelEntry(TextFormatting.RED, "red"));

        assertNull(ProbeStatusHelper.formatColorChannelSummary(null, true));
        assertNull(ProbeStatusHelper.formatColorChannelSummary(Collections.emptyList(), false));

        String single = ProbeStatusHelper.formatColorChannelSummary(
                Collections.singletonList(TextFormatting.RED + "{*item.dyePowder.red.name*}"), false);
        assertEquals(TextStyleClass.INFO + "{*gregtech.top.color_channel*} " +
                TextFormatting.RED + "{*item.dyePowder.red.name*}", single);

        String withUncolored = ProbeStatusHelper.formatColorChannelSummary(
                Arrays.asList("A", "B"), true);
        assertEquals(TextStyleClass.INFO + "{*gregtech.top.color_channel*} A" +
                TextFormatting.GRAY + ", B" + TextFormatting.GRAY + ", " +
                TextFormatting.GRAY + "{*gregtech.top.color_channel.uncolored*}", withUncolored);
    }

    @Test
    void formatsRecipeEnergyModesAndEvaluatesParallelVisibility() {
        assertEquals(TextFormatting.AQUA + "120" + TextStyleClass.INFO + " L/t {*material.steam*}",
                ProbeStatusHelper.formatRecipeEnergyValue(120L, true, false, "material.steam"));
        assertEquals(TextFormatting.AQUA + "240" + TextStyleClass.INFO + " H/t 热量",
                ProbeStatusHelper.formatRecipeEnergyValue(240L, true, true, "material.steam"));

        String eu = ProbeStatusHelper.formatRecipeEnergyValue(512L, false, false, null);
        assertEquals(TextFormatting.RED + "512" + TextStyleClass.INFO + " EU/t" + TextFormatting.GREEN +
                " (" + GTValues.VOCNF[GTValues.HV] + TextFormatting.GREEN + ")", eu);
        // Steam flag with null unlocalized name falls back to EU format
        assertTrue(ProbeStatusHelper.formatRecipeEnergyValue(32L, true, false, null).contains("EU/t"));

        assertFalse(ProbeStatusHelper.shouldDisplayParallel(false, 8));
        assertFalse(ProbeStatusHelper.shouldDisplayParallel(true, 1));
        assertFalse(ProbeStatusHelper.shouldDisplayParallel(true, Integer.MAX_VALUE));
        assertTrue(ProbeStatusHelper.shouldDisplayParallel(true, 2));
        assertTrue(ProbeStatusHelper.shouldDisplayParallel(true, 64));
    }

    @Test
    void formatsTransformerTierAmperageDirectionAndLdEndpointCoords() {
        String in = ProbeStatusHelper.formatTierAmperage(512L, 4L);
        String out = ProbeStatusHelper.formatTierAmperage(128L, 16L);
        assertEquals(GTValues.VNF[GTValues.HV] + TextFormatting.GREEN + " (4A)", in);
        assertEquals(GTValues.VNF[GTValues.MV] + TextFormatting.GREEN + " (16A)", out);

        assertEquals(TextStyleClass.INFO + (TextFormatting.RED + "{*gregtech.top.transform_up*} " +
                TextFormatting.RESET) + in + " -> " + out,
                ProbeStatusHelper.formatTransformerDirection(true, in, out));
        assertEquals(TextStyleClass.INFO + (TextFormatting.GREEN + "{*gregtech.top.transform_down*} " +
                TextFormatting.RESET) + in + " -> " + out,
                ProbeStatusHelper.formatTransformerDirection(false, in, out));

        assertNull(ProbeStatusHelper.formatLdEndpointCoords(false, false, 1, 2, 3));
        assertEquals(TextStyleClass.INFO + "{*gregtech.top.ld_pipe_input_endpoint*}" +
                TextStyleClass.INFO + " x: " + TextStyleClass.OK + "10" +
                TextStyleClass.INFO + " y: " + TextStyleClass.OK + "64" +
                TextStyleClass.INFO + " z: " + TextStyleClass.OK + "-5",
                ProbeStatusHelper.formatLdEndpointCoords(true, false, 10, 64, -5));
        assertTrue(ProbeStatusHelper.formatLdEndpointCoords(false, true, 0, 0, 0)
                .contains("{*gregtech.top.ld_pipe_output_endpoint*}"));
    }
}
