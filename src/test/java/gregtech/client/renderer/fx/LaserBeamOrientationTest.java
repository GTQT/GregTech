package gregtech.client.renderer.fx;

import codechicken.lib.vec.Vector3;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.DoubleRange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LaserBeamOrientationTest {

    @Property
    void yawAndPitchStayFiniteForAllWorldAxes(@ForAll @DoubleRange(min = -128, max = 128) double x,
                                              @ForAll @DoubleRange(min = -128, max = 128) double y,
                                              @ForAll @DoubleRange(min = -128, max = 128) double z) {
        float yaw = LaserBeamRenderer.beamYaw(x, z);
        float pitch = LaserBeamRenderer.beamPitch(x, y, z);
        assertTrue(yaw >= -180 && yaw <= 180);
        assertTrue(pitch >= -90 && pitch <= 90);
    }

    @Test
    void verticalBeamAndCollinearCameraHaveDefinedRotations() {
        assertEquals(0, LaserBeamRenderer.beamYaw(0, 0));
        assertEquals(-90, LaserBeamRenderer.beamYaw(0, 1));
        assertEquals(90, LaserBeamRenderer.beamPitch(0, 1, 0));
        assertEquals(-90, LaserBeamRenderer.beamPitch(0, -1, 0));
        Vector3 up = new Vector3(0, 1, 0);
        assertEquals(0, LaserBeamRenderer.cameraRoll(up, new Vector3(0, 10, 0), 1));
        assertEquals(-90, LaserBeamRenderer.cameraRoll(up, new Vector3(5, 0, 0), 1));
        assertEquals(90, LaserBeamRenderer.cameraRoll(up, new Vector3(-5, 0, 0), 1));
    }
}
