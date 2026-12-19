package gregtech.api.capability.impl;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class NotifiableHandlersTest {

    private static Fluid water;

    @BeforeAll
    static void init() {
        water = RecipeUnitTestFixtures.testFluid("notifiable_handlers_water");
    }

    @Test
    void notifiableFluidTankAndFilteredHandlerNotifyOnlyValidMtes() {
        StubMte valid = new StubMte(true);
        StubMte invalid = new StubMte(false);
        NotifiableFluidTank tank = new NotifiableFluidTank(1000, valid, false);
        tank.addNotifiableMetaTileEntity(invalid);
        tank.fill(new FluidStack(water, 200), true);
        assertEquals(1, valid.inputs);
        assertEquals(0, invalid.inputs);
        tank.removeNotifiableMetaTileEntity(valid);
        tank.drain(100, true);
        assertEquals(1, valid.inputs);

        NotifiableFilteredFluidHandler filtered = new NotifiableFilteredFluidHandler(1000, valid, true);
        filtered.addNotifiableMetaTileEntity(valid);
        filtered.fill(new FluidStack(water, 100), true);
        assertEquals(1, valid.outputs);
        filtered.removeNotifiableMetaTileEntity(valid);
    }

    @Test
    void notifiableItemStackHandlerTracksValidAndRemovedListeners() {
        StubMte mte = new StubMte(true);
        NotifiableItemStackHandler handler = new NotifiableItemStackHandler(mte, 2, mte, true);
        handler.addNotifiableMetaTileEntity(null);
        handler.setStackInSlot(0, new ItemStack(Items.COAL, 3));
        assertEquals(1, mte.outputs);

        handler.removeNotifiableMetaTileEntity(mte);
        handler.setStackInSlot(1, new ItemStack(Items.APPLE, 1));
        assertEquals(1, mte.outputs);
    }

    @Test
    void itemHandlerProxyHandlesNullHandlersAndSlotCountOverflow() {
        IItemHandler huge = mock(IItemHandler.class);
        when(huge.getSlots()).thenReturn(Integer.MAX_VALUE);
        ItemHandlerProxy overflow = new ItemHandlerProxy(huge, new ItemStackHandler(5));
        assertEquals(Integer.MAX_VALUE, overflow.getSlots());

        ItemHandlerProxy empty = new ItemHandlerProxy(null, null);
        ItemStack stick = new ItemStack(Items.STICK);
        assertEquals(0, empty.getSlots());
        assertTrue(empty.getStackInSlot(0).isEmpty());
        assertEquals(stick, empty.insertItem(0, stick, false));
        assertTrue(empty.extractItem(0, 1, false).isEmpty());
        assertEquals(0, empty.getSlotLimit(0));
        assertFalse(empty.isItemValid(0, stick));
    }

    @Test
    void filteredItemHandlerConstructorsAndCapabilityFilterWork() {
        FilteredItemHandler single = new FilteredItemHandler(null);
        assertEquals(1, single.getSlots());
        NonNullList<ItemStack> preset = NonNullList.withSize(2, ItemStack.EMPTY);
        FilteredItemHandler fromList = new FilteredItemHandler(null, preset);
        assertEquals(2, fromList.getSlots());
        assertTrue(fromList.isItemValid(0, new ItemStack(Items.COAL)));
        Capability<?> cap = mock(Capability.class);
        assertFalse(FilteredItemHandler.getCapabilityFilter(cap).test(new ItemStack(Items.STICK)));
    }

    @Test
    void notifiableHandlersSkipInvalidEntitiesAndDuplicateRegistrations() {
        StubMte valid = new StubMte(true);
        StubMte invalid = new StubMte(false);
        NotifiableFilteredFluidHandler fluid = new NotifiableFilteredFluidHandler(1000, invalid, false);
        fluid.addNotifiableMetaTileEntity(null);
        fluid.addNotifiableMetaTileEntity(valid);
        fluid.addNotifiableMetaTileEntity(valid);
        fluid.fill(new FluidStack(water, 100), true);
        assertEquals(1, valid.inputs);
        assertEquals(0, invalid.inputs);

        NotifiableItemStackHandler items = new NotifiableItemStackHandler(null, 1, invalid, true);
        items.addNotifiableMetaTileEntity(valid);
        items.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 1));
        assertEquals(1, valid.outputs);
        assertEquals(0, invalid.outputs);
    }

    private static final class StubMte extends MetaTileEntity {
        final boolean valid;
        int inputs;
        int outputs;
        StubMte(boolean valid) {
            super(new ResourceLocation("gregtech", "test_notifiable_mte_" + valid));
            this.valid = valid;
        }
        @Override public boolean isValid() { return valid; }
        @Override public void addNotifiedInput(Object input) { inputs++; }
        @Override public void addNotifiedOutput(Object output) { outputs++; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity h) { return this; }
        @Override public Pair<TextureAtlasSprite, Integer> getParticleTexture() { return null; }
        @Override public void renderMetaTileEntity(CCRenderState r, Matrix4 t, IVertexOperation[] p) {}
        @Override protected boolean openGUIOnRightClick() { return false; }
    }
}
