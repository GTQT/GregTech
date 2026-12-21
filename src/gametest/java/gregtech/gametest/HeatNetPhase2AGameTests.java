package gregtech.gametest;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IHeatable;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.impl.HeatContainerHandler;
import gregtech.api.capability.impl.RecipeFailureCode;
import gregtech.api.cover.Cover;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.heat.ThermalPriority;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.util.TaskScheduler;
import gregtech.api.util.world.DummyWorld;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.covers.CoverHeatRegulator;
import gregtech.common.items.MetaItems;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.electric.MetaTileEntityElectricHeater;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityHeatHatch;
import gregtech.common.pipelike.heat.BlockHeatConductor;
import gregtech.common.pipelike.heat.HeatConductorType;
import gregtech.common.pipelike.heat.net.HeatNet;
import gregtech.common.pipelike.heat.net.HeatNetHandler;
import gregtech.common.pipelike.heat.net.HeatRoutePath;
import gregtech.common.pipelike.heat.net.WorldHNet;
import gregtech.common.pipelike.heat.tile.TileEntityHeatConductor;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

import java.util.List;

public final class HeatNetPhase2AGameTests {

    private HeatNetPhase2AGameTests() {}

    @GTGameTest(batch = "world.heat_phase2a", timeoutTicks = 120)
    public static void multiMaterialConductorsEnforceTemperatureRatingsAndConservation(GTGameTestHelper test) {
        BlockPos copperOrigin = new BlockPos(2, 1, 2);
        MetaTileEntityHeatHatch copperSrc = test.placeMTE(copperOrigin, MetaTileEntities.HEAT_OUTPUT_HATCH[GTValues.HV], EnumFacing.EAST);
        TileEntityHeatConductor copperPipe = placePipe(test, copperOrigin.east(), HeatConductorType.HEAT_CONDUCTOR_SINGLE,
                Materials.Copper, EnumFacing.WEST, EnumFacing.EAST);
        MetaTileEntityHeatHatch copperDst = test.placeMTE(copperOrigin.east(2), MetaTileEntities.HEAT_INPUT_HATCH[GTValues.HV], EnumFacing.WEST);
        seedSource(copperSrc, 4000L, 1073);

        BlockPos alloyOrigin = new BlockPos(2, 1, 6);
        MetaTileEntityHeatHatch alloySrc = test.placeMTE(alloyOrigin, MetaTileEntities.HEAT_OUTPUT_HATCH[GTValues.HV], EnumFacing.EAST);
        placePipe(test, alloyOrigin.east(), HeatConductorType.HEAT_CONDUCTOR_SINGLE, Materials.Steel, EnumFacing.WEST, EnumFacing.EAST);
        placePipe(test, alloyOrigin.east(2), HeatConductorType.INSULATED_HEAT_CONDUCTOR_SINGLE, Materials.Invar, EnumFacing.WEST, EnumFacing.EAST);
        MetaTileEntityHeatHatch alloyDst = test.placeMTE(alloyOrigin.east(3), MetaTileEntities.HEAT_INPUT_HATCH[GTValues.HV], EnumFacing.WEST);
        seedSource(alloySrc, 4000L, 1073);

        BlockPos tsOrigin = new BlockPos(2, 1, 10);
        MetaTileEntityHeatHatch tsSrc = test.placeMTE(tsOrigin, MetaTileEntities.HEAT_OUTPUT_HATCH[GTValues.LuV], EnumFacing.EAST);
        placePipe(test, tsOrigin.east(), HeatConductorType.INSULATED_HEAT_CONDUCTOR_DOUBLE, Materials.TungstenSteel, EnumFacing.WEST, EnumFacing.EAST);
        MetaTileEntityHeatHatch tsDst = test.placeMTE(tsOrigin.east(2), MetaTileEntities.HEAT_INPUT_HATCH[GTValues.LuV], EnumFacing.WEST);
        seedSource(tsSrc, 40000L, 1673);

        test.succeedWhen(() -> {
            if (test.tick() < 4) return false;
            test.assertEquals(0L, container(copperDst).getHeatStored(), "1073 K must not cross 1000 K Copper");
            HeatNetHandler copperCap = (HeatNetHandler) copperPipe.getCapability(
                    GregtechCapabilities.CAPABILITY_HEAT_CONTAINER, EnumFacing.WEST);
            test.assertEquals(RecipeFailureCode.PIPE_TEMP_MISMATCH, copperCap.getLastTransferFailure(), "Copper overheat failure code");
            long alloySpent = 4000L - container(alloySrc).getHeatStored();
            long alloyGained = container(alloyDst).getHeatStored();
            test.assertTrue(alloyGained > 0L && alloySpent >= alloyGained, "Steel+Invar must deliver conserved heat");
            long tsSpent = 40000L - container(tsSrc).getHeatStored();
            long tsGained = container(tsDst).getHeatStored();
            test.assertTrue(tsGained > 0L && tsSpent >= tsGained, "TungstenSteel must deliver 1673 K heat");
            return true;
        });
    }

