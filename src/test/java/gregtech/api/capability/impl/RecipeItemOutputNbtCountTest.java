package gregtech.api.capability.impl;

import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.recipes.logic.CrossRecipeParallelScheduler;
import gregtech.api.recipes.logic.RecipeSlot;
import gregtech.api.util.GTUtility;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class RecipeItemOutputNbtCountTest {

    private static final int[] ROUND_TRIP_COUNTS = { 1, 64, 127, 128, 255, 256, 1024 };

    @Test
    void helperRoundTripsAllCountsWithoutSignedByteOverflow() {
        for (int count : ROUND_TRIP_COUNTS) {
            ItemStack original = new ItemStack(Items.DYE, count, 4);
            original.setTagInfo("label", new NBTTagCompound());
            NBTTagCompound tag = GTUtility.writeItemStackWithIntCount(original);
            assertEquals(count, tag.getInteger(GTUtility.NBT_EXACT_ITEM_COUNT));
            assertEquals(count > Byte.MAX_VALUE ? (byte) 1 : (byte) count, tag.getByte("Count"));

            ItemStack restored = GTUtility.readItemStackWithIntCount(tag);
            assertFalse(restored.isEmpty(), "count=" + count);
            assertEquals(Items.DYE, restored.getItem());
            assertEquals(4, restored.getMetadata());
            assertEquals(count, restored.getCount());
            assertTrue(restored.hasTagCompound() && restored.getTagCompound().hasKey("label"));
        }
    }

    @Test
    void helperPreservesLegacyTagsAndRejectsEmptyOrInvalidEntries() {
        for (int legacyCount : new int[] { 1, 64, 127 }) {
            NBTTagCompound legacy = new ItemStack(Items.IRON_INGOT, legacyCount).writeToNBT(new NBTTagCompound());
            assertFalse(legacy.hasKey(GTUtility.NBT_EXACT_ITEM_COUNT));
            ItemStack restored = GTUtility.readItemStackWithIntCount(legacy);
            assertEquals(Items.IRON_INGOT, restored.getItem());
            assertEquals(legacyCount, restored.getCount());
        }

        assertTrue(GTUtility.readItemStackWithIntCount(GTUtility.writeItemStackWithIntCount(ItemStack.EMPTY)).isEmpty());

        NBTTagCompound zeroExact = new ItemStack(Items.IRON_INGOT, 1).writeToNBT(new NBTTagCompound());
        zeroExact.setInteger(GTUtility.NBT_EXACT_ITEM_COUNT, 0);
        assertTrue(GTUtility.readItemStackWithIntCount(zeroExact).isEmpty());

        NBTTagCompound airWithExact = new NBTTagCompound();
        airWithExact.setString("id", "minecraft:air");
        airWithExact.setByte("Count", (byte) 1);
        airWithExact.setInteger(GTUtility.NBT_EXACT_ITEM_COUNT, 256);
        assertTrue(GTUtility.readItemStackWithIntCount(airWithExact).isEmpty());
    }

    @Test
    void schedulerSlotRoundTripsOversizedItemOutputsAcrossNbt() {
        CrossRecipeParallelScheduler src = new CrossRecipeParallelScheduler(8);
        RecipeSlot slot = src.acquireSlot();
        List<ItemStack> outputs = Arrays.asList(
                new ItemStack(Items.IRON_INGOT, 128),
                new ItemStack(Items.GOLD_INGOT, 255),
                new ItemStack(Items.DIAMOND, 256),
                new ItemStack(Items.EMERALD, 1024));
        slot.startRecipe(RecipeUnitTestFixtures.recipe(20, 32), 20, 32, outputs, Collections.emptyList(), 8);

        CrossRecipeParallelScheduler restored = new CrossRecipeParallelScheduler(1);
        restored.deserializeNBT(src.serializeNBT());
        List<ItemStack> loaded = restored.getActiveSlots().get(0).getItemOutputs();
        assertEquals(4, loaded.size());
        assertEquals(128, loaded.get(0).getCount());
        assertEquals(255, loaded.get(1).getCount());
        assertEquals(256, loaded.get(2).getCount());
        assertEquals(1024, loaded.get(3).getCount());
    }

    @Test
    void abstractRecipeLogicRoundTripsOversizedOutputsAndChancedOutputs() {
        StubLogic src = new StubLogic();
        src.setActiveOutputs(Arrays.asList(
                new ItemStack(Items.IRON_INGOT, 128),
                new ItemStack(Items.COAL, 256),
                new ItemStack(Items.REDSTONE, 1024)),
                Collections.singletonList(Pair.of(new ItemStack(Items.GLOWSTONE_DUST, 255), 5000)));

        StubLogic restored = new StubLogic();
        restored.deserializeNBT(src.serializeNBT());
        assertEquals(128, restored.getItemOutputs().get(0).getCount());
        assertEquals(256, restored.getItemOutputs().get(1).getCount());
        assertEquals(1024, restored.getItemOutputs().get(2).getCount());
        assertEquals(255, restored.getChancedItemOutputs().get(0).getKey().getCount());
        assertEquals(5000, restored.getChancedItemOutputs().get(0).getValue().intValue());
    }

    private static final class StubMetaTileEntity extends MetaTileEntity {
        StubMetaTileEntity() { super(new ResourceLocation("gregtech", "unit_test_nbt_count_mte")); }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return new StubMetaTileEntity(); }
    }

    private static final class StubLogic extends AbstractRecipeLogic {
        private final ItemStackHandler items = new ItemStackHandler(1);
        private final FluidTankList fluids = new FluidTankList(false);

        StubLogic() { super(new StubMetaTileEntity(), null); }

        void setActiveOutputs(List<ItemStack> outputs, List<Pair<ItemStack, Integer>> chanced) {
            this.progressTime = 1;
            this.maxProgressTime = 20;
            this.recipeEUt = 32L;
            setItemOutputs(outputs);
            setChancedItemOutputs(chanced);
        }

        @Override protected IItemHandlerModifiable getInputInventory() { return items; }
        @Override protected IItemHandlerModifiable getOutputInventory() { return items; }
        @Override protected IMultipleTankHandler getInputTank() { return fluids; }
        @Override protected IMultipleTankHandler getOutputTank() { return fluids; }
        @Override protected long getEnergyInputPerSecond() { return 0; }
        @Override protected long getEnergyStored() { return 0; }
        @Override protected long getEnergyCapacity() { return 0; }
        @Override public long getMaxVoltage() { return 32L; }
        @Override protected boolean drawEnergy(long recipeEUt, boolean simulate) { return true; }
    }
}
