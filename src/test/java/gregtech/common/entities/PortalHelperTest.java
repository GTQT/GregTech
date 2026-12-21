package gregtech.common.entities;

import net.minecraft.nbt.NBTTagCompound;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortalHelperTest {

    @Test
    void lifecycleDespawnOpeningClosingAndSoundCuesMatchExactTicks() {
        assertEquals(200, PortalHelper.DEFAULT_LIFETIME_TICKS);
        assertTrue(PortalHelper.shouldDespawn(-1));
        assertTrue(PortalHelper.shouldDespawn(0));
        assertFalse(PortalHelper.shouldDespawn(1));
        assertEquals(199, PortalHelper.nextTimeToDespawn(200));

        assertEquals(PortalHelper.SOUND_OPENING, PortalHelper.resolveSoundCue(200));
        assertEquals(PortalHelper.SOUND_NONE, PortalHelper.resolveSoundCue(199));
        assertEquals(PortalHelper.SOUND_CLOSING, PortalHelper.resolveSoundCue(10));
        assertEquals(PortalHelper.SOUND_NONE, PortalHelper.resolveSoundCue(9));

        assertTrue(PortalHelper.isOpening(200));
        assertTrue(PortalHelper.isOpening(190));
        assertFalse(PortalHelper.isOpening(189));
        assertTrue(PortalHelper.isClosing(10));
        assertTrue(PortalHelper.isClosing(0));
        assertFalse(PortalHelper.isClosing(11));
    }

    @Test
    void renderPassEntityFilterAndTeleportDestinationComputeExactValues() {
        assertEquals(15728880, PortalHelper.FULL_BRIGHTNESS);
        assertFalse(PortalHelper.shouldRenderInPass(0));
        assertTrue(PortalHelper.shouldRenderInPass(1));
        assertFalse(PortalHelper.shouldRenderInPass(2));

        assertTrue(PortalHelper.shouldTeleportEntity(false));
        assertFalse(PortalHelper.shouldTeleportEntity(true));
        assertEquals(10.75D, PortalHelper.computeTeleportDestCoord(10.0D, 0.75D), 1e-9);
        assertEquals(-4.5D, PortalHelper.computeTeleportDestCoord(-4.0D, -0.5D), 1e-9);
    }

    @Test
    void portalTargetNbtRoundTripPreservesCoordinatesAndDimension() {
        NBTTagCompound tag = new NBTTagCompound();
        PortalHelper.writeTargetToNbt(tag, -1, 123.5D, 64.25D, -456.75D);

        assertEquals(-1, PortalHelper.readTargetDim(tag));
        assertEquals(123.5D, PortalHelper.readTargetX(tag), 1e-9);
        assertEquals(64.25D, PortalHelper.readTargetY(tag), 1e-9);
        assertEquals(-456.75D, PortalHelper.readTargetZ(tag), 1e-9);

        NBTTagCompound empty = new NBTTagCompound();
        assertEquals(0, PortalHelper.readTargetDim(empty));
        assertEquals(0.0D, PortalHelper.readTargetX(empty), 1e-9);
    }

    @Property
    void openingAndClosingWindowsAreMutuallyExclusiveAcrossValidLifetime(
            @ForAll @IntRange(min = 0, max = 200) int ticksRemaining) {
        assertFalse(PortalHelper.isOpening(ticksRemaining) && PortalHelper.isClosing(ticksRemaining));
        assertEquals(ticksRemaining - 1, PortalHelper.nextTimeToDespawn(ticksRemaining));
    }
}
