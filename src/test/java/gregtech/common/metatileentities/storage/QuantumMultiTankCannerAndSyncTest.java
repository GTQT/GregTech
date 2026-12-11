package gregtech.common.metatileentities.storage;

import gregtech.api.GregTechAPI;
import gregtech.api.block.machines.BlockMachine;
import gregtech.api.block.machines.MachineItemBlock;
import gregtech.api.metatileentity.registry.MTERegistry;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.machines.RecipeMapFluidCanner;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumMultiTankCannerAndSyncTest {

    private static Capability<IFluidHandlerItem> previousItemFluidCap;
    private static Item machineItemBlock;
    private static RecipeMapFluidCanner cannerMap;
    private static Fluid water, lava;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void setUpClass() {
        previousItemFluidCap = CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
        if (CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY == null) {
            CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY =
                    Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        }
        water = RecipeUnitTestFixtures.testFluid("qmt_sync_water");
        lava = RecipeUnitTestFixtures.testFluid("qmt_sync_lava");
        MTERegistry reg = GregTechAPI.mteManager.containsKey("qmt_test") ?
                GregTechAPI.mteManager.getRegistry("qmt_test") : GregTechAPI.mteManager.createRegistry("qmt_test");
        if (reg.getObjectById(0) == null) {
            BlockMachine block = new BlockMachine();
            block.setRegistryName("qmt_test", "machine");
            reg.setBlock(block);
            reg.register(0, new ResourceLocation("qmt_test", "lv"), QuantumStorageTestHarness.newMultiTank());
        }
        MachineItemBlock item = new MachineItemBlock(reg.getBlock());
        item.setRegistryName("qmt_test", "machine");
        machineItemBlock = item;
        cannerMap = new RecipeMapFluidCanner("qmt_sync_canner",
                new SimpleRecipeBuilder().mufflerDust(new ItemStack(Items.STICK)), r -> null);
    }

    @AfterAll
    static void tearDownClass() {
        CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY = previousItemFluidCap;
    }

    private static IFluidHandlerItem capOf(ItemStack stack) {
        IFluidHandlerItem handler = stack.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
        assertNotNull(handler);
        return handler;
    }

    @Test
    void machineItemBlockCannerAndBlockRoundTripMatchParity() {
        ItemStack stack = new ItemStack(machineItemBlock, 1, 0);
        Recipe fillRecipe = cannerMap.findRecipe(4, Collections.singletonList(stack),
                Collections.singletonList(new FluidStack(water, 2_500)), false);
        assertNotNull(fillRecipe);
        ItemStack filled = fillRecipe.getOutputs().get(0);
        capOf(filled).fill(new FluidStack(lava, 1_500), true);

        Recipe drainRecipe = cannerMap.findRecipe(4, Collections.singletonList(filled), Collections.emptyList(), false);
        assertNotNull(drainRecipe);
        assertEquals(new FluidStack(water, 2_500), drainRecipe.getFluidOutputs().get(0));
        ItemStack afterWater = drainRecipe.getOutputs().get(0);
        assertEquals(lava, capOf(afterWater).getTankProperties()[1].getContents().getFluid());

        ItemStack afterContainer = machineItemBlock.getContainerItem(afterWater);
        assertEquals(500, capOf(afterContainer).getTankProperties()[1].getContents().amount);
        assertTrue(machineItemBlock.getContainerItem(afterContainer).isEmpty());

        var restored = QuantumStorageTestHarness.newMultiTank();
        restored.initFromItemStackData(afterContainer.getTagCompound());
        assertEquals(500, restored.getTypeValue().getTankAt(1).getFluidAmount());
        NBTTagCompound reDropped = new NBTTagCompound();
        restored.writeItemStackData(reDropped);
        ItemStack dropCopy = new ItemStack(machineItemBlock, 1, 0);
        dropCopy.setTagCompound(reDropped);
        assertEquals(500, capOf(dropCopy).drain(new FluidStack(lava, 1_000), true).amount);
    }

    @Test
    void perSlotLockSurvivesWorldNbtAndItemRoundTripWithoutPromotingGlobalLock() {
        QuantumTestWorld world = new QuantumTestWorld();
        try {
            var mte = QuantumStorageTestHarness.newMultiTank();
            world.place(new BlockPos(0, 64, 0), mte);
            mte.getTypeValue().fill(new FluidStack(water, 1_000), true);
            mte.setSlotLocked(1, true);
            mte.setSlotLocked(0, true);
            mte.setSlotLocked(-1, true);
            mte.setSlotLocked(4, true);
            assertTrue(mte.isSlotLocked(0) && !mte.isSlotLocked(1) && !mte.isLocked());

            NBTTagCompound worldNbt = mte.writeToNBT(new NBTTagCompound());
            var nbtReloaded = QuantumStorageTestHarness.newMultiTank();
            nbtReloaded.readFromNBT(worldNbt);
            assertFalse(nbtReloaded.isLocked());
            assertTrue(nbtReloaded.isSlotLocked(0));

            NBTTagCompound itemTag = new NBTTagCompound();
            nbtReloaded.writeItemStackData(itemTag);
            var itemReloaded = QuantumStorageTestHarness.newMultiTank();
            itemReloaded.initFromItemStackData(itemTag);
            assertFalse(itemReloaded.isLocked());
            assertTrue(itemReloaded.isSlotLocked(0));
        } finally {
            world.cleanup();
        }
    }

    @Test
    void initialSyncAndGlobalLockTogglePreserveAndManageSlotLocks() {
        var server = QuantumStorageTestHarness.newMultiTank();
        server.getTypeValue().fill(new FluidStack(water, 1_000), true);
        server.setSlotLocked(0, true);
        PacketBuffer syncBuf = new PacketBuffer(Unpooled.buffer());
        server.writeInitialSyncData(syncBuf);

        var client = QuantumStorageTestHarness.newMultiTank();
        client.receiveInitialSyncData(syncBuf);
        assertFalse(client.isLocked());
        assertTrue(client.isSlotLocked(0));
        assertEquals(1_000, client.getTypeValue().getTankAt(0).getFluidAmount());

        client.setLocked(true);
        assertTrue(client.isLocked() && client.isSlotLocked(0) && !client.isSlotLocked(1));
        assertEquals(500, client.getTypeValue().fill(new FluidStack(lava, 500), true));
        assertTrue(client.isSlotLocked(1));
        client.setLocked(false);
        assertFalse(client.isLocked() || client.isSlotLocked(0) || client.isSlotLocked(1));
    }
}
