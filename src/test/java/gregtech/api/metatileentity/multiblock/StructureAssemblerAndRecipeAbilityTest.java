package gregtech.api.metatileentity.multiblock;

import gregtech.api.capability.DualHandler;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.IPatternBufferIsolatedHandler;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.metatileentity.multiblock.MultiblockStructureAssembler.PreparedCommit;

import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.items.IItemHandlerModifiable;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StructureAssemblerAndRecipeAbilityTest {

    @Test
    void registerAbilityOwnerCoversNullDualTankEntryAndHandlerList() {
        Map<Object, String> owners = new IdentityHashMap<>();
        IItemHandlerModifiable itemA = Mockito.mock(IItemHandlerModifiable.class);
        IItemHandlerModifiable itemB = Mockito.mock(IItemHandlerModifiable.class);
        IMultipleTankHandler.ITankEntry entry = Mockito.mock(IMultipleTankHandler.ITankEntry.class);
        IFluidTank delegateTank = Mockito.mock(IFluidTank.class);
        Mockito.when(entry.getDelegate()).thenReturn(delegateTank);
        IMultipleTankHandler tankHandler = Mockito.mock(IMultipleTankHandler.class);
        Mockito.when(tankHandler.getFluidTanks()).thenReturn(Collections.singletonList(entry));
        Mockito.when(tankHandler.iterator()).thenReturn(Collections.singletonList(entry).iterator());
        DualHandler dual = new DualHandler(itemA, tankHandler, false);
        ItemHandlerList list = new ItemHandlerList(Collections.singletonList(itemB));

        MultiblockStructureAssembler.registerAbilityOwner(owners, null, "owner");
        MultiblockStructureAssembler.registerAbilityOwner(owners, dual, "owner");
        MultiblockStructureAssembler.registerAbilityOwner(owners, list, "owner");
        MultiblockStructureAssembler.registerAbilityOwner(owners, itemA, "other");

        assertEquals("owner", owners.get(dual));
        assertEquals("owner", owners.get(itemA));
        assertEquals("owner", owners.get(tankHandler));
        assertEquals("owner", owners.get(entry));
        assertEquals("owner", owners.get(delegateTank));
        assertEquals("owner", owners.get(list));
        assertEquals("owner", owners.get(itemB));
    }

    @Test
    void registerAbilityOwnerStopsOnSelfDelegatingTankEntry() {
        Map<Object, String> owners = new IdentityHashMap<>();
        IMultipleTankHandler.ITankEntry self = Mockito.mock(IMultipleTankHandler.ITankEntry.class);
        Mockito.when(self.getDelegate()).thenReturn(self);

        MultiblockStructureAssembler.registerAbilityOwner(owners, self, "owner");

        assertEquals(1, owners.size());
        assertEquals("owner", owners.get(self));
    }

    @Test
    void preparedCommitFactoriesPopulateExpectedStateFlags() {
        IMultiblockPart part = Mockito.mock(IMultiblockPart.class);
        PreparedCommit init = PreparedCommit.initial(
                Collections.singletonList(part), Collections.emptyMap(), Collections.emptyMap());
        PreparedCommit changed = PreparedCommit.changed(
                Collections.singletonList(part), Collections.emptyMap(), Collections.emptyMap(),
                Collections.emptySet(), Collections.singleton(part));
        PreparedCommit unchanged = PreparedCommit.unchanged();
        PreparedCommit failed = PreparedCommit.failed("conflict");

        assertTrue(init.successful && init.initial && init.changed && init.addedParts.contains(part));
        assertTrue(changed.successful && !changed.initial && changed.changed);
        assertTrue(unchanged.successful && !unchanged.initial && !unchanged.changed);
        assertFalse(failed.successful);
        assertEquals("conflict", failed.failureMessage);
        assertNull(init.failureMessage);
    }

    @Test
    void mergeDualFluidTanksSkipsOrIncludesIsolatedBuffers() {
        IMultipleTankHandler base = Mockito.mock(IMultipleTankHandler.class);
        IMultipleTankHandler.ITankEntry baseTank = Mockito.mock(IMultipleTankHandler.ITankEntry.class);
        Mockito.when(base.getFluidTanks()).thenReturn(Collections.singletonList(baseTank));
        IMultipleTankHandler.ITankEntry isoTank = Mockito.mock(IMultipleTankHandler.ITankEntry.class);
        IMultipleTankHandler.ITankEntry dualTank = Mockito.mock(IMultipleTankHandler.ITankEntry.class);
        IItemHandlerModifiable plain = Mockito.mock(IItemHandlerModifiable.class);
        IItemHandlerModifiable isolatedDual = Mockito.mock(
                IItemHandlerModifiable.class,
                Mockito.withSettings().extraInterfaces(IMultipleTankHandler.class, IPatternBufferIsolatedHandler.class));
        Mockito.when(((IMultipleTankHandler) isolatedDual).getFluidTanks())
                .thenReturn(Collections.singletonList(isoTank));
        IItemHandlerModifiable dual = Mockito.mock(
                IItemHandlerModifiable.class,
                Mockito.withSettings().extraInterfaces(IMultipleTankHandler.class));
        Mockito.when(((IMultipleTankHandler) dual).getFluidTanks())
                .thenReturn(Collections.singletonList(dualTank));

        assertSame(base, RecipeAbilityManager.mergeDualFluidTanks(base, Collections.singletonList(plain), false, true));
        assertSame(base, RecipeAbilityManager.mergeDualFluidTanks(base, Collections.singletonList(isolatedDual), false, true));
        IMultipleTankHandler included = RecipeAbilityManager.mergeDualFluidTanks(
                base, Arrays.asList(isolatedDual, dual), false, false);
        assertEquals(3, included.getFluidTanks().size());
        assertEquals(2, RecipeAbilityManager.mergeDualFluidTanks(
                base, Arrays.asList(isolatedDual, dual), false, true).getFluidTanks().size());
    }
}
