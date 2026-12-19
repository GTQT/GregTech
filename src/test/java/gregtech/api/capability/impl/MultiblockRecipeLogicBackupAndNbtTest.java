package gregtech.api.capability.impl;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.items.metaitem.stats.UpgradeKitType;
import gregtech.api.metatileentity.IUpgradeSlots;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.RecipeMapMultiblockController;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.logic.CrossRecipeParallelScheduler;
import gregtech.api.recipes.logic.RecipeSlot;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.common.ConfigHolder;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class MultiblockRecipeLogicBackupAndNbtTest {

    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;
    private final boolean prevResetOnPowerLoss = ConfigHolder.machines.resetRecipeOnPowerLoss;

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

    @AfterEach
    void restoreConfig() { ConfigHolder.machines.resetRecipeOnPowerLoss = prevResetOnPowerLoss; }

    @Test
    void backupCapacitorPreservesActiveRecipeWithProgressOne() {
        ConfigHolder.machines.resetRecipeOnPowerLoss = true;
        BackupHatch hatch = new BackupHatch(1);
        StubController controller = new StubController(testMap("mrl_backup_cap"), hatch);
        MultiblockRecipeLogic logic = new MultiblockRecipeLogic(controller);
        logic.setProgressTime(10);
        logic.setMaxProgress(20);
        logic.setActive(true);

        logic.decreaseProgress(true);
        assertEquals(0, hatch.capacitors);
        assertEquals(1, logic.getProgress());
        assertTrue(logic.isActive());
        assertNotNull(controller.lastNotice);

        logic.decreaseProgress(true);
        assertEquals(0, logic.getProgress());
        assertFalse(logic.isActive());
    }

    @Test
    void deserializeNbtClearsStaleCrossRecipeSchedulerWhenInactiveOrMissing() {
        StubController controller = new StubController(testMap("mrl_nbt_clear"), null);
        MultiblockRecipeLogic logic = new MultiblockRecipeLogic(controller);
        CrossRecipeParallelScheduler scheduler = logic.getOrCreateScheduler();
        RecipeSlot slot = scheduler.acquireSlot();
        assertNotNull(slot);
        slot.startRecipe(RecipeUnitTestFixtures.recipe(20, 32L), 20, 32L,
                Collections.emptyList(), Collections.emptyList(), 1);
        logic.crossRecipeSchedulerActive = true;

        NBTTagCompound inactiveTag = new NBTTagCompound();
        inactiveTag.setBoolean("crossRecipeActive", false);
        logic.deserializeNBT(inactiveTag);
        assertFalse(logic.crossRecipeSchedulerActive);
        assertNull(logic.getCrossRecipeScheduler());
        assertFalse(scheduler.hasActiveSlots());

        CrossRecipeParallelScheduler activeAgain = logic.getOrCreateScheduler();
        activeAgain.acquireSlot().startRecipe(RecipeUnitTestFixtures.recipe(20, 32L), 20, 32L,
                Collections.emptyList(), Collections.emptyList(), 1);
        logic.crossRecipeSchedulerActive = true;
        NBTTagCompound missingTag = new NBTTagCompound();
        missingTag.setBoolean("crossRecipeActive", true);
        logic.deserializeNBT(missingTag);
        assertFalse(logic.crossRecipeSchedulerActive);
        assertNull(logic.getCrossRecipeScheduler());
    }

    @Test
    void serializeAndDeserializeRestoresActiveCrossRecipeScheduler() {
        StubController controller = new StubController(testMap("mrl_nbt_roundtrip"), null);
        MultiblockRecipeLogic src = new MultiblockRecipeLogic(controller);
        src.setParallelLimit(4);
        RecipeSlot slot = src.getOrCreateScheduler().acquireSlot();
        assertNotNull(slot);
        slot.startRecipe(RecipeUnitTestFixtures.recipe(20, 32L), 20, 32L,
                Collections.emptyList(), Collections.emptyList(), 2);
        src.crossRecipeSchedulerActive = true;
        src.setProgressTime(1);

        NBTTagCompound saved = src.serializeNBT();
        MultiblockRecipeLogic dst = new MultiblockRecipeLogic(controller);
        dst.setParallelLimit(4);
        dst.deserializeNBT(saved);
        assertTrue(dst.crossRecipeSchedulerActive);
        assertNotNull(dst.getCrossRecipeScheduler());
        assertTrue(dst.getCrossRecipeScheduler().hasActiveSlots());
    }

    @SuppressWarnings("unchecked")
    private static RecipeMap<SimpleRecipeBuilder> testMap(String name) {
        RecipeMap<?> existing = RecipeMap.getByName(name);
        return existing != null ? (RecipeMap<SimpleRecipeBuilder>) existing
                : new RecipeMap<>(name, new SimpleRecipeBuilder(), m -> null, 1, 1, 0, 0);
    }

    private static final class BackupHatch implements IEnergyContainer, IUpgradeSlots {

        private final ItemStackHandler inv = new ItemStackHandler(4);
        int capacitors;

        BackupHatch(int capacitors) { this.capacitors = capacitors; }

        @Override public @NotNull IItemHandlerModifiable getUpgradeInventory() { return inv; }
        @Override public boolean consumeUpgradeKit(@NotNull UpgradeKitType type) {
            if (type != UpgradeKitType.BACKUP_CAPACITOR || capacitors <= 0) return false;
            capacitors--;
            return true;
        }
        @Override public long acceptEnergyFromNetwork(EnumFacing side, long v, long a) { return 0; }
        @Override public boolean inputsEnergy(EnumFacing side) { return true; }
        @Override public long changeEnergy(long diff) { return 0; }
        @Override public long getEnergyStored() { return 0; }
        @Override public long getEnergyCapacity() { return 1000L; }
        @Override public long getInputAmperage() { return 1L; }
        @Override public long getInputVoltage() { return 32L; }
    }

    private static final class StubController extends RecipeMapMultiblockController {

        private final IEnergyContainer hatch;
        String lastNotice;

        StubController(RecipeMap<?> map, IEnergyContainer hatch) {
            super(new ResourceLocation("gregtech", "unit_test_mrl_backup_ctrl"), map);
            this.hatch = hatch;
        }

        @Override @SuppressWarnings("unchecked")
        public <T> List<T> getAbilities(MultiblockAbility<T> ability) {
            return ability == MultiblockAbility.INPUT_ENERGY && hatch != null
                    ? Collections.singletonList((T) hatch) : Collections.emptyList();
        }
        @Override public void noticePlayer(String message) { this.lastNotice = message; }
        @Override public @NotNull ItemStack getStackForm(int amount) { return new ItemStack(Items.STICK, amount); }
        @Override public boolean isStructureFormed() { return true; }
        @Override public boolean hasMaintenanceMechanics() { return false; }
        @Override public boolean hasMufflerMechanics() { return false; }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() { throw new UnsupportedOperationException(); }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart sourcePart) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) { return null; }
    }
}
