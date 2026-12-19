package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.metatileentity.GCYMRecipeMapMultiblockController;
import gregtech.api.metatileentity.ITieredMetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.RecipeMapMultiblockController;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.common.ConfigHolder;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.util.ResourceLocation;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class GCYMMultiblockRecipeLogicMaxVoltageTest {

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

    private static IEnergyContainer hvEnergy() {
        IEnergyContainer energy = Mockito.mock(IEnergyContainer.class);
        when(energy.getInputVoltage()).thenReturn(GTValues.V[GTValues.HV]);
        return energy;
    }

    private static ITieredMetaTileEntity tieredHatch(int tier) {
        ITieredMetaTileEntity hatch = Mockito.mock(ITieredMetaTileEntity.class);
        when(hatch.getTier()).thenReturn(tier);
        return hatch;
    }

    @Test
    void plainControllerAppliesTieredHatchCapWhenTieredCasingsEnabled() {
        boolean prevTiered = ConfigHolder.globalMultiblocks.enableTieredCasings;
        ConfigHolder.globalMultiblocks.enableTieredCasings = true;
        try {
            PlainTieredController plain = new PlainTieredController(hvEnergy());
            GCYMMultiblockRecipeLogic logic = new GCYMMultiblockRecipeLogic(plain);
            assertEquals(GTValues.V[GTValues.HV], logic.getMaxVoltage());
            plain.hatches = Collections.singletonList(tieredHatch(GTValues.LV));
            assertEquals(GTValues.V[GTValues.LV], logic.getMaxVoltage());
            plain.hatches = Collections.singletonList(tieredHatch(GTValues.EV));
            assertEquals(GTValues.V[GTValues.HV], logic.getMaxVoltage());
        } finally {
            ConfigHolder.globalMultiblocks.enableTieredCasings = prevTiered;
        }
    }

    @Test
    void gcymControllerRespectsIsTieredAndTieredHatchCap() {
        boolean prevTiered = ConfigHolder.globalMultiblocks.enableTieredCasings;
        ConfigHolder.globalMultiblocks.enableTieredCasings = true;
        try {
            TieredGcymController ctrl = new TieredGcymController(hvEnergy());
            GCYMMultiblockRecipeLogic logic = new GCYMMultiblockRecipeLogic(ctrl);
            ctrl.tiered = false;
            ctrl.hatches = Collections.singletonList(tieredHatch(GTValues.LV));
            assertEquals(GTValues.V[GTValues.HV], logic.getMaxVoltage());
            ctrl.tiered = true;
            ctrl.hatches = Collections.emptyList();
            assertEquals(GTValues.V[GTValues.HV], logic.getMaxVoltage());
            ctrl.hatches = Collections.singletonList(tieredHatch(GTValues.LV));
            assertEquals(GTValues.V[GTValues.LV], logic.getMaxVoltage());
            ctrl.hatches = Collections.singletonList(tieredHatch(GTValues.EV));
            assertEquals(GTValues.V[GTValues.HV], logic.getMaxVoltage());
        } finally {
            ConfigHolder.globalMultiblocks.enableTieredCasings = prevTiered;
        }
    }

    private static final class PlainTieredController extends RecipeMapMultiblockController {
        final IEnergyContainer energy;
        List<ITieredMetaTileEntity> hatches = Collections.emptyList();
        PlainTieredController(IEnergyContainer energy) {
            super(new ResourceLocation("gregtech", "unit_test_gcym_mv_plain"), null);
            this.energy = energy;
        }
        @Override public IEnergyContainer getEnergyContainer() { return energy; }
        @Override @SuppressWarnings("unchecked") public <T> List<T> getAbilities(MultiblockAbility<T> ability) {
            return ability == MultiblockAbility.TIERED_HATCH ? (List<T>) hatches : super.getAbilities(ability);
        }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() { throw new UnsupportedOperationException(); }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart p) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return this; }
    }

    private static final class TieredGcymController extends GCYMRecipeMapMultiblockController {
        final IEnergyContainer energy;
        boolean tiered;
        List<ITieredMetaTileEntity> hatches = Collections.emptyList();
        TieredGcymController(IEnergyContainer energy) {
            super(new ResourceLocation("gregtech", "unit_test_gcym_mv_tiered"), (RecipeMap<?>) null);
            this.energy = energy;
        }
        @Override public IEnergyContainer getEnergyContainer() { return energy; }
        @Override public boolean isTiered() { return tiered; }
        @Override @SuppressWarnings("unchecked") public <T> List<T> getAbilities(MultiblockAbility<T> ability) {
            return ability == MultiblockAbility.TIERED_HATCH ? (List<T>) hatches : super.getAbilities(ability);
        }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() { throw new UnsupportedOperationException(); }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart p) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return this; }
    }
}
