package gregtech.api.capability.impl;

import gregtech.api.GregTechAPI;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.recipes.RecipeMaps;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.common.ConfigHolder;
import gregtech.common.metatileentities.multi.IBoilerType;
import gregtech.common.metatileentities.multi.MetaTileEntityLargeBoiler;
import gregtech.testutil.HeadlessMteTestExtension;

import io.netty.buffer.Unpooled;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import static gregtech.api.capability.GregtechDataCodes.BOILER_HEAT;
import static gregtech.api.capability.GregtechDataCodes.BOILER_LAST_TICK_STEAM;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class BoilerRecipeLogicTest {

    private static boolean markerInitialized;
    private static MarkerMaterialRegistry prevRegistry;
    private static Material prevStone;

    @BeforeAll
    static void initMarker() {
        prevRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) Materials.Stone = MarkerMaterials.Empty;
        markerInitialized = true;
    }

    @AfterAll
    static void restoreMarker() {
        if (!markerInitialized) return;
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevRegistry;
        markerInitialized = false;
    }

    private static IBoilerType stubType(int steamPerTick, int ticksToBoiling) {
        IBoilerType type = Mockito.mock(IBoilerType.class);
        when(type.steamPerTick()).thenReturn(steamPerTick);
        when(type.getTicksToBoiling()).thenReturn(ticksToBoiling);
        when(type.runtimeBoost(anyInt())).thenAnswer(inv -> inv.getArgument(0));
        return type;
    }

    @Test
    void heatScalingAndNullWorldSettersStaySafe() {
        StubBoiler boiler = new StubBoiler(stubType(800, 1200));
        BoilerRecipeLogic logic = new BoilerRecipeLogic(boiler);
        logic.setHeat(600);
        logic.setLastTickSteam(400);
        assertEquals(50, logic.getHeatScaled());
        assertEquals(400, logic.getLastTickSteam());
        assertEquals(400L, logic.getInfoProviderEUt());
        assertFalse(logic.consumesEnergy());
        logic.invalidate();
        assertEquals(0, logic.getLastTickSteam());

        StubBoiler zeroHeat = new StubBoiler(stubType(800, 0));
        BoilerRecipeLogic zeroLogic = new BoilerRecipeLogic(zeroHeat);
        zeroLogic.setHeat(10);
        assertEquals(0, zeroLogic.getHeatScaled());
    }

    @Test
    void solidFuelUsesExtractItemInsteadOfDirectShrink() {
        boolean prevMaint = ConfigHolder.machines.enableMaintenance;
        ConfigHolder.machines.enableMaintenance = false;
        try {
            StubBoiler boiler = new StubBoiler(stubType(1600, 1200));
            ItemStack coal = new ItemStack(Items.COAL, 4);
            boiler.items.setStackInSlot(0, coal);
            BoilerRecipeLogic logic = new BoilerRecipeLogic(boiler);
            logic.trySearchNewRecipe();
            assertEquals(1, logic.progressTime);
            assertEquals(3, boiler.items.getStackInSlot(0).getCount());
            assertTrue(logic.maxProgressTime > 0);
            assertEquals(1, boiler.extractCalls);
        } finally {
            ConfigHolder.machines.enableMaintenance = prevMaint;
        }
    }

    @Test
    void nbtAndInitialSyncAndCustomDataRoundTripState() {
        StubBoiler boiler = new StubBoiler(stubType(800, 1200));
        BoilerRecipeLogic src = new BoilerRecipeLogic(boiler);
        src.setHeat(321);
        src.setLastTickSteam(789);
        NBTTagCompound tag = src.serializeNBT();
        BoilerRecipeLogic dst = new BoilerRecipeLogic(boiler);
        dst.deserializeNBT(tag);
        assertEquals(27, dst.getHeatScaled());

        PacketBuffer initBuf = new PacketBuffer(Unpooled.buffer());
        src.writeInitialSyncData(initBuf);
        dst.receiveInitialSyncData(initBuf);
        assertEquals(789, dst.getLastTickSteam());

        PacketBuffer custom = new PacketBuffer(Unpooled.buffer());
        custom.writeVarInt(900);
        dst.receiveCustomData(BOILER_HEAT, custom);
        assertEquals(75, dst.getHeatScaled());
        PacketBuffer steamBuf = new PacketBuffer(Unpooled.buffer());
        steamBuf.writeInt(555);
        dst.receiveCustomData(BOILER_LAST_TICK_STEAM, steamBuf);
        assertEquals(555, dst.getLastTickSteam());
    }

    @Test
    void requiredDummyEnergyOverridesAndJeiOverridesAreExposed() {
        StubBoiler boiler = new StubBoiler(stubType(800, 1200));
        BoilerRecipeLogic logic = new BoilerRecipeLogic(boiler);
        assertEquals(0L, logic.getEnergyInputPerSecond());
        assertEquals(0L, logic.getEnergyStored());
        assertEquals(0L, logic.getEnergyCapacity());
        assertFalse(logic.drawEnergy(10L, false));
        assertEquals(0L, logic.getMaxVoltage());
        assertEquals(2, logic.getJEIRecipeMapCategoryOverrides().length);
        assertEquals(RecipeMaps.COMBUSTION_GENERATOR_FUELS, logic.getJEIRecipeMapCategoryOverrides()[0]);
        assertEquals("minecraft.fuel", logic.getJEICategoryOverrides()[0]);
        logic.completeRecipe();
        assertEquals(0, logic.progressTime);
        assertEquals(0, logic.maxProgressTime);
    }

    @Test
    void solidFuelSkipsSlotWhenExtractItemRejectsExtraction() {
        boolean prevMaint = ConfigHolder.machines.enableMaintenance;
        ConfigHolder.machines.enableMaintenance = false;
        try {
            StubBoiler boiler = new StubBoiler(stubType(800, 1200));
            boiler.allowExtract = false;
            boiler.items.setStackInSlot(0, new ItemStack(Items.COAL, 2));
            BoilerRecipeLogic logic = new BoilerRecipeLogic(boiler);
            logic.trySearchNewRecipe();
            assertEquals(0, logic.progressTime);
            assertEquals(2, boiler.items.getStackInSlot(0).getCount());
        } finally {
            ConfigHolder.machines.enableMaintenance = prevMaint;
        }
    }

    private static final class StubBoiler extends MetaTileEntityLargeBoiler {

        final FluidTankList fluids = new FluidTankList(false);
        boolean allowExtract = true;
        int extractCalls;
        final ItemStackHandler items = new ItemStackHandler(1) {
            @Override
            public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
                if (!allowExtract) return ItemStack.EMPTY;
                if (!simulate) extractCalls++;
                return super.extractItem(slot, amount, simulate);
            }
        };

        StubBoiler(IBoilerType type) { super(new ResourceLocation("gregtech", "unit_test_boiler"), type); }
        @Override public World getWorld() { return null; }
        @Override public FluidTankList getImportFluids() { return fluids; }
        @Override public IItemHandlerModifiable getImportItems() { return items; }
        @Override public int getThrottle() { return 50; }
        @Override public boolean hasMaintenanceMechanics() { return false; }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() { throw new UnsupportedOperationException(); }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart part) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return this; }
    }
}
