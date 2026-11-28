package gregtech.integration.jei.multiblock;

import gregtech.integration.jei.multiblock.MultiblockInfoRecipeWrapper.CameraDragMode;

import net.minecraft.util.EnumFacing;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PreviewCameraControllerTest {

    @Test
    void orbitWrapsHorizontalPitchAndClampsVerticalYaw() {
        PreviewCameraController camera = new PreviewCameraController();

        camera.orbit(-30.0F, 120.0F);
        assertEquals(330.0F, camera.getRotationPitch(), 1.0E-4F);
        assertEquals(89.9F, camera.getRotationYaw(), 1.0E-4F);

        camera.orbit(45.0F, -250.0F);
        assertEquals(15.0F, camera.getRotationPitch(), 1.0E-4F);
        assertEquals(-89.9F, camera.getRotationYaw(), 1.0E-4F);
    }

    @Test
    void zoomClampsWithinSupportedBoundsAndFramingMatchesOrientation() {
        PreviewCameraController camera = new PreviewCameraController();
        camera.setZoom(3.2F);
        camera.adjustZoom(1);
        assertEquals(3.0F, camera.getZoom(), 1.0E-4F);

        camera.setZoom(998.8F);
        camera.adjustZoom(-1);
        assertEquals(999.0F, camera.getZoom(), 1.0E-4F);

        assertEquals(50.0F, PreviewCameraController.defaultHorizontalAngle(EnumFacing.UP), 1.0E-4F);
        assertEquals(50.0F, PreviewCameraController.defaultHorizontalAngle(EnumFacing.SOUTH), 1.0E-4F);
        assertEquals(1.0F, PreviewCameraController.resolutionFactor(1024), 1.0E-4F);
    }

    @Test
    void dragIgnoresMicroJitterAndReanchorsOnModeSwitch() {
        PreviewCameraController camera = new PreviewCameraController();

        assertFalse(camera.updateDrag(CameraDragMode.ROTATE, 100, 100, 200, null, -1));
        assertFalse(camera.updateDrag(CameraDragMode.ROTATE, 102, 101, 200, null, -1));
        assertEquals(0.0F, camera.getRotationPitch(), 1.0E-4F);

        assertTrue(camera.updateDrag(CameraDragMode.ROTATE, 105, 100, 200, null, -1));
        assertEquals(5.0F, camera.getRotationPitch(), 1.0E-4F);

        assertFalse(camera.updateDrag(CameraDragMode.PAN, 120, 120, 200, null, -1));
        assertFalse(camera.updateDrag(null, 120, 120, 200, null, -1));
    }

    @Test
    void channelSliderIndexAndValueRoundTripCorrectly() {
        assertEquals(0, StructurePreviewModel.getSliderStepCount(1, 0));
        assertEquals(5, StructurePreviewModel.getSliderStepCount(2, 6));
        assertEquals(0, StructurePreviewModel.channelValueToSliderIndex(0, 2, 6));
        assertEquals(1, StructurePreviewModel.channelValueToSliderIndex(2, 2, 6));
        assertEquals(5, StructurePreviewModel.channelValueToSliderIndex(6, 2, 6));
        assertEquals(0, StructurePreviewModel.sliderIndexToChannelValue(0, 2, 6));
        assertEquals(4, StructurePreviewModel.sliderIndexToChannelValue(3, 2, 6));
        assertEquals(6, StructurePreviewModel.sliderIndexToChannelValue(99, 2, 6));
    }
}
