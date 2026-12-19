package gregtech.api.items.itemhandlers;

import gregtech.api.capability.DualHandler;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.capability.impl.NotifiableItemStackHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.common.covers.filter.FluidFilterContainer;
import gregtech.common.covers.filter.ItemFilterContainer;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class ApiItemHandlersEdgeTest {

    private static Fluid water;

    @BeforeAll
    static void init() {
        water = RecipeUnitTestFixtures.testFluid("api_item_handler_edge_water");
    }

    @Test
    void filteredExportDelegatesSlotMethodsAndNotifierSubscriptions() {
        ItemStackHandler plain = new ItemStackHandler(2);
        ItemFilterContainer filter = mock(ItemFilterContainer.class);
        FilteredExportItemHandler plainWrap = new FilteredExportItemHandler(plain, filter);
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 5);
        plainWrap.setStackInSlot(0, iron);

        assertEquals(2, plainWrap.getSlots());
        assertEquals(5, plainWrap.getStackInSlot(0).getCount());
        assertEquals(64, plainWrap.getSlotLimit(0));
        assertTrue(plainWrap.getBackingNotifiers().isEmpty());

        NotifiableItemStackHandler notifiable = new NotifiableItemStackHandler(null, 1, null, false);
        FilteredExportItemHandler notifWrap = new FilteredExportItemHandler(notifiable, null);
        StubMte mte = new StubMte();
        notifWrap.addNotifiableMetaTileEntity(mte);
        notifWrap.setStackInSlot(0, iron);
        assertEquals(1, mte.inputs);
        notifWrap.removeNotifiableMetaTileEntity(mte);
        notifWrap.setStackInSlot(0, new ItemStack(Items.COAL, 1));
        assertEquals(1, mte.inputs);
    }

    @Test
    void filteredDualHandlerAllowsEverythingWhenFiltersAreNull() {
        DualHandler base = new DualHandler(new ItemStackHandler(1), new FluidTankList(false, new FluidTank(1000)), false);
        FilteredDualHandler open = new FilteredDualHandler(base, null, null);
        assertTrue(open.insertItem(0, new ItemStack(Items.STICK, 2), false).isEmpty());
        assertEquals(250, open.fill(new FluidStack(water, 250), true));

        ItemFilterContainer itemFilter = mock(ItemFilterContainer.class);
        FluidFilterContainer fluidFilter = mock(FluidFilterContainer.class);
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 1);
        FluidStack waterStack = new FluidStack(water, 100);
        when(itemFilter.test(iron)).thenReturn(true);
        when(fluidFilter.test(waterStack)).thenReturn(true);
        FilteredDualHandler filtered = new FilteredDualHandler(
                new DualHandler(new ItemStackHandler(1), new FluidTankList(false, new FluidTank(1000)), false),
                itemFilter, fluidFilter);
        assertTrue(filtered.insertItem(0, iron, false).isEmpty());
        assertEquals(100, filtered.fill(waterStack, true));
    }

    @Test
    void gtAndLockableItemStackHandlersCoverConstructorsEmptyAndUnlockedBranches() {
        StubMte mte = new StubMte();
        GTItemStackHandler defaultGt = new GTItemStackHandler(mte);
        GTItemStackHandler listGt = new GTItemStackHandler(mte, NonNullList.withSize(2, ItemStack.EMPTY));
        assertSame(mte, defaultGt.getMetaTileEntity());
        assertEquals(1, defaultGt.getSlots());
        listGt.setAllowSameItemInsert(false);
        listGt.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 1));
        assertTrue(listGt.insertItem(0, ItemStack.EMPTY, false).isEmpty());
        assertTrue(listGt.insertItem(0, new ItemStack(Items.IRON_INGOT, 1), false).isEmpty());
        assertTrue(listGt.insertItem(1, new ItemStack(Items.GOLD_INGOT, 1), false).isEmpty());

        LockableItemStackHandler lockable = new LockableItemStackHandler(mte, false);
        assertTrue(lockable.isItemValid(0, new ItemStack(Items.STICK)));
        assertTrue(lockable.insertItem(0, new ItemStack(Items.STICK, 1), true).isEmpty());
        lockable.setLock(true);
        assertTrue(lockable.getLockedObject().isEmpty());
        lockable.setStackInSlot(0, new ItemStack(Items.COAL, 1));
        lockable.setLock(true);
        assertTrue(lockable.isItemValid(0, new ItemStack(Items.COAL)));
        assertTrue(lockable.insertItem(0, new ItemStack(Items.COAL, 1), true).isEmpty());
        lockable.setLock(false);
        assertFalse(lockable.isLocked());
        assertTrue(lockable.getLockedObject().isEmpty());
    }

    private static final class StubMte extends MetaTileEntity {
        int inputs;
        StubMte() { super(new ResourceLocation("gregtech", "test_api_item_handler_edge_mte")); }
        @Override public boolean isValid() { return true; }
        @Override public void addNotifiedInput(Object input) { inputs++; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity h) { return this; }
        @Override public Pair<TextureAtlasSprite, Integer> getParticleTexture() { return null; }
        @Override public void renderMetaTileEntity(CCRenderState r, Matrix4 t, IVertexOperation[] p) {}
        @Override protected boolean openGUIOnRightClick() { return false; }
    }
}
