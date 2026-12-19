package gregtech.api.capability.impl;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.pattern.element.StructureDefinition;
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
import net.minecraft.init.Blocks;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class BoilerRecipeLogicMutantTest {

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
    }

    @AfterAll
    static void restoreMarker() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevRegistry;
    }

    private static IBoilerType stubType(int steamPerTick, int ticksToBoiling) {
        IBoilerType type = Mockito.mock(IBoilerType.class);
        when(type.steamPerTick()).thenReturn(steamPerTick);
        when(type.getTicksToBoiling()).thenReturn(ticksToBoiling);
        when(type.runtimeBoost(anyInt())).thenAnswer(inv -> inv.getArgument(0));
        return type;
    }

    @Test
    void throttleAndExcessFuelCarryExactRemainderAcrossSaplingBurns() {
        boolean prevMaint = ConfigHolder.machines.enableMaintenance;
        ConfigHolder.machines.enableMaintenance = false;
        try {
            StubBoiler boiler = new StubBoiler(stubType(100, 1200));
            boiler.items.setStackInSlot(0, new ItemStack(Blocks.SAPLING, 2));
            boiler.addNotifiedInput(boiler.items);
            boiler.addNotifiedInput(boiler.fluids);
            BoilerRecipeLogic logic = new BoilerRecipeLogic(boiler);
            logic.setHeat(5);
            logic.trySearchNewRecipe();
            assertTrue(logic.isActive());
            assertTrue(boiler.getNotifiedItemInputList().isEmpty());
            assertTrue(boiler.getNotifiedFluidInputList().isEmpty());
            assertEquals(38, logic.maxProgressTime);
            assertEquals(31L, logic.recipeEUt);
            NBTTagCompound tag1 = logic.serializeNBT();
            assertEquals(5, tag1.getInteger("Heat")); assertEquals(4, tag1.getInteger("ExcessFuel"));
            assertEquals(22, tag1.getInteger("ExcessProjectedEU"));
            logic.completeRecipe();
            assertEquals(0, logic.maxProgressTime);
            logic.trySearchNewRecipe();
            assertEquals(40, logic.maxProgressTime);
            assertEquals(0, logic.serializeNBT().getInteger("ExcessFuel"));
            assertEquals(13, logic.serializeNBT().getInteger("ExcessProjectedEU"));
        } finally {
            ConfigHolder.machines.enableMaintenance = prevMaint;
        }
    }

    @Test
    void superCallsForInvalidateDeserializeAndCustomDataPropagateState() {
        StubBoiler boiler = new StubBoiler(stubType(100, 1200));
        BoilerRecipeLogic src = new BoilerRecipeLogic(boiler);
        src.setActive(true);
        src.progressTime = 7;
        src.maxProgressTime = 20;
        src.setHeat(42);
        NBTTagCompound tag = src.serializeNBT();
        tag.setInteger("ExcessWater", 9);
        assertEquals(9, tag.getInteger("ExcessWater"));
        BoilerRecipeLogic dst = new BoilerRecipeLogic(boiler);
        dst.deserializeNBT(tag);
        assertEquals(7, dst.progressTime);
        assertEquals(20, dst.maxProgressTime);
        assertTrue(dst.isActive());
        PacketBuffer activeBuf = new PacketBuffer(Unpooled.buffer());
        activeBuf.writeBoolean(false);
        dst.receiveCustomData(GregtechDataCodes.WORKABLE_ACTIVE, activeBuf);
        assertFalse(dst.isActive());
        dst.invalidate();
        assertEquals(0, dst.progressTime);
        assertEquals(0, dst.maxProgressTime);
        assertFalse(dst.isActive());
    }

    private static final class StubBoiler extends MetaTileEntityLargeBoiler {
        final FluidTankList fluids = new FluidTankList(false);
        final ItemStackHandler items = new ItemStackHandler(1);
        StubBoiler(IBoilerType type) { super(new ResourceLocation("gregtech", "unit_test_boiler_mut"), type); }
        @Override public World getWorld() { return null; }
        @Override public FluidTankList getImportFluids() { return fluids; }
        @Override public IItemHandlerModifiable getImportItems() { return items; }
        @Override public int getThrottle() { return 31; }
        @Override public boolean hasMaintenanceMechanics() { return false; }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() {
            throw new UnsupportedOperationException();
        }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart part) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return this; }
    }
}
