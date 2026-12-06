package gregtech.common.metatileentities.storage;

import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.modules.IModuleManager;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityEnergyHatch;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntitySubstationEnergyHatch;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.IFluidTank;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuantumStorageAndLongDistSafetyTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void tearDown() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void controllerCanSaveBeforeBuildingNetwork() {
        ResourceLocation id = new ResourceLocation("gregtech", "test_quantum_controller");
        MetaTileEntityQuantumStorageController controller = new MetaTileEntityQuantumStorageController(id);
        NBTTagCompound saved = controller.writeToNBT(new NBTTagCompound());
        assertTrue(saved.hasKey("MinBound") && saved.hasKey("MaxBound"));
        assertEquals(BlockPos.ORIGIN, BlockPos.fromLong(saved.getLong("MinBound")));
        assertEquals(BlockPos.ORIGIN, BlockPos.fromLong(saved.getLong("MaxBound")));
        MetaTileEntityQuantumStorageController restored = new MetaTileEntityQuantumStorageController(id);
        restored.readFromNBT(saved);
        assertEquals(saved, restored.writeToNBT(new NBTTagCompound()));
    }

    @Test
    void chestCapsHandlerCountsAndExtractsExactlyBeyondIntegerLimit() {
        MetaTileEntityQuantumChest chest = new MetaTileEntityQuantumChest(
                new ResourceLocation("gregtech", "test_quantum_chest"), 1, 10_000_000_000L);
        var handler = chest.new QuantumChestItemHandler();
        int limit = Integer.MAX_VALUE;
        assertTrue(handler.insertItem(0, new ItemStack(Items.STICK, limit), false).isEmpty());
        assertTrue(handler.insertItem(0, new ItemStack(Items.STICK, 200), false).isEmpty());
        assertEquals(limit, handler.getSlotLimit(0));
        assertEquals(limit, handler.getStackInSlot(0).getCount());

        assertEquals(limit, handler.extractItem(0, limit, false).getCount());
        assertEquals(200, handler.getStackInSlot(0).getCount());
        assertEquals(125, handler.extractItem(0, 125, false).getCount());
        assertEquals(75, handler.extractItem(0, 125, false).getCount());
        assertTrue(handler.getStackInSlot(0).isEmpty());
    }

    @Test
    void voidingWithoutLockSurvivesItemRoundTripWithFluid() {
        NBTTagCompound settings = new NBTTagCompound();
        settings.setBoolean("IsVoiding", true);
        MetaTileEntityQuantumMultiTank tank = multiTank();
        tank.initFromItemStackData(settings);
        assertEquals(250, tank.getTankAt(0).fill(new FluidStack(FluidRegistry.WATER, 250), true));
        NBTTagCompound saved = new NBTTagCompound();
        tank.writeItemStackData(saved);
        MetaTileEntityQuantumMultiTank restored = multiTank();
        restored.initFromItemStackData(saved);
        assertTrue(restored.isVoiding());
        assertFalse(restored.isLocked());
        FluidTank slot = restored.getTankAt(0);
        assertEquals(250, slot.drain(250, true).amount);
        assertEquals(250, slot.fill(new FluidStack(FluidRegistry.LAVA, 250), true));
    }

    @Test
    void itemSlotLockDoesNotEnableGlobalAutoLockOnEmptySlots() {
        FluidStack water = new FluidStack(FluidRegistry.WATER, 1);
        NBTTagCompound itemData = new NBTTagCompound();
        itemData.setTag("LockedFluid_0", water.writeToNBT(new NBTTagCompound()));
        MetaTileEntityQuantumMultiTank tank = multiTank();
        tank.initFromItemStackData(itemData);
        assertFalse(tank.isLocked());
        assertEquals(0, tank.getTankAt(0).fill(new FluidStack(FluidRegistry.LAVA, 125), true));
        assertEquals(250, tank.getTankAt(1).fill(new FluidStack(FluidRegistry.LAVA, 250), true));
        assertFalse(tank.isSlotLocked(1));

        NBTTagCompound saved = new NBTTagCompound();
        tank.writeItemStackData(saved);
        assertFalse(saved.getBoolean(MetaTileEntityQuantumStorage.IS_LOCKED));
        MetaTileEntityQuantumMultiTank restored = multiTank();
        restored.initFromItemStackData(saved);
        assertFalse(restored.isLocked());
        assertTrue(restored.isSlotLocked(0));
        assertEquals(0, restored.getTankAt(0).fill(new FluidStack(FluidRegistry.LAVA, 125), true));
    }

    @Test
    void multiTankTypeValueExpandsIntoIndividualFluidTanks() {
        MetaTileEntityQuantumMultiTank tank = multiTank();
        List<IFluidTank> tanks = new ArrayList<>();
        MetaTileEntityQuantumStorageController.collectFluidTanks(tanks, tank);
        FluidTankList controllerTanks = new FluidTankList(false, tanks);
        assertEquals(tank.getTankCount(), controllerTanks.getTanks());
        assertEquals(250, controllerTanks.fill(new FluidStack(FluidRegistry.WATER, 250), true));
        assertEquals(125, controllerTanks.fill(new FluidStack(FluidRegistry.LAVA, 125), true));
        assertEquals(FluidRegistry.WATER, tank.getTankAt(0).getFluid().getFluid());
        assertEquals(FluidRegistry.LAVA, tank.getTankAt(1).getFluid().getFluid());
    }

    @Test
    void enablingGlobalLockCapturesExistingFluidUntilUnlocked() {
        MetaTileEntityQuantumMultiTank multiTank = multiTank();
        FluidTank tank = multiTank.getTankAt(0);
        FluidStack water = new FluidStack(FluidRegistry.WATER, 250);
        FluidStack lava = new FluidStack(FluidRegistry.LAVA, 250);
        assertEquals(250, tank.fill(water, true));
        multiTank.setLocked(true);
        assertEquals(250, tank.drain(250, true).amount);
        assertEquals(0, tank.fill(lava, true));
        multiTank.setLocked(false);
        assertEquals(250, tank.fill(lava, true));
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void onlyInputEnergyHatchesCanConnectToQuantumStorage(boolean output) {
        ResourceLocation id = new ResourceLocation("gregtech", "test_energy_hatch");
        MetaTileEntityEnergyHatch hatch =
                new MetaTileEntityEnergyHatch(id, 1, 2, output);
        MetaTileEntityEnergyHatch substationHatch =
                new MetaTileEntitySubstationEnergyHatch(id, 1, 64, output);

        assertEquals(!output, MetaTileEntityQuantumStorageController.isConnectableStorage(hatch));
        assertEquals(!output, MetaTileEntityQuantumStorageController.isConnectableStorage(substationHatch));
    }

    @Test
    void worldSavePreservesExplicitSlotLockIndependentlyOfGlobalLock() {
        MetaTileEntityQuantumMultiTank tank = multiTank();
        assertEquals(250, tank.getTankAt(0).fill(new FluidStack(FluidRegistry.WATER, 250), true));
        tank.setSlotLocked(0, true);

        NBTTagCompound saved = tank.writeToNBT(new NBTTagCompound());
        MetaTileEntityQuantumMultiTank restored = multiTank();
        restored.readFromNBT(saved);
        assertFalse(restored.isLocked());
        assertTrue(restored.isSlotLocked(0));
        assertFalse(restored.isSlotLocked(1));
        assertEquals(250, restored.getTankAt(0).drain(250, true).amount);
        assertEquals(0, restored.getTankAt(0).fill(new FluidStack(FluidRegistry.LAVA, 125), true));
    }

    @Test
    void chestGuiSyncPreservesCountsAboveIntegerLimit() throws IOException {
        ResourceLocation id = new ResourceLocation("gregtech", "test_quantum_chest");
        var source = new MetaTileEntityQuantumChest(id, 1, 10_000_000_000L).new QuantumChestItemHandler();
        var target = new MetaTileEntityQuantumChest(id, 1, 10_000_000_000L).new QuantumChestItemHandler();
        assertTrue(source.insertItem(0, new ItemStack(Items.STICK, Integer.MAX_VALUE), false).isEmpty());
        assertTrue(source.insertItem(0, new ItemStack(Items.STICK, 200), false).isEmpty());

        PacketBuffer buffer = new PacketBuffer(Unpooled.buffer());
        try {
            source.writeItemSyncData(buffer);
            target.readOnClient(1, buffer);
            assertFalse(buffer.isReadable());
            assertEquals(Items.STICK, target.getStackInSlot(0).getItem());
            assertEquals(Integer.MAX_VALUE, target.extractItem(0, Integer.MAX_VALUE, false).getCount());
            assertEquals(200, target.getStackInSlot(0).getCount());
        } finally {
            buffer.release();
        }
    }

    private static MetaTileEntityQuantumMultiTank multiTank() {
        return new MetaTileEntityQuantumMultiTank(new ResourceLocation("gregtech", "test_quantum_multi_tank"), 1, 1000);
    }
}
