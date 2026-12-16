package gregtech.common.metatileentities.workbench;

import gregtech.api.GregTechAPI;
import gregtech.api.block.machines.BlockMachine;
import gregtech.api.block.machines.MachineItemBlock;
import gregtech.api.metatileentity.registry.MTERegistry;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumMultiTank;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;

import org.jetbrains.annotations.Nullable;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertNotNull;

final class CraftingChainFluidTestHelper {

    private static final String NS = "chain_qmt_test";
    private static Capability<IFluidHandlerItem> previousItemFluidCap;
    private static Item machineItemBlock;
    static Fluid water;
    static Fluid lava;

    private CraftingChainFluidTestHelper() {}

    @SuppressWarnings("unchecked")
    static void setUpClass() {
        previousItemFluidCap = CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
        if (CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY == null) {
            CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY =
                    Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        }
        water = FluidRegistry.WATER;
        lava = FluidRegistry.LAVA;
        MTERegistry reg = GregTechAPI.mteManager.containsKey(NS) ?
                GregTechAPI.mteManager.getRegistry(NS) : GregTechAPI.mteManager.createRegistry(NS);
        if (reg.getObjectById(0) == null) {
            BlockMachine block = new BlockMachine();
            block.setRegistryName(NS, "machine");
            reg.setBlock(block);
            reg.register(0, new ResourceLocation(NS, "lv"),
                    new MetaTileEntityQuantumMultiTank(new ResourceLocation(NS, "qmt"), 1, 100_000));
        }
        if (machineItemBlock == null) {
            MachineItemBlock item = new MachineItemBlock(reg.getBlock());
            item.setRegistryName(NS, "machine");
            machineItemBlock = item;
        }
    }

    static void tearDownClass() {
        CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY = previousItemFluidCap;
    }

    static ItemStack multiTankWith(@Nullable Fluid slot0, int amt0, @Nullable Fluid slot1, int amt1) {
        ItemStack stack = new ItemStack(machineItemBlock, 1, 0);
        IFluidHandlerItem cap = stack.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
        assertNotNull(cap);
        if (slot0 != null && amt0 > 0) cap.fill(new FluidStack(slot0, amt0), true);
        if (slot1 != null && amt1 > 0) cap.fill(new FluidStack(slot1, amt1), true);
        return stack;
    }
}
