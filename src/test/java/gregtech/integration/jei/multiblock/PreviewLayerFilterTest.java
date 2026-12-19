package gregtech.integration.jei.multiblock;

import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;

import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PreviewLayerFilterTest {

    @Test
    void layerVisibilityDependsOnlyOnRelativeHeightAndClearsForFullStructure() {
        int minY = 6;
        int selectedLayer = 1;
        BlockPos casing = new BlockPos(1, minY + 1, 10);
        Predicate<BlockPos> layer = PreviewSceneLoader.layerFilter(minY, selectedLayer);
        assertNotNull(layer);
        assertTrue(layer.test(casing));
        assertTrue(layer.test(casing.north()));
        assertFalse(layer.test(casing.up()));
        assertFalse(layer.test(casing.down()));
        assertNull(PreviewSceneLoader.layerFilter(minY, -1));
    }
}
