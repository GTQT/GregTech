package gregtech.api.capability.impl;

import gregtech.api.GregTechAPI;
import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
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
class GhostMoldHandlerTest {

    private static final StandardMetaItem META = new StandardMetaItem();
    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;
    private static MetaItem<?>.MetaValueItem[] prevMolds;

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
        prevMolds = MetaItems.SHAPE_MOLDS.clone();
        for (int i = 0; i < MetaItems.SHAPE_MOLDS.length; i++) {
            MetaItems.SHAPE_MOLDS[i] = META.addItem(100 + i, "test_ghost_mold_" + i);
        }
    }

    @AfterAll
    static void restore() {
        if (prevMolds != null) {
            System.arraycopy(prevMolds, 0, MetaItems.SHAPE_MOLDS, 0, prevMolds.length);
        }
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
    }

    @Test
    void addCircuitValueClampsToLengthMinusOneAndProtectsCustomStack() {
        StubMte mte = new StubMte();
        GhostMoldItemStackHandler handler = new GhostMoldItemStackHandler(mte);
        handler.setCustomStack(new ItemStack(Items.GOLD_INGOT, 3));
        handler.addCircuitValue(5);
        assertTrue(handler.hasCustomStack());

        handler.setCircuitValue(0);
        handler.addCircuitValue(Integer.MAX_VALUE);
        assertEquals(MetaItems.SHAPE_MOLDS.length - 1, handler.getCircuitValue());
        handler.addCircuitValue(Integer.MIN_VALUE);
        assertEquals(0, handler.getCircuitValue());
    }

    @Test
    void readRejectsIndexEqualToArrayLengthAndAcceptsCustomStack() {
        GhostMoldItemStackHandler handler = new GhostMoldItemStackHandler(new StubMte());
        NBTTagCompound outOfRange = new NBTTagCompound();
        outOfRange.setInteger("GhostMould", MetaItems.SHAPE_MOLDS.length);
        handler.read(outOfRange);
        assertEquals(GhostMoldItemStackHandler.NO_CONFIG, handler.getCircuitValue());

        NBTTagCompound valid = new NBTTagCompound();
        valid.setInteger("GhostMould", MetaItems.SHAPE_MOLDS.length - 1);
        handler.read(valid);
        assertEquals(MetaItems.SHAPE_MOLDS.length - 1, handler.getCircuitValue());

        handler.setCustomStack(new ItemStack(Items.DIAMOND, 2));
        NBTTagCompound customTag = new NBTTagCompound();
        handler.write(customTag);
        handler.setCircuitValue(GhostMoldItemStackHandler.NO_CONFIG);
        handler.read(customTag);
        assertTrue(handler.hasCustomStack());
        assertEquals(Items.DIAMOND, handler.getStackInSlot(0).getItem());
    }

    @Test
    void setMoldValueFromStackClearsOnNonMoldAndValidatesSlot() {
        StubMte mte = new StubMte();
        GhostMoldItemStackHandler handler = new GhostMoldItemStackHandler(mte);
        handler.addNotifiableMetaTileEntity(mte);
        handler.setStackInSlot(0, MetaItems.SHAPE_MOLDS[2].getStackForm());
        assertEquals(2, handler.getCircuitValue());

        handler.setMoldValueFromStack(new ItemStack(Items.STICK));
        assertFalse(handler.hasCircuitValue());
        assertEquals(1, handler.getSlots());
        assertEquals(1, handler.getSlotLimit(0));
        assertThrows(IllegalArgumentException.class, () -> handler.setCircuitValue(MetaItems.SHAPE_MOLDS.length));
        assertThrows(IndexOutOfBoundsException.class, () -> handler.getStackInSlot(1));
        assertTrue(handler.extractItem(0, 0, false).isEmpty());
        handler.removeNotifiableMetaTileEntity(mte);
        assertTrue(mte.notified > 0);
    }

    private static final class StubMte extends MetaTileEntity {
        int notified;
        StubMte() { super(new ResourceLocation("gregtech", "test_ghost_mold_mte")); }
        @Override public boolean isValid() { return true; }
        @Override public void addNotifiedInput(Object input) { notified++; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity h) { return this; }
        @Override public Pair<TextureAtlasSprite, Integer> getParticleTexture() { return null; }
        @Override public void renderMetaTileEntity(CCRenderState r, Matrix4 t, IVertexOperation[] p) {}
        @Override protected boolean openGUIOnRightClick() { return false; }
    }
}
