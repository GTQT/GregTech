package gregtech.common.blocks.material;

import net.minecraft.block.material.EnumPushReaction;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTBlockMaterialsTest {

    @Test
    void powderbarrelMaterialIsStoneColoredImmovableAndAdventureExempt() {
        Material powderbarrel = GTBlockMaterials.POWDERBARREL;
        assertNotNull(powderbarrel);
        assertSame(MapColor.STONE, powderbarrel.getMaterialMapColor());
        assertEquals(EnumPushReaction.BLOCK, powderbarrel.getPushReaction());
        assertTrue(powderbarrel.isToolNotRequired());
        assertTrue(powderbarrel.isSolid());
        assertTrue(powderbarrel.isOpaque());
        assertTrue(powderbarrel.blocksMovement());
        assertFalse(powderbarrel.getCanBurn());
        assertFalse(powderbarrel.isLiquid());
        assertFalse(powderbarrel.isReplaceable());
    }
}
