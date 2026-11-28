package gregtech.api.capability.impl;

import gregtech.api.capability.DualHandler;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.metatileentity.multiblock.MultiblockStructureAssembler;

import net.minecraft.init.Bootstrap;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.items.IItemHandlerModifiable;

import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ColorChannelRoutingTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void emptyMaskReturnsOnlyNoChannel() {
        assertArrayEquals(new int[] { MultiblockRecipeLogic.NO_CHANNEL },
                MultiblockRecipeLogic.computeChannelOrder((short) 0, MultiblockRecipeLogic.NO_CHANNEL));
        assertArrayEquals(new int[] { MultiblockRecipeLogic.NO_CHANNEL },
                MultiblockRecipeLogic.computeChannelOrder((short) 0, 5));
    }

    @Test
    void channelOrderRotatesWithoutSkippingZeroAndWrapsAround() {
        short mask = (short) ((1 << 0) | (1 << 4) | (1 << 8));
        assertArrayEquals(new int[] { 0, 4, 8, -1 },
                MultiblockRecipeLogic.computeChannelOrder(mask, MultiblockRecipeLogic.NO_CHANNEL));
        assertArrayEquals(new int[] { 4, 8, 0, -1 },
                MultiblockRecipeLogic.computeChannelOrder(mask, 0));
        assertArrayEquals(new int[] { 8, 0, 4, -1 },
                MultiblockRecipeLogic.computeChannelOrder(mask, 4));
        assertArrayEquals(new int[] { 0, 4, 8, -1 },
                MultiblockRecipeLogic.computeChannelOrder(mask, 8));
    }

    @Test
    void channelOrderHandlesBit15SignBitAndFull16BitMask() {
        short only15 = (short) 0x8000;
        assertArrayEquals(new int[] { 15, -1 },
                MultiblockRecipeLogic.computeChannelOrder(only15, MultiblockRecipeLogic.NO_CHANNEL));
        assertArrayEquals(new int[] { 15, -1 },
                MultiblockRecipeLogic.computeChannelOrder(only15, 14));
        assertArrayEquals(new int[] { 15, -1 },
                MultiblockRecipeLogic.computeChannelOrder(only15, 15));

        int[] fullOrder = MultiblockRecipeLogic.computeChannelOrder((short) 0xFFFF, 14);
        assertEquals(17, fullOrder.length);
        assertEquals(15, fullOrder[0]);
        assertEquals(0, fullOrder[1]);
        assertEquals(14, fullOrder[15]);
        assertEquals(MultiblockRecipeLogic.NO_CHANNEL, fullOrder[16]);
    }

    @Test
    void registerAbilityOwnerMapsDualHandlerDelegatesAndTankEntries() {
        IItemHandlerModifiable itemDelegate = Mockito.mock(IItemHandlerModifiable.class);
        IFluidTank rawTank = new NotifiableFilteredFluidHandler(1000, null, false);
        FluidTankList fluidDelegate = new FluidTankList(false, rawTank);
        DualHandler dual = new DualHandler(itemDelegate, fluidDelegate, false);

        Map<Object, String> owners = new IdentityHashMap<>();
        MultiblockStructureAssembler.registerAbilityOwner(owners, dual, "dualHatch");

        assertEquals("dualHatch", owners.get(dual));
        assertEquals("dualHatch", owners.get(itemDelegate));
        assertEquals("dualHatch", owners.get(fluidDelegate));
        assertEquals("dualHatch", owners.get(rawTank));
        for (IMultipleTankHandler.ITankEntry entry : dual.getFluidTanks()) {
            assertEquals("dualHatch", owners.get(entry));
        }
        for (IMultipleTankHandler.ITankEntry entry : fluidDelegate.getFluidTanks()) {
            assertEquals("dualHatch", owners.get(entry));
        }
    }

    @Test
    void registerAbilityOwnerMapsItemListFilteredFluidAndPreservesFirstOwner() {
        IItemHandlerModifiable busA = Mockito.mock(IItemHandlerModifiable.class);
        IItemHandlerModifiable busB = Mockito.mock(IItemHandlerModifiable.class);
        ItemHandlerList combined = new ItemHandlerList(Arrays.asList(busA, busB));
        NotifiableFilteredFluidHandler filteredTank = new NotifiableFilteredFluidHandler(2000, null, false);

        Map<Object, String> owners = new IdentityHashMap<>();
        MultiblockStructureAssembler.registerAbilityOwner(owners, null, "ignored");
        assertTrue(owners.isEmpty());

        MultiblockStructureAssembler.registerAbilityOwner(owners, combined, "busOwner");
        MultiblockStructureAssembler.registerAbilityOwner(owners, filteredTank, "fluidOwner");
        MultiblockStructureAssembler.registerAbilityOwner(owners, busA, "secondOwner");

        assertEquals("busOwner", owners.get(combined));
        assertEquals("busOwner", owners.get(busA));
        assertEquals("busOwner", owners.get(busB));
        assertEquals("fluidOwner", owners.get(filteredTank));
    }

    @Test
    void invalidateFailedPublicBusesPreservesAllocatedAndConditionBlockedBuses() {
        IItemHandlerModifiable failedOnly = Mockito.mock(IItemHandlerModifiable.class);
        IItemHandlerModifiable allocatedLater = Mockito.mock(IItemHandlerModifiable.class);
        IItemHandlerModifiable conditionBlockedLater = Mockito.mock(IItemHandlerModifiable.class);

        Set<IItemHandlerModifiable> failed = new ReferenceOpenHashSet<>(
                Arrays.asList(failedOnly, allocatedLater, conditionBlockedLater));
        Set<IItemHandlerModifiable> allocated = new ReferenceOpenHashSet<>(
                Arrays.asList(allocatedLater));
        Set<IItemHandlerModifiable> blocked = new ReferenceOpenHashSet<>(
                Arrays.asList(conditionBlockedLater));
        List<IItemHandlerModifiable> invalidated = new ArrayList<>();

        MultiblockRecipeLogic.invalidateFailedPublicBuses(failed, allocated, blocked, invalidated);
        MultiblockRecipeLogic.invalidateFailedPublicBuses(failed, allocated, blocked, invalidated);

        assertEquals(1, invalidated.size());
        assertTrue(invalidated.contains(failedOnly));
        assertFalse(invalidated.contains(allocatedLater));
        assertFalse(invalidated.contains(conditionBlockedLater));
    }
}
