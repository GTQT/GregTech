package gregtech.common.metatileentities.storage;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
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
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumMultiTankLegacyMigrationTest {

    private static Capability<IFluidHandlerItem> previousItemFluidCap;
    private static Fluid water;
    private static Fluid lava;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void setUpClass() {
        previousItemFluidCap = CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
        if (CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY == null) {
            CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY =
                    Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        }
        water = RecipeUnitTestFixtures.testFluid("qmt_legacy_water");
        lava = RecipeUnitTestFixtures.testFluid("qmt_legacy_lava");
    }

    @AfterAll
    static void tearDownClass() {
        CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY = previousItemFluidCap;
    }

    private static IFluidHandlerItem itemCap(MetaTileEntityQuantumMultiTank mte, ItemStack stack) {
        IFluidHandlerItem handler = mte.initItemStackCapabilities(stack)
                .getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
        assertNotNull(handler);
        return handler;
    }

    @Test
    void legacyFluidTagReadsPurelyAndSplitsAcrossSlotsOnDrain() {
        ItemStack stack = new ItemStack(Items.BUCKET);
        NBTTagCompound legacyTag = new NBTTagCompound();
        legacyTag.setTag("Fluid", new FluidStack(water, 250_000).writeToNBT(new NBTTagCompound()));
        stack.setTagCompound(legacyTag.copy());

        IFluidHandlerItem cap = itemCap(QuantumStorageTestHarness.newMultiTank(), stack);
        IFluidTankProperties[] props = cap.getTankProperties();
        assertEquals(100_000, props[0].getContents().amount);
        assertEquals(100_000, props[1].getContents().amount);
        assertEquals(50_000, props[2].getContents().amount);
        assertNull(props[3].getContents());
        assertEquals(120_000, cap.drain(120_000, false).amount);
        assertEquals(legacyTag, stack.getTagCompound());

        assertEquals(120_000, cap.drain(120_000, true).amount);
        assertFalse(stack.getTagCompound().hasKey("Fluid"));
        assertFalse(stack.getTagCompound().hasKey("Fluid_0"));
        assertEquals(80_000, cap.getTankProperties()[1].getContents().amount);
        assertEquals(50_000, cap.getTankProperties()[2].getContents().amount);
    }

    @Test
    void placeAndBreakConservesMultiSlotLegacyFluidAndAutoLocks() {
        NBTTagCompound legacyTag = new NBTTagCompound();
        legacyTag.setTag("Fluid", new FluidStack(water, 250_000).writeToNBT(new NBTTagCompound()));
        legacyTag.setBoolean("IsLocked", true);

        MetaTileEntityQuantumMultiTank placed = QuantumStorageTestHarness.newMultiTank();
        placed.initFromItemStackData(legacyTag);
        assertEquals(100_000, placed.getTypeValue().getTankAt(0).getFluidAmount());
        assertEquals(100_000, placed.getTypeValue().getTankAt(1).getFluidAmount());
        assertEquals(50_000, placed.getTypeValue().getTankAt(2).getFluidAmount());
        assertEquals(0, placed.getTypeValue().getTankAt(3).getFluidAmount());
        assertTrue(placed.isSlotLocked(0) && placed.isSlotLocked(1) && placed.isSlotLocked(2));
        assertFalse(placed.isSlotLocked(3));

        NBTTagCompound dropped = new NBTTagCompound();
        placed.writeItemStackData(dropped);
        assertFalse(dropped.hasKey("Fluid"));
        ItemStack stack = new ItemStack(Items.BUCKET);
        stack.setTagCompound(dropped);
        assertEquals(250_000, itemCap(placed, stack).drain(Integer.MAX_VALUE, true).amount);
    }

    @Test
    void mixedLegacyAndIndexedKeysMergeMatchingAndRespectSlotLocks() {
        ItemStack stack = new ItemStack(Items.BUCKET);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("Fluid_0", new FluidStack(lava, 60_000).writeToNBT(new NBTTagCompound()));
        tag.setTag("Fluid_1", new FluidStack(water, 70_000).writeToNBT(new NBTTagCompound()));
        tag.setTag("LockedFluid_3", new FluidStack(water, 1).writeToNBT(new NBTTagCompound()));
        tag.setTag("Fluid", new FluidStack(water, 90_000).writeToNBT(new NBTTagCompound()));
        stack.setTagCompound(tag);

        IFluidHandlerItem cap = itemCap(QuantumStorageTestHarness.newMultiTank(), stack);
        assertEquals(60_000, cap.getTankProperties()[0].getContents().amount);
        assertEquals(lava, cap.getTankProperties()[0].getContents().getFluid());
        assertEquals(100_000, cap.getTankProperties()[1].getContents().amount);
        assertNull(cap.getTankProperties()[2].getContents());
        assertEquals(60_000, cap.getTankProperties()[3].getContents().amount);

        assertEquals(10_000, cap.fill(new FluidStack(water, 10_000), true));
        assertFalse(stack.getTagCompound().hasKey("Fluid"));
        assertEquals(70_000, cap.getTankProperties()[3].getContents().amount);
    }

    @Test
    void unabsorbableLegacyResidualExposesDrainOnlyFifthTankProperty() {
        ItemStack stack = new ItemStack(Items.BUCKET);
        NBTTagCompound tag = new NBTTagCompound();
        for (int i = 0; i < 4; i++) {
            tag.setTag("Fluid_" + i, new FluidStack(water, 100_000).writeToNBT(new NBTTagCompound()));
        }
        tag.setTag("Fluid", new FluidStack(lava, 25_000).writeToNBT(new NBTTagCompound()));
        stack.setTagCompound(tag);

        IFluidHandlerItem cap = itemCap(QuantumStorageTestHarness.newMultiTank(), stack);
        IFluidTankProperties[] props = cap.getTankProperties();
        assertEquals(5, props.length);
        assertEquals(lava, props[4].getContents().getFluid());
        assertEquals(25_000, props[4].getContents().amount);
        assertFalse(props[4].canFill());
        assertTrue(props[4].canDrain());
        assertEquals(25_000, cap.drain(new FluidStack(lava, 25_000), true).amount);
        assertEquals(4, cap.getTankProperties().length);
    }

    @Test
    void syncGuardsRejectInvalidSlotNegativeAmountAndDetectNbtTagChange() {
        try (QuantumTestWorld world = new QuantumTestWorld()) {
            var tank = new MetaTileEntityQuantumMultiTank(
                    new ResourceLocation("gregtech", "sync_qmt"), 9, 2_000_000_000);
            world.place(new BlockPos(0, 64, 0), tank);
            NBTTagCompound tagA = new NBTTagCompound();
            tagA.setInteger("Variant", 1);
            NBTTagCompound tagB = new NBTTagCompound();
            tagB.setInteger("Variant", 2);
            tank.getTypeValue().fill(new FluidStack(water, 500_000_000, tagA), true);
            tank.checkFluidSlotChanges(0);
            tank.getTypeValue().drain(Integer.MAX_VALUE, true);
            tank.getTypeValue().fill(new FluidStack(water, 600_000_000, tagB), true);
            tank.checkFluidSlotChanges(0);
            assertEquals(tagB, tank.previousFluids[0].tag);

            PacketBuffer badSlot = new PacketBuffer(Unpooled.buffer());
            badSlot.writeInt(4);
            tank.receiveCustomData(GregtechDataCodes.UPDATE_FLUID, badSlot);
            assertEquals(0, badSlot.readableBytes());
            PacketBuffer negAmt = new PacketBuffer(Unpooled.buffer());
            negAmt.writeInt(0);
            negAmt.writeInt(-50);
            negAmt.writeBoolean(false);
            tank.receiveCustomData(GregtechDataCodes.UPDATE_FLUID_AMOUNT, negAmt);
            assertEquals(0, negAmt.readableBytes());
            assertEquals(600_000_000, tank.getTypeValue().getTankAt(0).getFluidAmount());
        }
    }
}
