package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.logic.OCParams;
import gregtech.api.recipes.logic.OCResult;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import io.netty.buffer.Unpooled;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class RecipeLogicSteamEdgeTest {

    private static Fluid steam;

    @BeforeAll
    static void initFluid() {
        steam = RecipeUnitTestFixtures.testFluid("gt_unit_steam_edge");
    }

    @Test
    void ventingSideBoundsChecksNbtInitialSyncAndCustomData() {
        StubMte mte = new StubMte();
        FluidTank tank = new FluidTank(1000);
        RecipeLogicSteam logic = new RecipeLogicSteam(mte, null, false, tank, 1.0);
        assertFalse(logic.isNeedsVenting());
        assertEquals(EnumFacing.SOUTH, logic.getVentingSide());
        logic.onFrontFacingSet(EnumFacing.EAST);
        assertEquals(EnumFacing.WEST, logic.getVentingSide());
        logic.onFrontFacingSet(EnumFacing.NORTH);
        assertEquals(EnumFacing.WEST, logic.getVentingSide());
        logic.progressTime = 7;
        logic.setNeedsVenting(true);
        logic.setVentingStuck(true);
        assertEquals(RecipeFailureCode.VENT_BLOCKED, logic.getRecipeFailure().getCode());
        NBTTagCompound tag = logic.serializeNBT();
        assertEquals(EnumFacing.WEST.getIndex(), tag.getInteger("VentingSide"));
        assertTrue(tag.getBoolean("NeedsVenting"));
        assertTrue(tag.getBoolean("VentingStuck"));
        tag.setInteger("VentingSide", 99);
        RecipeLogicSteam dst = new RecipeLogicSteam(mte, null, false, tank, 1.0);
        dst.deserializeNBT(tag);
        assertEquals(7, dst.progressTime);
        assertEquals(EnumFacing.SOUTH, dst.getVentingSide());
        PacketBuffer custom = new PacketBuffer(Unpooled.buffer());
        custom.writeByte(-5);
        dst.receiveCustomData(GregtechDataCodes.VENTING_SIDE, custom);
        assertEquals(1, mte.renderCount);
    }

    @Test
    void customDataUpdatesNeedsVentingAndVentingStuckFlags() {
        FluidTank tank = new FluidTank(1000);
        RecipeLogicSteam logic = new RecipeLogicSteam(new StubMte(), null, true, tank, 1.0);
        PacketBuffer needs = new PacketBuffer(Unpooled.buffer());
        needs.writeBoolean(true);
        logic.receiveCustomData(GregtechDataCodes.NEEDS_VENTING, needs);
        assertTrue(logic.isNeedsVenting());
        assertFalse(logic.isVentingStuck());
        assertFalse(logic.shouldReportConditionFailureFallback());

        PacketBuffer stuck = new PacketBuffer(Unpooled.buffer());
        stuck.writeBoolean(true);
        logic.receiveCustomData(GregtechDataCodes.VENTING_STUCK, stuck);
        assertTrue(logic.isVentingStuck());
        assertTrue(logic.shouldReportConditionFailureFallback());
        PacketBuffer off = new PacketBuffer(Unpooled.buffer());
        off.writeBoolean(false);
        logic.receiveCustomData(GregtechDataCodes.WORKING_ENABLED, off);
        assertFalse(logic.isWorkingEnabled());
        logic.setVentingStuck(true);
        assertFalse(logic.checkRecipe(RecipeUnitTestFixtures.recipe(20, 16)));
        assertEquals(RecipeFailureCode.VENT_BLOCKED, logic.getRecipeFailure().getCode());
        logic.setVentingStuck(false);
        assertEquals(RecipeFailureCode.NONE, logic.getRecipeFailure().getCode());
        logic.setNeedsVenting(false);
        logic.setNeedsVenting(true);
        assertEquals(RecipeFailureCode.NONE, logic.getRecipeFailure().getCode());
    }

    @Test
    void hasEnoughPowerSaturatesOverflowWithoutFalselyPassing() {
        FluidTank tank = new FluidTank(1000);
        tank.fill(new FluidStack(steam, 500), true);
        RecipeLogicSteam logic = new RecipeLogicSteam(new StubMte(), null, false, tank, 1.0);
        assertFalse(logic.hasEnoughPower(Long.MAX_VALUE / 2, 10));
        assertFalse(logic.hasEnoughPower(100L, Integer.MAX_VALUE));
        tank.fill(new FluidStack(steam, 500), true);
        assertTrue(logic.hasEnoughPower(Long.MAX_VALUE / 2, 10));
        assertTrue(logic.hasEnoughPower(0L, 20));
    }

    @Test
    void energyMethodsAndOverclockingMatchLowAndHighPressureRules() {
        FluidTank tank = new FluidTank(1000);
        tank.fill(new FluidStack(steam, 100), true);
        RecipeLogicSteam lp = new RecipeLogicSteam(new StubMte(), null, false, tank, 0.5);
        assertEquals(0L, lp.getEnergyInputPerSecond());
        assertEquals(50L, lp.getEnergyStored());
        assertEquals(500L, lp.getEnergyCapacity());
        assertEquals(GTValues.V[GTValues.LV], lp.getMaxVoltage());
        assertTrue(lp.drawEnergy(10L, true));
        assertEquals(100, tank.getFluidAmount());
        assertTrue(lp.drawEnergy(10L, false));
        assertEquals(80, tank.getFluidAmount());
        assertFalse(lp.drawEnergy(41L, true));
        assertTrue(lp.drawEnergy(40L, false));
        assertEquals(0, tank.getFluidAmount());
        Recipe recipe = RecipeUnitTestFixtures.recipe(20, 16);
        OCResult lpRes = new OCResult();
        lp.performOverclocking(recipe, new OCParams(), lpRes);
        assertEquals(16L, lpRes.eut());
        assertEquals(40, lpRes.duration());
        RecipeLogicSteam hp = new RecipeLogicSteam(new StubMte(), null, true, tank, 0.5);
        OCResult hpRes = new OCResult();
        hp.performOverclocking(recipe, new OCParams(), hpRes);
        assertEquals(32L, hpRes.eut());
        assertEquals(20, hpRes.duration());
    }

    private static final class StubMte extends MetaTileEntity {
        int renderCount;
        StubMte() { super(new ResourceLocation("gregtech", "unit_test_steam_edge_mte")); }
        @Override public void scheduleRenderUpdate() { renderCount++; }
        @Override public World getWorld() { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return this; }
    }
}
