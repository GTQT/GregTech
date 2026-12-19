package gregtech.api.capability.impl;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.common.ConfigHolder;
import gregtech.common.metatileentities.multi.electric.IFluidDrillType;
import gregtech.common.metatileentities.multi.electric.MetaTileEntityFluidDrill;
import gregtech.testutil.HeadlessMteTestExtension;

import io.netty.buffer.Unpooled;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import static gregtech.api.capability.GregtechDataCodes.WORKABLE_ACTIVE;
import static gregtech.api.capability.GregtechDataCodes.WORKING_ENABLED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class FluidDrillLogicTest {

    private static IFluidDrillType drillType(int tier, int rigMultiplier, int depletionChance) {
        IFluidDrillType type = Mockito.mock(IFluidDrillType.class);
        when(type.getTier()).thenReturn(tier);
        when(type.getRigMultiplier()).thenReturn(rigMultiplier);
        when(type.getDepletionChance()).thenReturn(depletionChance);
        return type;
    }

    @Test
    void chunkCoordinatesUseFloorDivisionForNegativeAndBoundaryPositions() {
        StubDrill drill = new StubDrill(drillType(1, 1, 0), new BlockPos(-1, 64, -17));
        FluidDrillLogic logic = new FluidDrillLogic(drill);
        assertEquals(-1, logic.getChunkX());
        assertEquals(-2, logic.getChunkZ());
        drill.pos = new BlockPos(0, 64, -16);
        assertEquals(0, logic.getChunkX());
        assertEquals(-1, logic.getChunkZ());
        drill.pos = new BlockPos(31, 64, 32);
        assertEquals(1, logic.getChunkX());
        assertEquals(2, logic.getChunkZ());
    }

    @Test
    void stateTransitionsAndNullWorldSettersStaySafe() {
        StubDrill drill = new StubDrill(drillType(1, 4, 0), new BlockPos(0, 64, 0));
        FluidDrillLogic logic = new FluidDrillLogic(drill);
        assertTrue(logic.isWorkingEnabled());
        assertFalse(logic.isActive());
        assertFalse(logic.isWorking());
        logic.setActive(true);
        assertTrue(logic.isActive());
        assertTrue(logic.isWorking());
        logic.setWorkingEnabled(false);
        assertFalse(logic.isWorkingEnabled());
        assertFalse(logic.isWorking());
        logic.setWasActiveAndNeedsUpdate(true);
        assertTrue(logic.wasActiveAndNeedsUpdate());
        assertEquals(0.0D, logic.getProgressPercent());
        assertFalse(logic.isInventoryFull());
        assertFalse(logic.isOverclocked());
        drill.energyTier = 2;
        assertTrue(logic.isOverclocked());
    }

    @Test
    void nbtInitialSyncAndCustomDataRoundTripAllFields() {
        StubDrill drill = new StubDrill(drillType(1, 1, 0), new BlockPos(0, 64, 0));
        FluidDrillLogic src = new FluidDrillLogic(drill);
        src.setActive(true);
        src.setWorkingEnabled(false);
        src.setWasActiveAndNeedsUpdate(true);
        src.isInventoryFull = true;
        NBTTagCompound tag = src.writeToNBT(new NBTTagCompound());
        FluidDrillLogic dst = new FluidDrillLogic(drill);
        dst.readFromNBT(tag);
        assertTrue(dst.isActive());
        assertFalse(dst.isWorkingEnabled());
        assertTrue(dst.wasActiveAndNeedsUpdate());
        assertTrue(dst.isInventoryFull());
        PacketBuffer init = new PacketBuffer(Unpooled.buffer());
        src.writeInitialSyncData(init);
        dst.receiveInitialSyncData(init);
        assertTrue(dst.isInventoryFull());
        PacketBuffer active = new PacketBuffer(Unpooled.buffer());
        active.writeBoolean(false);
        dst.receiveCustomData(WORKABLE_ACTIVE, active);
        assertFalse(dst.isActive());
        PacketBuffer enabled = new PacketBuffer(Unpooled.buffer());
        enabled.writeBoolean(true);
        dst.receiveCustomData(WORKING_ENABLED, enabled);
        assertTrue(dst.isWorkingEnabled());
    }

    @Test
    void depleteVeinSkipsZeroAndNegativeChancesSafely() {
        StubDrill drill = new StubDrill(drillType(1, 1, 0), new BlockPos(0, 64, 0));
        FluidDrillLogic logic = new FluidDrillLogic(drill);
        logic.depleteVein();
        assertTrue(logic.isWorkingEnabled());
        drill.depletionOverride = -5;
        logic.depleteVein();
        assertTrue(logic.isWorkingEnabled());
        drill.depletionOverride = Integer.MIN_VALUE;
        logic.depleteVein();
        assertFalse(logic.isActive());
    }

    @Test
    void checkCanDrainHandlesEnergyShortageConfigAndReturnsFalse() {
        boolean prevLow = ConfigHolder.machines.recipeProgressLowEnergy;
        ConfigHolder.machines.recipeProgressLowEnergy = true;
        try {
            StubDrill drill = new StubDrill(drillType(1, 1, 0), new BlockPos(0, 64, 0));
            drill.canDrain = false;
            FluidDrillLogic logic = new FluidDrillLogic(drill);
            assertFalse(logic.checkCanDrain());
            ConfigHolder.machines.recipeProgressLowEnergy = false;
            assertFalse(logic.checkCanDrain());
        } finally {
            ConfigHolder.machines.recipeProgressLowEnergy = prevLow;
        }
    }

    private static final class StubDrill extends MetaTileEntityFluidDrill {
        BlockPos pos;
        int energyTier = 1;
        boolean canDrain = true;
        Integer depletionOverride;
        StubDrill(IFluidDrillType type, BlockPos pos) {
            super(new ResourceLocation("gregtech", "unit_test_fluid_drill"), type);
            this.pos = pos;
        }
        @Override public World getWorld() { return null; }
        @Override public BlockPos getPos() { return pos; }
        @Override public int getEnergyTier() { return energyTier; }
        @Override public int getDepletionChance() {
            return depletionOverride != null ? depletionOverride : super.getDepletionChance();
        }
        @Override public boolean drainEnergy(boolean simulate) { return canDrain; }
        @Override public boolean fillTanks(FluidStack stack, boolean simulate) { return false; }
        @Override public long getEnergyInputPerSecond() { return 0L; }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() {
            throw new UnsupportedOperationException();
        }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart part) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return this; }
    }
}
