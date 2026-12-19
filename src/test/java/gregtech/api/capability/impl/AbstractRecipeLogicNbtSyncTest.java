package gregtech.api.capability.impl;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.metatileentity.MTETrait;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeadlessServerWorld;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import io.netty.buffer.Unpooled;
import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Collections;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class AbstractRecipeLogicNbtSyncTest {

    @Test
    void lackEnergyWarningSyncsViaCustomDataAndInitialSync() {
        StubMetaTileEntity serverMte = new StubMetaTileEntity();
        StubLogic server = new StubLogic(serverMte);
        server.setActive(true);
        server.setWorkingEnabled(false);
        server.setBatchEnable(true);
        server.setRecipeLockEnable(true);
        server.setOverflowMode(true);
        server.setEnergyLackWarningEnable(true);
        assertEquals(GregtechDataCodes.LACK_ENERGY_WARNING, serverMte.lastDataId);

        StubLogic client = new StubLogic(new StubMetaTileEntity());
        PacketBuffer custom = new PacketBuffer(Unpooled.buffer());
        serverMte.lastWriter.accept(custom);
        client.receiveCustomData(GregtechDataCodes.LACK_ENERGY_WARNING, custom);
        assertTrue(client.isEnergyLackWarningEnable());

        StubLogic joined = new StubLogic(new StubMetaTileEntity());
        PacketBuffer initial = new PacketBuffer(Unpooled.buffer());
        server.writeInitialSyncData(initial);
        joined.receiveInitialSyncData(initial);
        assertTrue(joined.isActive());
        assertFalse(joined.isWorkingEnabled());
        assertTrue(joined.isBatchEnable());
        assertTrue(joined.isRecipeLockEnable());
        assertTrue(joined.isOverflowMode());
        assertTrue(joined.isEnergyLackWarningEnable());
    }

    @Test
    void deserializeNbtClampsMinValueEUtAndFiltersNullFluids() {
        FluidStack water = new FluidStack(RecipeUnitTestFixtures.testFluid("arl_nbt_water"), 250);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("Progress", 5);
        tag.setInteger("MaxProgress", 20);
        tag.setLong("RecipeEUt", Long.MIN_VALUE);
        NBTTagList fluids = new NBTTagList();
        fluids.appendTag(new NBTTagCompound());
        fluids.appendTag(water.writeToNBT(new NBTTagCompound()));
        tag.setTag("FluidOutputs", fluids);
        NBTTagList chancedFluids = new NBTTagList();
        NBTTagCompound badChanced = new NBTTagCompound();
        badChanced.setInteger("chance", 5000);
        chancedFluids.appendTag(badChanced);
        NBTTagCompound goodChanced = water.writeToNBT(new NBTTagCompound());
        goodChanced.setInteger("chance", 7500);
        chancedFluids.appendTag(goodChanced);
        tag.setTag("chancedFluidOutputs", chancedFluids);
        StubLogic logic = new StubLogic(new StubMetaTileEntity());
        logic.deserializeNBT(tag);
        assertEquals(Long.MAX_VALUE, logic.getRecipeEUt());
        assertEquals(1, logic.getFluidOutputs().size());
        assertEquals(250, logic.getFluidOutputs().get(0).amount);
        assertEquals(1, logic.getChancedFluidOutputs().size());
        assertEquals(7500, logic.getChancedFluidOutputs().get(0).getValue());
        assertEquals(5, logic.serializeNBT().getInteger("Progress"));
    }

    @Test
    void deserializeNbtWithNonPositiveProgressClearsStaleOutputs() {
        FluidStack water = new FluidStack(RecipeUnitTestFixtures.testFluid("arl_nbt_stale_water"), 100);
        StubLogic logic = new StubLogic(new StubMetaTileEntity());
        logic.setProgressTime(4);
        logic.setMaxProgress(20);
        logic.setRecipeEUt(128L);
        logic.setParallelRecipesPerformed(3);
        logic.setItemOutputs(Collections.singletonList(new ItemStack(Items.IRON_INGOT, 2)));
        logic.setFluidOutputs(Collections.singletonList(water));
        logic.setNonChancedItemAmt(1);
        logic.setNonChancedFluidAmt(1);
        logic.setChancedItemOutputs(Collections.singletonList(Pair.of(new ItemStack(Items.GOLD_INGOT), 5000)));
        logic.setChancedFluidOutputs(Collections.singletonList(Pair.of(water, 5000)));

        NBTTagCompound empty = new NBTTagCompound();
        empty.setInteger("Progress", -3);
        logic.deserializeNBT(empty);
        assertEquals(0, logic.getProgress());
        assertEquals(0, logic.getMaxProgress());
        assertEquals(0L, logic.getRecipeEUt());
        assertEquals(0, logic.getParallelRecipesPerformed());
        assertTrue(logic.getItemOutputs().isEmpty());
        assertTrue(logic.getFluidOutputs().isEmpty());
        assertEquals(0, logic.getNonChancedItemAmt());
        assertEquals(0, logic.getNonChancedFluidAmt());
        assertTrue(logic.getChancedItemOutputs().isEmpty());
        assertTrue(logic.getChancedFluidOutputs().isEmpty());
        assertTrue(logic.isCanRecipeProgress());
    }

    @Test
    void deserializeNbtAdjustsAndClampsNonChancedCountsWhenFluidsDropped() {
        FluidStack water = new FluidStack(RecipeUnitTestFixtures.testFluid("arl_nbt_clamp_water"), 100);
        FluidStack steam = new FluidStack(RecipeUnitTestFixtures.testFluid("arl_nbt_clamp_steam"), 200);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("Progress", 2);
        tag.setInteger("MaxProgress", 10);
        tag.setInteger("nonChancedItemAmt", 5);
        tag.setInteger("nonChancedFluidAmt", 2);
        NBTTagList items = new NBTTagList();
        items.appendTag(new ItemStack(Items.IRON_INGOT, 1).writeToNBT(new NBTTagCompound()));
        tag.setTag("ItemOutputs", items);
        NBTTagList fluids = new NBTTagList();
        fluids.appendTag(new NBTTagCompound());
        fluids.appendTag(water.writeToNBT(new NBTTagCompound()));
        fluids.appendTag(steam.writeToNBT(new NBTTagCompound()));
        tag.setTag("FluidOutputs", fluids);
        StubLogic logic = new StubLogic(new StubMetaTileEntity());
        logic.deserializeNBT(tag);
        assertEquals(1, logic.getNonChancedItemAmt());
        assertEquals(2, logic.getFluidOutputs().size());
        assertEquals(1, logic.getNonChancedFluidAmt());
    }

    private static final class StubMetaTileEntity extends MetaTileEntity {

        private final World world = new HeadlessServerWorld();
        int lastDataId = -1;
        Consumer<PacketBuffer> lastWriter;

        StubMetaTileEntity() {
            super(new ResourceLocation("gregtech", "unit_test_arl_nbt_mte"));
        }

        @Override public World getWorld() { return world; }

        @Override
        public void writeTraitData(MTETrait trait, int internalId, Consumer<PacketBuffer> dataWriter) {
            this.lastDataId = internalId;
            this.lastWriter = dataWriter;
        }

        @Override
        public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
            return new StubMetaTileEntity();
        }
    }

    private static final class StubLogic extends AbstractRecipeLogic {

        private final ItemStackHandler items = new ItemStackHandler(1);
        private final FluidTankList fluids = new FluidTankList(false);

        StubLogic(StubMetaTileEntity mte) {
            super(mte, null);
        }

        @Override protected IItemHandlerModifiable getInputInventory() { return items; }
        @Override protected IItemHandlerModifiable getOutputInventory() { return items; }
        @Override protected IMultipleTankHandler getInputTank() { return fluids; }
        @Override protected IMultipleTankHandler getOutputTank() { return fluids; }
    }
}
