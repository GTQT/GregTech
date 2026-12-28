package gregtech.common.covers;

import gregtech.api.capability.CircuitCommitResult;
import gregtech.api.capability.CircuitIntent;
import gregtech.api.capability.CircuitOrder;
import gregtech.api.capability.IGhostSlotConfigurable;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.common.items.behaviors.ProgrammableCircuit;
import gregtech.testutil.CircuitOrderMachine;
import gregtech.testutil.HeadlessRecipeTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessRecipeTestExtension.class)
class CoverProgrammableHatchDefaultDecoderTest {

    private static ItemStack circuitTemplate;

    @BeforeAll
    static void initCircuitItem() {
        StandardMetaItem meta = new StandardMetaItem();
        meta.addItem(1, "prog_circuit_s2_test").addComponents(new ProgrammableCircuit());
        circuitTemplate = new ItemStack(meta, 1, 1);
    }

    @Test
    void defaultDecoderIgnoresNonCircuitAndEmptyWrappedCircuit() {
        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(0, new ItemStack(Items.STICK, 1));
        ItemStack corruptWrapped = circuitTemplate.copy();
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("targetItem", new NBTTagCompound());
        corruptWrapped.setTagCompound(tag);
        inv.setStackInSlot(1, corruptWrapped);
        IGhostSlotConfigurable cfg = mock(IGhostSlotConfigurable.class);
        when(cfg.hasGhostCircuitInventory()).thenReturn(true);

        CoverProgrammableHatch.processImportItems(inv, cfg);

        assertEquals(1, inv.getStackInSlot(0).getCount());
        assertEquals(1, inv.getStackInSlot(1).getCount());
    }

    @Test
    void defaultDecoderAppliesBlankAndWrappedCircuitsAndConsumesThem() {
        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(0, circuitTemplate.copy());
        ItemStack wrapped = circuitTemplate.copy();
        ProgrammableCircuit.wrap(new ItemStack(Items.DIAMOND, 1), wrapped);
        inv.setStackInSlot(1, wrapped);
        IGhostSlotConfigurable cfg = mock(IGhostSlotConfigurable.class);
        when(cfg.hasGhostCircuitInventory()).thenReturn(true);

        CoverProgrammableHatch.processImportItems(inv, cfg);

        assertTrue(inv.getStackInSlot(0).isEmpty());
        assertTrue(inv.getStackInSlot(1).isEmpty());
        verify(cfg).setGhostCustomStack(ItemStack.EMPTY);
        verify(cfg).setGhostCustomStack(argThat(s -> s.getItem() == Items.DIAMOND));
    }

    @Test
    void pendingClearDoesNotSpendAProgrammingItemUntilTheOrderIsRemoved() {
        CircuitOrderMachine machine = new CircuitOrderMachine(null);
        CircuitOrder order = new CircuitOrder(CircuitIntent.CLEAR,
                Collections.singletonList(new ItemStack(Items.STICK)), Collections.emptyList());
        assertEquals(CircuitCommitResult.COMMITTED, machine.tryCommit(order));
        machine.items.setStackInSlot(1, circuitTemplate.copy());
        CoverProgrammableHatch.processImportItems(machine.getImportItems(), machine);
        assertEquals(1, machine.items.getStackInSlot(1).getCount());
        machine.items.extractItem(0, 1, false);
        CoverProgrammableHatch.processImportItems(machine.getImportItems(), machine);
        assertTrue(machine.items.getStackInSlot(1).isEmpty());
    }
}
