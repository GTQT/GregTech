package gregtech.api.capability;

import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.capability.impl.NotifiableItemStackHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.ItemStackHandler;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class DualHandlerEdgeTest {

    private static Fluid water;

    @BeforeAll
    static void init() {
        water = RecipeUnitTestFixtures.testFluid("dual_handler_edge_water");
    }

    @Test
    void dualHandlerDelegatesGettersAndSkipsNotifyOnSimulateOrNoOp() {
        ItemStackHandler items = new ItemStackHandler(1);
        items.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 4));
        StubMte mte = new StubMte();
        DualHandler dual = new DualHandler(items, new FluidTank(1000), false);
        dual.addNotifiableMetaTileEntity(mte);
        dual.addNotifiableMetaTileEntity(null);
        dual.addNotifiableMetaTileEntity(mte);

        assertEquals(4, dual.getStackInSlot(0).getCount());
        assertEquals(64, dual.getSlotLimit(0));
        assertEquals(1, dual.getTankProperties().length);
        assertEquals(1, dual.getTanks());
        assertFalse(dual.isExport());
        assertFalse(dual.allowSameFluidFill());
        assertTrue(new DualHandler(items, new FluidTankList(true, new FluidTank(100)), true).allowSameFluidFill());
        assertEquals(2, dual.extractItem(0, 2, true).getCount());
        assertTrue(dual.extractItem(0, 0, false).isEmpty());
        assertTrue(dual.insertItem(0, new ItemStack(Items.GOLD_INGOT, 1), true).getCount() == 1);
        dual.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 4));
        assertEquals(100, dual.fill(new FluidStack(water, 100), false));
        assertEquals(0, dual.fill(new FluidStack(water, 0), true));
        assertNull(dual.drain(100, false));
        assertNull(dual.drain(new FluidStack(water, 100), true));
        assertEquals(0, mte.inputs);
    }

    @Test
    void dualHandlerNotifiesOnExtractInsertFillAndDrainWhenMutated() {
        ItemStackHandler items = new ItemStackHandler(1);
        StubMte mte = new StubMte();
        DualHandler dual = new DualHandler(items, new FluidTank(1000), false);
        dual.addNotifiableMetaTileEntity(mte);

        assertTrue(dual.insertItem(0, new ItemStack(Items.COAL, 4), false).isEmpty());
        dual.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));
        assertEquals(Items.IRON_INGOT, items.getStackInSlot(0).getItem());
        assertEquals(1, dual.extractItem(0, 1, false).getCount());
        assertEquals(300, dual.fill(new FluidStack(water, 300), true));
        assertEquals(100, dual.drain(new FluidStack(water, 100), true).amount);
        assertEquals(50, dual.drain(50, false).amount);
        assertEquals(50, dual.drain(50, true).amount);
        assertNull(dual.drain(new FluidStack(water, 0), true));
        assertEquals(6, mte.inputs);
    }

    @Test
    void dualEntryNotifiesOnMutationsAndStopsAfterUnsubscribe() {
        StubMte mte = new StubMte();
        DualHandler dual = new DualHandler(new ItemStackHandler(1), new FluidTank(1000), false);
        DualHandler.DualEntry entry = (DualHandler.DualEntry) dual.getTankAt(0);
        entry.addNotifiableMetaTileEntity(mte);

        assertEquals(100, entry.fill(new FluidStack(water, 100), false));
        assertEquals(0, entry.fill(new FluidStack(water, 0), true));
        assertNull(entry.drain(new FluidStack(water, 50), false));
        assertNull(entry.drain(50, false));
        assertNull(entry.drain(50, true));
        assertEquals(0, mte.inputs);
        assertEquals(200, entry.fill(new FluidStack(water, 200), true));
        assertEquals(50, entry.drain(new FluidStack(water, 50), true).amount);
        assertEquals(50, entry.drain(50, true).amount);
        assertEquals(3, mte.inputs);
        entry.removeNotifiableMetaTileEntity(mte);
        assertEquals(50, entry.drain(50, true).amount);
        assertEquals(3, mte.inputs);
    }

    @Test
    void backingNotifiersAndSubscriptionsHandlePlainNotifiableAndUnwrappedTanks() {
        StubMte mte = new StubMte();
        NotifiableItemStackHandler singleNotif = new NotifiableItemStackHandler(mte, 1, null, false);
        DualHandler withSingle = new DualHandler(singleNotif, new FluidTank(1000), false);
        withSingle.addNotifiableMetaTileEntity(mte);
        singleNotif.setStackInSlot(0, new ItemStack(Items.COAL, 1));
        assertEquals(1, mte.inputs);
        withSingle.removeNotifiableMetaTileEntity(mte);
        singleNotif.setStackInSlot(0, new ItemStack(Items.COAL, 2));
        assertEquals(1, mte.inputs);

        ItemHandlerList mixedItems = new ItemHandlerList(new ItemStackHandler(1), singleNotif);
        IMultipleTankHandler.ITankEntry wrappedNotif = mock(IMultipleTankHandler.ITankEntry.class,
                org.mockito.Mockito.withSettings().extraInterfaces(INotifiableHandler.class));
        when(wrappedNotif.getDelegate()).thenReturn(new FluidTank(100));
        IMultipleTankHandler wrappedFluids = mock(IMultipleTankHandler.class);
        when(wrappedFluids.iterator()).thenAnswer(call -> Collections.singletonList(wrappedNotif).iterator());
        DualHandler mixed = new DualHandler(mixedItems, wrappedFluids, false);
        mixed.addNotifiableMetaTileEntity(mte);
        singleNotif.setStackInSlot(0, new ItemStack(Items.COAL, 3));
        assertEquals(2, mte.inputs);
        mixed.removeNotifiableMetaTileEntity(mte);
        singleNotif.setStackInSlot(0, new ItemStack(Items.COAL, 4));
        assertEquals(2, mte.inputs);
        assertEquals(3, mixed.getBackingNotifiers().size());
    }

    private static final class StubMte extends MetaTileEntity {
        int inputs;

        StubMte() {
            super(new ResourceLocation("gregtech", "test_dual_handler_edge_mte"));
        }

        @Override public boolean isValid() { return true; }
        @Override public void addNotifiedInput(Object input) { inputs++; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity holder) { return this; }
        @Override public Pair<TextureAtlasSprite, Integer> getParticleTexture() { return null; }
        @Override public void renderMetaTileEntity(CCRenderState r, Matrix4 t, IVertexOperation[] p) {}
        @Override protected boolean openGUIOnRightClick() { return false; }
    }
}
