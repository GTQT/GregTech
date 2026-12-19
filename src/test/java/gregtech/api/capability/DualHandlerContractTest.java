package gregtech.api.capability;

import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.capability.impl.NotifiableFluidTank;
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
import net.minecraftforge.items.IItemHandlerModifiable;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class DualHandlerContractTest {

    private static Fluid testFluid;

    @BeforeAll
    static void init() {
        testFluid = RecipeUnitTestFixtures.testFluid("dual_handler_unit_water");
    }

    @Test
    void setStackInSlotCopiesOldStackBeforeDelegateMutation() {
        ItemStack live = new ItemStack(Items.IRON_INGOT, 2);
        IItemHandlerModifiable items = mock(IItemHandlerModifiable.class);
        when(items.getStackInSlot(0)).thenReturn(live);
        StubMte mte = new StubMte();
        DualHandler dual = new DualHandler(items, new FluidTank(1000), false);
        dual.addNotifiableMetaTileEntity(mte);

        ItemStack replacement = new ItemStack(Items.GOLD_INGOT, 2);
        dual.setStackInSlot(0, replacement);

        assertEquals(1, mte.notifiedInCount());
        assertEquals(Items.IRON_INGOT, live.getItem());
    }

    @Test
    void zeroAmountDrainDoesNotNotifyListeners() {
        IMultipleTankHandler fluids = mock(IMultipleTankHandler.class);
        when(fluids.iterator()).thenReturn(Collections.emptyIterator());
        when(fluids.drain(any(FluidStack.class), eq(true))).thenReturn(new FluidStack(testFluid, 0));
        when(fluids.drain(100, true)).thenReturn(new FluidStack(testFluid, 0));
        StubMte mte = new StubMte();
        DualHandler dual = new DualHandler(mock(IItemHandlerModifiable.class), fluids, false);
        dual.addNotifiableMetaTileEntity(mte);

        dual.drain(new FluidStack(testFluid, 100), true);
        dual.drain(100, true);

        assertEquals(0, mte.notifiedInCount());
        assertNull(dual.getFluidTanks().isEmpty() ? null : dual.getTankAt(0));
    }

    @Test
    void wrapRebindsForeignDualEntryToNewParent() {
        NotifiableFluidTank raw = new NotifiableFluidTank(1000, null, false);
        FluidTankList list = new FluidTankList(false, raw);
        DualHandler first = new DualHandler(mock(IItemHandlerModifiable.class), list, false);
        DualHandler second = new DualHandler(mock(IItemHandlerModifiable.class), first, true);

        IMultipleTankHandler.ITankEntry entry = second.getTankAt(0);
        assertSame(second, entry.getParent());
        assertSame(first.getTankAt(0), entry.getDelegate());
        assertSame(first, first.getTankAt(0).getParent());
        assertTrue(second.isExport());
    }

    @Test
    void getBackingNotifiersUnwrapsNestedItemAndFluidNotifiers() {
        StubMte mte = new StubMte();
        NotifiableItemStackHandler itemHandler = new NotifiableItemStackHandler(mte, 1, null, false);
        ItemHandlerList itemList = new ItemHandlerList(itemHandler);
        NotifiableFluidTank rawTank = new NotifiableFluidTank(1000, null, false);
        FluidTankList fluidList = new FluidTankList(false, rawTank);
        DualHandler inner = new DualHandler(itemList, fluidList, false);
        DualHandler outer = new DualHandler(itemList, inner, false);

        Collection<INotifiableHandler> notifiers = outer.getBackingNotifiers();
        assertTrue(notifiers.contains(outer));
        assertTrue(notifiers.contains(itemHandler));
        assertTrue(notifiers.contains(rawTank));

        outer.addNotifiableMetaTileEntity(mte);
        outer.fill(new FluidStack(testFluid, 100), true);
        assertTrue(mte.notifiedInCount() >= 1);
        outer.removeNotifiableMetaTileEntity(mte);
    }

    @Test
    void dualEntryDelegatesFillDrainAndNotification() {
        StubMte mte = new StubMte();
        NotifiableFluidTank raw = new NotifiableFluidTank(1000, null, true);
        DualHandler dual = new DualHandler(new NotifiableItemStackHandler(mte, 1, null, true), raw, true);
        DualHandler.DualEntry entry = (DualHandler.DualEntry) dual.getTankAt(0);
        entry.addNotifiableMetaTileEntity(mte);

        assertEquals(250, entry.fill(new FluidStack(testFluid, 250), true));
        assertEquals(100, entry.drain(new FluidStack(testFluid, 100), true).amount);
        assertEquals(50, entry.drain(50, true).amount);
        assertEquals(100, entry.getTankProperties()[0].getContents().amount);
        assertTrue(mte.notifiedOutCount() >= 3);
        entry.removeNotifiableMetaTileEntity(mte);
    }

    private static final class StubMte extends MetaTileEntity {

        final List<Object> inputs = new ArrayList<>();
        final List<Object> outputs = new ArrayList<>();

        StubMte() {
            super(new ResourceLocation("gregtech", "test_dual_handler_mte"));
        }

        @Override
        public boolean isValid() {
            return true;
        }

        @Override
        public MetaTileEntity createMetaTileEntity(IGregTechTileEntity holder) {
            return this;
        }

        @Override
        public Pair<TextureAtlasSprite, Integer> getParticleTexture() {
            return null;
        }

        @Override
        public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {}

        @Override
        protected boolean openGUIOnRightClick() {
            return false;
        }

        @Override
        public void addNotifiedInput(Object input) {
            inputs.add(input);
        }

        @Override
        public void addNotifiedOutput(Object output) {
            outputs.add(output);
        }

        int notifiedInCount() {
            return inputs.size();
        }

        int notifiedOutCount() {
            return outputs.size();
        }
    }
}
