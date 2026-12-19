package gregtech.api.capability.impl;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.category.GTRecipeCategory;
import gregtech.api.recipes.chance.output.ChancedOutputList;
import gregtech.api.recipes.chance.output.ChancedOutputLogic;
import gregtech.api.recipes.chance.output.impl.ChancedFluidOutput;
import gregtech.api.recipes.chance.output.impl.ChancedItemOutput;
import gregtech.api.recipes.logic.IRecipeCondition;
import gregtech.api.recipes.logic.RecipeExecutionContext;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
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
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class AbstractRecipeLogicSetupMutantTest {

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
    void setupRecipePopulatesChancedOutputsRunsStartHookAndRespectsActiveFlag() {
        RecipeMap<SimpleRecipeBuilder> map = testMap("arl_ser_setup");
        Recipe recipe = chancedRecipe(new FluidStack(RecipeUnitTestFixtures.testFluid("arl_ser_setup_water"), 50));
        StubLogic logic = new StubLogic(map);
        AtomicInteger started = new AtomicInteger();
        logic.addRecipeCondition(new IRecipeCondition() {
            @Override public @NotNull String getConditionId() { return "start_probe"; }
            @Override public void onRecipeStart(@NotNull RecipeExecutionContext ctx) { started.incrementAndGet(); }
        });
        logic.getOcResult().init(32L, 20);
        logic.setupRecipe(recipe);
        assertTrue(logic.isActive());
        assertEquals(1, started.get());
        assertEquals(1, logic.getChancedItemOutputs().size());
        assertEquals(1, logic.getChancedFluidOutputs().size());
        assertEquals(2, logic.getItemOutputs().size());
        assertEquals(2, logic.getItemOutputs().get(0).getCount());
        assertEquals(2, logic.getFluidOutputs().size());
        logic.setActive(false);
        logic.wasActiveAndNeedsUpdate = true;
        logic.setupRecipe(recipe);
        assertFalse(logic.isActive());
        assertFalse(logic.wasActiveAndNeedsUpdate);
    }

    private static Recipe chancedRecipe(FluidStack water) {
        GTRecipeCategory cat = GTRecipeCategory.create("gregtech", "arl_setup_cat", "arl_setup", Mockito.mock(RecipeMap.class));
        return new Recipe(Collections.emptyList(), Collections.singletonList(new ItemStack(Items.IRON_INGOT, 2)),
                new ChancedOutputList<>(ChancedOutputLogic.OR,
                        Collections.singletonList(new ChancedItemOutput(new ItemStack(Items.GOLD_INGOT), 10_000, 0))),
                Collections.emptyList(), Collections.singletonList(water),
                new ChancedOutputList<>(ChancedOutputLogic.OR,
                        Collections.singletonList(new ChancedFluidOutput(water, 10_000, 0))),
                Collections.singletonList(ItemStack.EMPTY), 20, 32L, false, new RecipePropertyStorageImpl(), cat);
    }

    @SuppressWarnings("unchecked")
    private static RecipeMap<SimpleRecipeBuilder> testMap(String name) {
        RecipeMap<?> existing = RecipeMap.getByName(name);
        return existing != null ? (RecipeMap<SimpleRecipeBuilder>) existing
                : new RecipeMap<>(name, new SimpleRecipeBuilder(), m -> null, 1, 2, 0, 2);
    }

    private static final class StubMte extends MetaTileEntity {
        StubMte() { super(new ResourceLocation("gregtech", "unit_test_arl_setup_mte")); }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return new StubMte(); }
    }

    private static final class StubLogic extends AbstractRecipeLogic {
        private final ItemStackHandler items = new ItemStackHandler(2);
        private final FluidTankList fluids = new FluidTankList(false);
        StubLogic(RecipeMap<?> map) { super(new StubMte(), map); }
        @Override protected IItemHandlerModifiable getInputInventory() { return items; }
        @Override protected IItemHandlerModifiable getOutputInventory() { return items; }
        @Override protected IMultipleTankHandler getInputTank() { return fluids; }
        @Override protected IMultipleTankHandler getOutputTank() { return fluids; }
    }
}