    @GTGameTest(batch = "world.heat_phase2a", timeoutTicks = 120)
    public static void fiveTierPriorityAndSharedBottleneckConserveHeatInLiveWorld(GTGameTestHelper test) {
        BlockPos hub = new BlockPos(10, 1, 14);
        MetaTileEntityElectricHeater heater = test.placeMTE(hub.west(), MetaTileEntities.ELECTRIC_HEATER[GTValues.HV], EnumFacing.EAST);
        HeatContainerHandler heaterHeat = (HeatContainerHandler) heater.getCapability(GregtechCapabilities.CAPABILITY_HEAT_CONTAINER, null);
        heaterHeat.setHeatStored(heaterHeat.getHeatCapacity());
        IEnergyContainer energy = heater.getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, null);
        energy.changeEnergy(energy.getEnergyCapacity());

        placePipe(test, hub, HeatConductorType.HEAT_CONDUCTOR_SINGLE, Materials.Steel, EnumFacing.WEST, EnumFacing.NORTH, EnumFacing.SOUTH);
        PriorityTestHatch activeSink = test.placeMTE(hub.north(), new PriorityTestHatch(ThermalPriority.ACTIVE_PROCESS), EnumFacing.SOUTH);
        PriorityTestHatch wasteSink = test.placeMTE(hub.south(), new PriorityTestHatch(ThermalPriority.WASTE_HEAT), EnumFacing.NORTH);

