package gregtech.common.metatileentities.workbench;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.pipenet.longdist.LongDistanceUnloadQueueAndBoundaryMergeTest.TestWorld;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumExtender;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumProxy;
import gregtech.common.metatileentities.workbench.WorkbenchQuantumDeduplicationTest.Network;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static gregtech.api.pipenet.longdist.LongDistanceUnloadQueueAndBoundaryMergeTest.capability;
import static gregtech.common.metatileentities.workbench.WorkbenchQuantumDeduplicationTest.ID;
import static gregtech.common.metatileentities.workbench.WorkbenchQuantumDeduplicationTest.ORIGIN;
import static gregtech.common.metatileentities.workbench.WorkbenchQuantumDeduplicationTest.place;
import static gregtech.common.metatileentities.workbench.WorkbenchQuantumDeduplicationTest.putInventory;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

@ExtendWith(HeadlessMteTestExtension.class)
class WorkbenchInventoryRefreshTest {

    private Capability<IItemHandler> previousItemCapability;

    @BeforeEach
    void installCapability() {
        previousItemCapability = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = capability();
    }

    @AfterEach
    void restoreCapability() {
        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = previousItemCapability;
    }

    @Test
    void sameSizeProxyFailoverRebindsWarmedCraftingWithoutSendingCapacity() {
        var network = new Network(ORIGIN.north(2).west(2), ORIGIN.north());
        place(network.world, ORIGIN.north(2), new MetaTileEntityQuantumExtender(ID));
        place(network.world, ORIGIN.north(2).west(), new MetaTileEntityQuantumExtender(ID));
        var remaining = place(network.world, ORIGIN.west(), new MetaTileEntityQuantumProxy(ID));
        place(network.world, ORIGIN.west(2), new MetaTileEntityQuantumExtender(ID));
        place(network.world, ORIGIN.west(2).north(), new MetaTileEntityQuantumExtender(ID));
        network.power();
        var workbench = place(network.world, ORIGIN, new MetaTileEntityWorkbench(ID));
        workbench.update();
        var logic = workbench.getCraftingRecipeLogic();
        var capability = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
        assertSame(network.proxy.getCapability(capability, EnumFacing.SOUTH),
                workbench.getConnectedInventory().getBackingHandlers().iterator().next());
        logic.refreshStackMap();

        network.proxy.setDisconnected();
        network.world.chunk(ORIGIN).getTileEntityMap().remove(ORIGIN.north());
        workbench.refreshInventoryCache();

        assertSame(logic, workbench.getCraftingRecipeLogic());
        assertSame(remaining.getCapability(capability, EnumFacing.EAST),
                workbench.getConnectedInventory().getBackingHandlers().iterator().next());
        assertEquals(2, workbench.getConnectedInventory().getSlots());
        logic.refreshStackMap();
        assertEquals(3, logic.countItemInInventory(new ItemStack(Items.IRON_INGOT)));
        assertNull(((MetaTileEntityHolder) workbench.getHolder()).getUpdatePacket());
    }

    @ParameterizedTest
    @CsvSource({ "1, 3, false", "3, 1, false", "1, 3, true", "3, 1, true" })
    void proactiveRefreshSendsCapacityOnceBeforeNextScan(int oldSlots, int newSlots, boolean warmedUp) {
        var world = TestWorld.create();
        putInventory(world, ORIGIN.north(), new ItemStackHandler(oldSlots));
        var workbench = place(world, ORIGIN, new MetaTileEntityWorkbench(ID));
        var holder = (MetaTileEntityHolder) workbench.getHolder();
        if (warmedUp) {
            workbench.update();
        } else {
            workbench.getAvailableHandlers();
        }
        assertEquals(oldSlots, workbench.getConnectedInventory().getSlots());
        holder.getUpdatePacket(); // Drain setup packets before measuring the refresh.

        putInventory(world, ORIGIN.north(), new ItemStackHandler(newSlots));
        workbench.refreshInventoryCache();
        assertCapacityPacket(holder, newSlots);
        workbench.getCraftingRecipeLogic();
        workbench.refreshInventoryCache();
        assertNull(holder.getUpdatePacket());
        world.setTotalWorldTime(20L + IWorkbenchHolder.scanTickOffset(ORIGIN.hashCode(), 20));
        workbench.update();
        assertNull(holder.getUpdatePacket());
    }

    private static void assertCapacityPacket(MetaTileEntityHolder holder, int slots) {
        var packet = holder.getUpdatePacket();
        assertNotNull(packet);
        var entries = packet.getNbtCompound().getTagList("d", Constants.NBT.TAG_COMPOUND);
        assertEquals(1, entries.tagCount());
        byte[] data = entries.getCompoundTagAt(0).getByteArray(Integer.toString(GregtechDataCodes.UPDATE_CLIENT_HANDLER));
        var buffer = new PacketBuffer(Unpooled.wrappedBuffer(data));
        try {
            assertEquals(slots, buffer.readVarInt());
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }
}
