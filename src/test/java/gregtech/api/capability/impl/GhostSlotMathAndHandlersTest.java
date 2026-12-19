package gregtech.api.capability.impl;

import gregtech.api.GregTechAPI;
import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.recipes.ingredients.IntCircuitIngredient;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.common.items.MetaItems;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class GhostSlotMathAndHandlersTest {

    private static final StandardMetaItem META = new StandardMetaItem();
    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;
    private static MetaItem<?>.MetaValueItem prevCircuit;

    @BeforeAll
    static void init() {
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) {
            Materials.Stone = MarkerMaterials.Empty;
        }
        prevCircuit = MetaItems.INTEGRATED_CIRCUIT;
        MetaItems.INTEGRATED_CIRCUIT = META.addItem(1, "test_ghost_circuit_item");
    }

    @AfterAll
    static void restore() {
        MetaItems.INTEGRATED_CIRCUIT = prevCircuit;
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
    }

    @Property(tries = 150)
    void addIndexClampedAlwaysRespectsRangeAndSpecialSentinels(
            @ForAll int current, @ForAll int delta) {
        int noCfg = GhostCircuitItemStackHandler.NO_CONFIG;
        int custom = GhostCircuitItemStackHandler.CUSTOM_ITEM_CONFIG;
        int min = IntCircuitIngredient.CIRCUIT_MIN;
        int max = IntCircuitIngredient.CIRCUIT_MAX;
        int result = GhostSlotMath.addIndexClamped(current, delta, min, max, noCfg, custom);
        if (current == noCfg || current == custom) {
            assertEquals(current, result);
        } else {
            assertTrue(result >= min && result <= max);
        }
    }

    @Test
    void ghostSlotMathValidatesMoldRangeAndInvertedBounds() {
        assertFalse(GhostSlotMath.isValidMoldIndex(-1, 5));
        assertTrue(GhostSlotMath.isValidMoldIndex(0, 5));
        assertTrue(GhostSlotMath.isValidMoldIndex(4, 5));
        assertFalse(GhostSlotMath.isValidMoldIndex(5, 5));
        assertFalse(GhostSlotMath.isValidMoldIndex(0, 0));
        assertEquals(3, GhostSlotMath.addIndexClamped(3, 5, 10, 5, -1, -2));
    }

    @Test
    void addCircuitValueGuardsCustomStackAndSignedIntOverflow() {
        StubMte mte = new StubMte();
        GhostCircuitItemStackHandler handler = new GhostCircuitItemStackHandler(mte);
        handler.setCustomStack(new ItemStack(Items.APPLE, 4));
        handler.addCircuitValue(0);
        assertTrue(handler.hasCustomStack());
        assertEquals(GhostCircuitItemStackHandler.CUSTOM_ITEM_CONFIG, handler.getCircuitValue());
        assertEquals(1, handler.getStackInSlot(0).getCount());

        handler.setCircuitValue(10);
        handler.addCircuitValue(Integer.MAX_VALUE);
        assertEquals(IntCircuitIngredient.CIRCUIT_MAX, handler.getCircuitValue());
        handler.addCircuitValue(Integer.MIN_VALUE);
        assertEquals(IntCircuitIngredient.CIRCUIT_MIN, handler.getCircuitValue());
    }

    @Test
    void circuitHandlerValidatesRangeNbtInsertExtractAndNotifications() {
        StubMte mte = new StubMte();
        GhostCircuitItemStackHandler handler = new GhostCircuitItemStackHandler(mte);
        assertThrows(IllegalArgumentException.class, () -> handler.setCircuitValue(999));
        assertThrows(IndexOutOfBoundsException.class, () -> handler.getStackInSlot(1));
        assertEquals(1, handler.getSlots());
        assertEquals(1, handler.getSlotLimit(0));

        ItemStack stick = new ItemStack(Items.STICK);
        assertEquals(stick, handler.insertItem(0, stick, false));
        handler.setCircuitValue(5);
        NBTTagCompound tag = new NBTTagCompound();
        handler.write(tag);
        handler.setStackInSlot(0, ItemStack.EMPTY);
        assertFalse(handler.hasCircuitValue());
        handler.read(tag);
        assertEquals(5, handler.getCircuitValue());
        assertTrue(handler.extractItem(0, 0, false).isEmpty());
        assertTrue(mte.notified > 0);
        handler.removeNotifiableMetaTileEntity(mte);
    }

    private static final class StubMte extends MetaTileEntity {
        int notified;
        StubMte() { super(new ResourceLocation("gregtech", "test_ghost_circuit_mte")); }
        @Override public boolean isValid() { return true; }
        @Override public void addNotifiedInput(Object input) { notified++; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity h) { return this; }
        @Override public Pair<TextureAtlasSprite, Integer> getParticleTexture() { return null; }
        @Override public void renderMetaTileEntity(CCRenderState r, Matrix4 t, IVertexOperation[] p) {}
        @Override protected boolean openGUIOnRightClick() { return false; }
    }
}
