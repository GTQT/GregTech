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
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class MultiblockRecipeLogicDistinctMutantTest {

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
    void distinctSearchSelectsWinningBusCachesPreviousAndInvalidatesNullMap() {
        RecipeMap<SimpleRecipeBuilder> map = testMap("mrl_dist_win");
        if (map.getRecipeList().isEmpty()) map.recipeBuilder().inputs(new ItemStack(Items.IRON_INGOT, 1))
                .outputs(new ItemStack(Items.GOLD_INGOT, 1)).duration(20).EUt(32).buildAndRegister();
        Recipe r = map.getRecipeList().iterator().next();
        ItemStackHandler bus0 = new ItemStackHandler(1), bus1 = new ItemStackHandler(1), bus2 = new ItemStackHandler(1);
        bus1.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));
        bus2.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));
        StubLogic logic = new StubLogic(new StubController(map), mockEnergy(), Arrays.asList(bus0, bus1, bus2));
        logic.nullMapBus = bus0;
        logic.trySearchNewRecipe();
        assertTrue(logic.invalidatedInputList.contains(bus0));
        assertEquals(1, logic.lastRecipeIndex);
        assertSame(map, logic.getRecipeMap());
        assertEquals(RecipeFailure.NONE, logic.getRecipeFailure());
        logic.invalidatedInputList.clear();
        logic.lastRecipeIndex = 1;
        logic.previousRecipe = r;
        logic.trySearchNewRecipe();
        assertEquals(1, logic.lastRecipeIndex);
        assertEquals(0, bus1.getStackInSlot(0).getCount());
    }

    @Test
    void checkRecipeDeserializeNbtAndDistinctConditionFallbackDelegate() {
        RecipeMap<SimpleRecipeBuilder> map = testMap("mrl_dist_check");
        if (map.getRecipeList().isEmpty()) map.recipeBuilder().inputs(new ItemStack(Items.IRON_INGOT, 1))
                .outputs(new ItemStack(Items.GOLD_INGOT, 1)).duration(20).EUt(32).buildAndRegister();
        Recipe r = map.getRecipeList().iterator().next();
        ItemStackHandler bus = new ItemStackHandler(1);
        bus.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 1));
        StubController ctrl = new StubController(map);
        StubLogic logic = new StubLogic(ctrl, mockEnergy(), Collections.singletonList(bus));
        ctrl.checkResult = false;
        assertFalse(logic.checkRecipe(r));
        assertFalse(logic.checkRecipe(r, new ItemStackHandler(1), new FluidTankList(false)));
        logic.trySearchNewRecipe();
        assertEquals(RecipeFailureCode.CUSTOM, logic.getRecipeFailure().getCode());
        ctrl.checkResult = true;
        assertTrue(logic.checkRecipe(r));
        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean("WorkEnabled", false);
        tag.setBoolean("Batch", true);
        logic.deserializeNBT(tag);
        assertFalse(logic.isWorkingEnabled());
        assertTrue(logic.isBatchEnable());
        logic.nullMapBus = bus;
        assertNull(logic.getRecipeMapForInput(bus));
        assertSame(map, logic.getRecipeMap());
    }

    private static IEnergyContainer mockEnergy() {
        IEnergyContainer c = Mockito.mock(IEnergyContainer.class);
        Mockito.when(c.getInputVoltage()).thenReturn(128L);
        Mockito.when(c.getInputAmperage()).thenReturn(1L);
        return c;
    }

    @SuppressWarnings("unchecked")
    private static RecipeMap<SimpleRecipeBuilder> testMap(String name) {
        RecipeMap<?> existing = RecipeMap.getByName(name);
        return existing != null ? (RecipeMap<SimpleRecipeBuilder>) existing
                : new RecipeMap<>(name, new SimpleRecipeBuilder(), m -> null, 2, 2, 1, 1);
    }

    private static final class StubController extends RecipeMapMultiblockController {
        boolean checkResult = true;
        StubController(RecipeMap<?> map) { super(new ResourceLocation("gregtech", "unit_test_mrl_dist_ctrl"), map); }
        @Override public boolean checkRecipe(@NotNull Recipe r, boolean c) { return checkResult; }
        @Override public boolean isStructureFormed() { return true; }
        @Override public boolean hasMaintenanceMechanics() { return false; }
        @Override public boolean hasMufflerMechanics() { return false; }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() { throw new UnsupportedOperationException(); }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart sourcePart) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return null; }
    }

    private static final class StubLogic extends MultiblockRecipeLogic {
        private final IEnergyContainer container;
        private final List<IItemHandlerModifiable> buses;
        private final ItemStackHandler outputs = new ItemStackHandler(2);
        private final FluidTankList fluids = new FluidTankList(false);
        IItemHandler nullMapBus;
        StubLogic(StubController c, IEnergyContainer e, List<IItemHandlerModifiable> buses) {
            super(c);
            this.container = e;
            this.buses = buses;
        }
        @Override public boolean usesParallelScheduler() { return false; }
        @Override protected boolean shouldUseDistinctInputBuses() { return true; }
        @Override protected short getHatchColorsMask() { return 0; }
        @Override protected @NotNull List<IItemHandlerModifiable> getInputBuses() { return buses; }
        @Override protected @Nullable RecipeMap<?> getRecipeMapForInput(IItemHandler b) { return b == nullMapBus ? null : getConfiguredRecipeMap(); }
        @Override protected IMultipleTankHandler getInputTank(IItemHandler b) { return fluids; }
        @Override public IEnergyContainer getEnergyContainer() { return container; }
        @Override protected long getEnergyStored() { return 100_000L; }
        @Override protected long getEnergyCapacity() { return 100_000L; }
        @Override protected boolean drawEnergy(long e, boolean sim) { return true; }
        @Override protected IItemHandlerModifiable getOutputInventory() { return outputs; }
        @Override protected IMultipleTankHandler getOutputTank() { return fluids; }
    }
}
