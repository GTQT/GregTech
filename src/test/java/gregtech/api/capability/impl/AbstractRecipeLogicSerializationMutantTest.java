package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class AbstractRecipeLogicSerializationMutantTest {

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
    void serializeNbtWritesToggleKeysAndOmitsProgressKeysWhenIdle() {
        StubLogic logic = new StubLogic();
        logic.setWorkingEnabled(false);
        logic.setCanRecipeProgress(false);
        logic.setBatchEnable(true);
        logic.setRecipeLockEnable(true);
        logic.setOverflowMode(true);
        logic.setEnergyLackWarningEnable(true);
        logic.setMaximumOverclockVoltage(GTValues.V[GTValues.HV]);
        NBTTagCompound idle = logic.serializeNBT();
        assertTrue(idle.getBoolean("Batch") && idle.getBoolean("LockRecipe") && idle.getBoolean("overflowMode"));
        assertTrue(idle.getBoolean("lackEnergyWarning") && idle.getBoolean("AllowOverclocking"));
        assertFalse(idle.getBoolean("WorkEnabled") || idle.getBoolean("CanRecipeProgress"));
        assertEquals(GTValues.V[GTValues.HV], idle.getLong("OverclockVoltage"));
        assertFalse(idle.hasKey("Progress"));
    }

    @Test
    void serializeNbtWritesAllActiveProgressOutputAndChancedKeys() {
        FluidStack water = new FluidStack(RecipeUnitTestFixtures.testFluid("arl_ser_water"), 125);
        StubLogic logic = new StubLogic();
        logic.setProgressTime(7);
        logic.setMaxProgress(30);
        logic.setRecipeEUt(96L);
        logic.singleTotalOperations = 4;
        logic.singleRecipeExtraData.setString("k", "v");
        logic.setItemOutputs(Collections.singletonList(new ItemStack(Items.IRON_INGOT, 3)));
        logic.setFluidOutputs(Collections.singletonList(water));
        logic.setNonChancedItemAmt(1);
        logic.setNonChancedFluidAmt(1);
        logic.setChancedItemOutputs(Collections.singletonList(Pair.of(new ItemStack(Items.GOLD_INGOT), 5500)));
        logic.setChancedFluidOutputs(Collections.singletonList(Pair.of(water, 4500)));
        NBTTagCompound active = logic.serializeNBT();
        assertEquals(7, active.getInteger("Progress"));
        assertEquals(30, active.getInteger("MaxProgress"));
        assertEquals(96L, active.getLong("RecipeEUt"));
        assertEquals(4, active.getInteger("SingleTotalOperations"));
        assertEquals("v", active.getCompoundTag("singleRecipeExtraData").getString("k"));
        assertEquals(1, active.getTagList("ItemOutputs", Constants.NBT.TAG_COMPOUND).tagCount());
        assertEquals(1, active.getTagList("FluidOutputs", Constants.NBT.TAG_COMPOUND).tagCount());
        assertEquals(1, active.getInteger("nonChancedItemAmt"));
        assertEquals(1, active.getInteger("nonChancedFluidAmt"));
        assertEquals(5500, active.getTagList("chancedItemOutputs", Constants.NBT.TAG_COMPOUND).getCompoundTagAt(0).getInteger("chance"));
        assertEquals(4500, active.getTagList("chancedFluidOutputs", Constants.NBT.TAG_COMPOUND).getCompoundTagAt(0).getInteger("chance"));
    }

    @Test
    void deserializeNbtRestoresSingleOpsExtraDataAndFallbackCounts() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("Progress", 3);
        tag.setInteger("MaxProgress", 15);
        tag.setInteger("SingleTotalOperations", 6);
        NBTTagCompound extra = new NBTTagCompound();
        extra.setInteger("tier", 2);
        tag.setTag("singleRecipeExtraData", extra);
        StubLogic dst = new StubLogic();
        dst.deserializeNBT(tag);
        assertEquals(6, dst.singleTotalOperations);
        assertEquals(2, dst.singleRecipeExtraData.getInteger("tier"));
        assertFalse(dst.serializeNBT().getCompoundTag("singleRecipeExtraData").isEmpty());
        tag.removeTag("SingleTotalOperations");
        tag.removeTag("singleRecipeExtraData");
        dst.setParallelRecipesPerformed(5);
        dst.deserializeNBT(tag);
        assertEquals(5, dst.singleTotalOperations);
        assertTrue(dst.singleRecipeExtraData.isEmpty());
        assertFalse(dst.serializeNBT().hasKey("singleRecipeExtraData"));
    }

    @Test
    void failureGettersClearAndDefaultAccessorsBehaveAccurately() {
        StubLogic logic = new StubLogic();
        assertEquals(GregtechDataCodes.ABSTRACT_WORKABLE_TRAIT, logic.getName());
        assertTrue(logic.isCanRecipeProgress() && logic.shouldReportConditionFailureFallback());
        logic.setCanRecipeProgress(false);
        assertFalse(logic.isCanRecipeProgress());
        logic.setItemOutputs(Collections.singletonList(new ItemStack(Items.STICK, 2)));
        assertEquals(2, logic.getItemOutputs().get(0).getCount());
        logic.setParallelRecipesPerformed(3);
        assertEquals(3, logic.getParallelRecipesPerformed());
        logic.setRecipeFailure(RecipeFailureCode.LOW_POWER);
        logic.whyFailed = "";
        assertEquals(RecipeFailure.NONE, logic.getRecipeFailure());
        logic.setWhyFailed("stale");
        logic.clearRecipeFailure();
        assertEquals("", logic.whyFailed);
        assertEquals(RecipeFailure.NONE, logic.getRecipeFailure());
        logic.setRecipeFailure(RecipeFailureCode.OUTPUT_FULL);
        logic.whyFailed = "";
        logic.clearRecipeFailure();
        assertEquals(RecipeFailure.NONE, logic.getRecipeFailure());
        assertEquals(0, logic.getRecipeConditions().size());
    }

    private static final class StubMte extends MetaTileEntity {
        StubMte() { super(new ResourceLocation("gregtech", "unit_test_arl_ser_mte")); }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return new StubMte(); }
    }

    private static final class StubLogic extends AbstractRecipeLogic {
        private final ItemStackHandler items = new ItemStackHandler(2);
        private final FluidTankList fluids = new FluidTankList(false);
        StubLogic() { super(new StubMte(), null); }
        @Override protected IItemHandlerModifiable getInputInventory() { return items; }
        @Override protected IItemHandlerModifiable getOutputInventory() { return items; }
        @Override protected IMultipleTankHandler getInputTank() { return fluids; }
        @Override protected IMultipleTankHandler getOutputTank() { return fluids; }
    }
}
