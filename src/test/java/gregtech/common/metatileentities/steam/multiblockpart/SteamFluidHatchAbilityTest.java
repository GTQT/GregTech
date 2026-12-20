package gregtech.common.metatileentities.steam.multiblockpart;

import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.capability.impl.GhostCircuitItemStackHandler;
import gregtech.api.items.itemhandlers.FilteredFluidTank;
import gregtech.api.metatileentity.multiblock.AbilityInstances;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.util.OverlayedFluidHandler;
import gregtech.common.covers.filter.FluidFilterContainer;
import gregtech.common.covers.filter.SimpleFluidFilter;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityFluidHatch;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.IFluidTank;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.Collections;

import static gregtech.api.metatileentity.multiblock.MultiblockAbility.EXPORT_FLUIDS;
import static gregtech.api.metatileentity.multiblock.MultiblockAbility.IMPORT_FLUIDS;
import static gregtech.api.metatileentity.multiblock.MultiblockAbility.IMPORT_ITEMS;
import static gregtech.api.metatileentity.multiblock.MultiblockAbility.STEAM_EXPORT_FLUID;
import static gregtech.api.metatileentity.multiblock.MultiblockAbility.STEAM_IMPORT_FLUID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class SteamFluidHatchAbilityTest {

    @ParameterizedTest
    @CsvSource({ "steam_import_hatch, false", "steam_export_hatch, true" })
    void bronzeHatchExposesOnlyItsOwnSteamTank(String name, boolean export) {
        var hatch = new MetaTileEntitySteamFluidHatch(new ResourceLocation("gregtech", name), export);
        MultiblockAbility<IFluidTank> expected = export ? STEAM_EXPORT_FLUID : STEAM_IMPORT_FLUID;
        assertSame(expected, hatch.getAbility());
        assertEquals(Collections.singletonList(expected), hatch.getAbilities());
        assertFalse(hatch.hasGhostCircuitInventory());

        AbilityInstances tanks = new AbilityInstances(expected);
        hatch.registerAbilities(tanks);
        assertEquals(1, tanks.size());
        var inventory = export ? hatch.getExportFluids() : hatch.getImportFluids();
        assertSame(inventory.getTankAt(0).getDelegate(), tanks.get(0));
    }

    @ParameterizedTest
    @CsvSource({ "huge_steam_import_hatch, false", "huge_steam_export_hatch, true" })
    void hugeHatchExposesAllFourTanksOnItsSteamKey(String name, boolean export) {
        var hatch = new MetaTileEntityHugeSteamFluidHatch(new ResourceLocation("gregtech", name), export);
        MultiblockAbility<IFluidTank> expected = export ? STEAM_EXPORT_FLUID : STEAM_IMPORT_FLUID;
        assertSame(expected, hatch.getAbility());
        assertEquals(Collections.singletonList(expected), hatch.getAbilities());

        AbilityInstances tanks = new AbilityInstances(expected);
        hatch.registerAbilities(tanks);
        assertEquals(4, tanks.size());
        var inventory = export ? hatch.getExportFluids() : hatch.getImportFluids();
        for (int i = 0; i < tanks.size(); i++) {
            IFluidTank tank = (IFluidTank) tanks.get(i);
            assertEquals(export, tank instanceof FilteredFluidTank);
            assertEquals(100, tank.fill(new FluidStack(FluidRegistry.WATER, 100), true));
            assertEquals(100, inventory.getTankAt(i).getFluidAmount());
        }
    }

    @Test
    void outputFilterAppliesToBothOverlayAndRealFillAfterInstallation() {
        var container = new FluidFilterContainer(() -> {});
        var tank = new FilteredFluidTank(new FluidTank(1000), container);
        var tanks = new FluidTankList(false, tank);
        var overlay = new OverlayedFluidHandler(tanks);
        assertNull(tanks.getTankAt(0).getFilter());

        var water = new FluidStack(FluidRegistry.WATER, 100);
        var lava = new FluidStack(FluidRegistry.LAVA, 100);
        var filter = new SimpleFluidFilter(new ItemStack(Items.PAPER));
        filter.getFilterReader().getFluidTank(0).setFluid(water);
        container.setFilter(filter);
        assertEquals(0, overlay.insertFluid(lava, lava.amount));
        assertEquals(0, tanks.fill(lava, true));
        assertEquals(100, overlay.insertFluid(water, water.amount));
        assertEquals(100, tanks.fill(water, true));

        container.setFilter(null);
        assertNull(tanks.getTankAt(0).getFilter());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void neitherHatchRegistersUnderRegularOrOppositeSteamKeys(boolean export) {
        var bronze = new MetaTileEntitySteamFluidHatch(new ResourceLocation("gregtech", "bronze"), export);
        var huge = new MetaTileEntityHugeSteamFluidHatch(new ResourceLocation("gregtech", "huge"), export);
        MultiblockAbility<IFluidTank> opposite = export ? STEAM_IMPORT_FLUID : STEAM_EXPORT_FLUID;
        for (var key : Arrays.asList(IMPORT_FLUIDS, EXPORT_FLUIDS, IMPORT_ITEMS, opposite)) {
            AbilityInstances wrong = new AbilityInstances(key);
            bronze.registerAbilities(wrong);
            assertTrue(wrong.isEmpty(), key::toString);
            huge.registerAbilities(wrong);
            assertTrue(wrong.isEmpty(), key::toString);
        }
    }

    @Test
    void steamInputIgnoresLegacyGhostCircuitWithoutLosingWorkingState() {
        var id = new ResourceLocation("gregtech", "steam_import_hatch");
        var hatch = new MetaTileEntitySteamFluidHatch(id, false);
        hatch.setWorkingEnabled(false);
        NBTTagCompound data = hatch.writeToNBT(new NBTTagCompound());
        data.setByte("GhostCircuit", (byte) 5);

        var restored = new MetaTileEntitySteamFluidHatch(id, false);
        restored.readFromNBT(data);
        assertFalse(restored.isWorkingEnabled());
        assertFalse(restored.writeToNBT(new NBTTagCompound()).hasKey("GhostCircuit"));
    }

    @Test
    void steamInputPreservesTheCircuitFieldInInitialSync() {
        var id = new ResourceLocation("gregtech", "steam_import_hatch");
        var hatch = new MetaTileEntitySteamFluidHatch(id, false);
        hatch.setWorkingEnabled(false);
        var buffer = new PacketBuffer(Unpooled.buffer());
        try {
            hatch.writeInitialSyncData(buffer);
            var legacyReader = new MetaTileEntityFluidHatch(id, 1, false);
            legacyReader.receiveInitialSyncData(buffer);
            assertEquals(GhostCircuitItemStackHandler.NO_CONFIG, legacyReader.getGhostCircuitConfig());
            assertFalse(legacyReader.isWorkingEnabled());
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    @Test
    void regularInputStillProvidesItsTankAndGhostCircuit() {
        var hatch = new MetaTileEntityFluidHatch(new ResourceLocation("gregtech", "input"), 1, false);
        assertNull(hatch.getAbility());
        assertEquals(Arrays.asList(IMPORT_FLUIDS, IMPORT_ITEMS), hatch.getAbilities());
        assertTrue(hatch.hasGhostCircuitInventory());
        AbilityInstances tanks = new AbilityInstances(IMPORT_FLUIDS);
        AbilityInstances items = new AbilityInstances(IMPORT_ITEMS);
        hatch.registerAbilities(tanks);
        hatch.registerAbilities(items);
        assertSame(hatch.getImportFluids().getTankAt(0).getDelegate(), tanks.get(0));
        assertEquals(1, items.size());
        assertTrue(items.get(0) instanceof GhostCircuitItemStackHandler);
    }

    @Test
    void regularOutputStillProvidesOnlyItsTankAndRetainsLocking() {
        var hatch = new MetaTileEntityFluidHatch(new ResourceLocation("gregtech", "output"), 1, true);
        assertNull(hatch.getAbility());
        assertEquals(Collections.singletonList(EXPORT_FLUIDS), hatch.getAbilities());
        assertFalse(hatch.hasGhostCircuitInventory());
        AbilityInstances tanks = new AbilityInstances(EXPORT_FLUIDS);
        hatch.registerAbilities(tanks);
        assertEquals(1, tanks.size());
        assertSame(hatch.getExportFluids().getTankAt(0).getDelegate(), tanks.get(0));
        assertTrue(hatch.writeToNBT(new NBTTagCompound()).hasKey("IsLocked"));
    }
}
