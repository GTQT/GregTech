package gregtech.api.capability.impl;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.RecipeMapMultiblockController;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.logic.RecipeSlot;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class MultiblockRecipeLogicConsumeAndInvalidateMutantTest {

    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;

    @BeforeAll
    static void initMarker() {
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        prevStone = Materials.Stone;
        if (Materials.Stone == null) Materials.Stone = MarkerMaterials.Empty;
    }

    @AfterAll
    static void restoreMarker() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
    }

    @Test
    void allocateSlotParallelAndConsumeMultipliedInputsRespectNonConsumables() {
        RecipeMap<SimpleRecipeBuilder> map = testMap("mrl_ci_consume");
        if (map.getRecipeList().isEmpty()) map.recipeBuilder().notConsumable(new ItemStack(Items.STICK, 1))
                .inputs(new ItemStack(Items.IRON_INGOT, 1)).outputs(new ItemStack(Items.GOLD_INGOT, 1))
                .duration(20).EUt(32).buildAndRegister();
        Recipe recipe = map.getRecipeList().iterator().next();
        StubLogic logic = new StubLogic(new StubController(map), Mockito.mock(IEnergyContainer.class));
        ItemStackHandler in = new ItemStackHandler(3);
        in.setStackInSlot(0, new ItemStack(Items.STICK, 1));
        in.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 2));
        in.setStackInSlot(2, new ItemStack(Items.IRON_INGOT, 2));
        assertNull(logic.allocateSlotParallel(new RecipeSlot(0), recipe, map, in, new FluidTankList(false), 16L, 4, 0));
        assertNotNull(logic.allocateSlotParallel(new RecipeSlot(0), recipe, map, in, new FluidTankList(false), 128L, 4, 0));
        assertTrue(logic.consumeRecipeInputs(recipe, in, new FluidTankList(false), 3));
        assertEquals(1, in.getStackInSlot(0).getCount());
        assertEquals(0, in.getStackInSlot(1).getCount());
        assertEquals(1, in.getStackInSlot(2).getCount());
        assertTrue(MultiblockRecipeLogic.consumeMultipliedInputs(recipe, in, new FluidTankList(false), 1));
        assertEquals(0, in.getStackInSlot(2).getCount());
    }

    @Test
    void displayNameAndInvalidateAndProgressCoverAllBranches() {
        RecipeMap<SimpleRecipeBuilder> map = testMap("mrl_ci_disp");
        if (map.getRecipeList().isEmpty()) map.recipeBuilder().inputs(new ItemStack(Items.IRON_INGOT, 1))
                .outputs(new ItemStack(Items.GOLD_INGOT, 1)).duration(20).EUt(32).buildAndRegister();
        Recipe recipe = map.getRecipeList().iterator().next();
        StubLogic logic = new StubLogic(new StubController(map), Mockito.mock(IEnergyContainer.class));
        ItemStack gold = new ItemStack(Items.GOLD_INGOT);
        FluidStack water = new FluidStack(RecipeUnitTestFixtures.testFluid("mrl_ci_water"), 10);
        assertEquals(gold.getDisplayName(), logic.getRecipeDisplayName(recipe, map, Collections.singletonList(gold), Collections.emptyList()));
        assertEquals(water.getLocalizedName(), logic.getRecipeDisplayName(recipe, map, Collections.emptyList(), Collections.singletonList(water)));
        assertEquals(new ItemStack(Items.IRON_INGOT).getDisplayName(),
                logic.getRecipeDisplayName(recipe, map, Collections.emptyList(), Collections.emptyList()));
        ItemStackHandler in = new ItemStackHandler(1);
        logic.setProgressTime(5);
        logic.crossRecipeSchedulerActive = true;
        logic.invalidatedInputList.add(in);
        assertEquals(5, logic.getProgress());
        logic.invalidate();
        assertEquals(0, logic.getProgress());
        assertTrue(logic.invalidatedInputList.isEmpty());
    }

    @SuppressWarnings("unchecked")
    private static RecipeMap<SimpleRecipeBuilder> testMap(String name) {
        RecipeMap<?> existing = RecipeMap.getByName(name);
        return existing != null ? (RecipeMap<SimpleRecipeBuilder>) existing
                : new RecipeMap<>(name, new SimpleRecipeBuilder(), m -> null, 3, 2, 1, 1);
    }

    private static final class StubController extends RecipeMapMultiblockController {
        StubController(RecipeMap<?> map) { super(new ResourceLocation("gregtech", "unit_test_mrl_ci_ctrl"), map); }
        @Override public boolean isStructureFormed() { return true; }
        @Override public boolean hasMaintenanceMechanics() { return false; }
        @Override public boolean hasMufflerMechanics() { return false; }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() { throw new UnsupportedOperationException(); }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart sourcePart) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return null; }
    }

    private static final class StubLogic extends MultiblockRecipeLogic {
        private final IEnergyContainer container;
        private final ItemStackHandler outputs = new ItemStackHandler(2);
        private final FluidTankList fluids = new FluidTankList(false);
        StubLogic(StubController c, IEnergyContainer e) { super(c); this.container = e; }
        @Override public IEnergyContainer getEnergyContainer() { return container; }
        @Override protected IItemHandlerModifiable getOutputInventory() { return outputs; }
        @Override protected IMultipleTankHandler getOutputTank() { return fluids; }
    }
}