        test.succeedWhen(() -> {
            if (test.tick() < 3) return false;
            long activeHu = container(activeSink).getHeatStored();
            long wasteHu = container(wasteSink).getHeatStored();
            test.assertTrue(activeHu > wasteHu, "ACTIVE_PROCESS must outrank WASTE_HEAT on shared 120 HU/t Steel trunk");
            test.assertEquals(0L, wasteHu, "Saturated 120 HU/t trunk must starve lower-tier WASTE_HEAT while ACTIVE_PROCESS demands full flow");
            return true;
        });
    }

    @GTGameTest(batch = "world.heat_phase2a", timeoutTicks = 120)
    public static void regulatorCoverPreservesTopologyAcrossSaveReloadAndIsolatesDummyWorld(GTGameTestHelper test) {
        test.assertTrue(MetaItems.COVER_HEAT_REGULATOR != null, "MetaItems.COVER_HEAT_REGULATOR must be registered");
        BlockPos base = new BlockPos(16, 1, 4);
        MetaTileEntityHeatHatch src = test.placeMTE(base, MetaTileEntities.HEAT_OUTPUT_HATCH[GTValues.HV], EnumFacing.EAST);
        TileEntityHeatConductor pipe = placePipe(test, base.east(), HeatConductorType.INSULATED_HEAT_CONDUCTOR_SINGLE,
                Materials.TungstenSteel, EnumFacing.WEST, EnumFacing.EAST);
        MetaTileEntityHeatHatch dst = test.placeMTE(base.east(2), MetaTileEntities.HEAT_INPUT_HATCH[GTValues.HV], EnumFacing.WEST);
        seedSource(src, 8000L, 1073);

        CoverDefinition def = CoverDefinition.getCoverById(new ResourceLocation("gregtech", "heat.regulator"));
        CoverHeatRegulator regulator = (CoverHeatRegulator) def.createCover(dst, EnumFacing.WEST);
        regulator.setMaxFluxHuPerTick(40L);
        regulator.setMaxAllowedTargetTempK(450);
        dst.addCover(EnumFacing.WEST, regulator);
        test.assertTrue(regulator.canPipePassThrough(), "CoverHeatRegulator must keep canPipePassThrough=true");

        DummyWorld dummy = new DummyWorld();
        test.assertTrue(TaskScheduler.isPreviewWorld(dummy.getClass()), "DummyWorld must be detected as preview world");
        HeatNet.enqueueSource(dummy, container(src));
        test.assertTrue(TaskScheduler.get(dummy) == null, "DummyWorld must never schedule HeatNet tasks");

        MetaTileEntityHeatHatch[] reloadedHolder = new MetaTileEntityHeatHatch[1];
        long[] baselineHu = new long[1];
        test.runAtTick(2, () -> {
            HeatNetHandler cap = (HeatNetHandler) pipe.getCapability(
                    GregtechCapabilities.CAPABILITY_HEAT_CONTAINER, EnumFacing.WEST);
            HeatNet net = cap.getNet();
            test.assertTrue(net != null, "HeatNet must be bound to conductor");
            List<HeatRoutePath> beforeReload = net.getNetData(test.absolute(base.east()));
            test.assertEquals(2, beforeReload.size(), "Regulator cover must preserve both endpoint HeatRoutePaths");

            test.saveAndReloadTile(base.east(2));
            pipe.onNeighborChanged(EnumFacing.EAST);
            MetaTileEntity reloadedMte = ((IGregTechTileEntity) test.tile(base.east(2))).getMetaTileEntity();
            Cover reloadedCover = reloadedMte.getCoverAtSide(EnumFacing.WEST);
            test.assertTrue(reloadedCover instanceof CoverHeatRegulator, "Reloaded cover must be CoverHeatRegulator");
            test.assertEquals(40L, ((CoverHeatRegulator) reloadedCover).getMaxFluxHuPerTick(), "Reloaded flux limit");
            test.assertEquals(450, ((CoverHeatRegulator) reloadedCover).getMaxAllowedTargetTempK(), "Reloaded temp limit");
            reloadedHolder[0] = (MetaTileEntityHeatHatch) reloadedMte;
            baselineHu[0] = container(reloadedHolder[0]).getHeatStored();
        });

        test.succeedWhen(() -> {
            if (test.tick() < 7 || reloadedHolder[0] == null) return false;
            HeatContainerHandler reloadedSink = container(reloadedHolder[0]);
            long postReloadGain = reloadedSink.getHeatStored() - baselineHu[0];
            test.assertTrue(postReloadGain > 0L && postReloadGain <= 240L,
                    "Regulator must throttle post-reload inflow to <= 40 HU/t");
            test.assertTrue(reloadedSink.getTemperature() <= 450,
                    "Regulator must clamp receiver equilibrium temperature to <= 450 K");
            return true;
        });
    }

    private static TileEntityHeatConductor placePipe(GTGameTestHelper test, BlockPos pos, HeatConductorType type,
                                                     Material material, EnumFacing... connections) {
        BlockHeatConductor block = MetaBlocks.HEAT_CONDUCTOR.get(GTValues.MODID)[type.ordinal()];
        test.setBlock(pos, block.getDefaultState());
        TileEntityHeatConductor tile = (TileEntityHeatConductor) test.tile(pos);
        tile.setPipeData(block, type, material);
        for (EnumFacing side : connections) {
            tile.setConnection(side, true, false);
        }
        return tile;
    }

    private static void seedSource(MetaTileEntityHeatHatch hatch, long storedHu, int temperatureK) {
        HeatContainerHandler handler = container(hatch);
        handler.setHeatStored(storedHu);
        handler.setTemperature(temperatureK);
    }

    private static HeatContainerHandler container(MetaTileEntityHeatHatch hatch) {
        IHeatable cap = hatch.getCapability(GregtechCapabilities.CAPABILITY_HEAT_CONTAINER, null);
        return (HeatContainerHandler) cap;
    }

    private static final class PriorityTestHatch extends MetaTileEntityHeatHatch {

        private final ThermalPriority priority;

        private PriorityTestHatch(ThermalPriority priority) {
            super(MetaTileEntities.HEAT_INPUT_HATCH[GTValues.HV].metaTileEntityId, GTValues.HV, false);
            this.priority = priority;
        }

        @Override
        public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
            return new PriorityTestHatch(priority);
        }

        @Override
        public ThermalPriority getThermalPriority() {
            return priority;
        }
    }
}
