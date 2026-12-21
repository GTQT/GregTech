package gregtech.core.sound.internal;

import gregtech.api.GTValues;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.FloatRange;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class SoundManagerHelperTest {

    @Test
    void resolveSoundDomainAndBlockCenterCoordinateUseExpectedDefaults() {
        assertEquals(GTValues.MODID, SoundManagerHelper.resolveSoundDomain(null));
        assertEquals(GTValues.MODID, SoundManagerHelper.resolveSoundDomain(""));
        assertEquals("gtqtcore", SoundManagerHelper.resolveSoundDomain("gtqtcore"));
        assertEquals("pollution", SoundManagerHelper.resolveSoundDomain("pollution"));
        assertEquals(1.0F, SoundManagerHelper.DEFAULT_TILE_SOUND_PITCH, 1e-6F);
        assertEquals(0.05F, SoundManagerHelper.PITCH_RESTART_TOLERANCE, 1e-6F);
        assertEquals(0.5F, SoundManagerHelper.blockCenterCoordinate(0), 1e-6F);
        assertEquals(10.5F, SoundManagerHelper.blockCenterCoordinate(10), 1e-6F);
        assertEquals(-4.5F, SoundManagerHelper.blockCenterCoordinate(-5), 1e-6F);
    }

    @Test
    void resolveTileSoundActionHandlesMissingStoppedAndNonPositionedSounds() {
        assertEquals(SoundManagerHelper.TILE_SOUND_ACTION_START,
                SoundManagerHelper.resolveTileSoundAction(false, false, false, 1.0F, 1.0F));
        assertEquals(SoundManagerHelper.TILE_SOUND_ACTION_START,
                SoundManagerHelper.resolveTileSoundAction(false, true, true, 1.0F, 2.0F));
        assertEquals(SoundManagerHelper.TILE_SOUND_ACTION_START,
                SoundManagerHelper.resolveTileSoundAction(true, false, true, 1.0F, 2.0F));
        assertEquals(SoundManagerHelper.TILE_SOUND_ACTION_KEEP,
                SoundManagerHelper.resolveTileSoundAction(true, true, false, 1.0F, 2.0F));
    }

    @Test
    void resolveTileSoundActionEnforcesExactPitchRestartTolerance() {
        assertEquals(SoundManagerHelper.TILE_SOUND_ACTION_KEEP,
                SoundManagerHelper.resolveTileSoundAction(true, true, true, 0.0F, 0.05F));
        assertEquals(SoundManagerHelper.TILE_SOUND_ACTION_KEEP,
                SoundManagerHelper.resolveTileSoundAction(true, true, true, 0.05F, 0.0F));
        assertEquals(SoundManagerHelper.TILE_SOUND_ACTION_RESTART,
                SoundManagerHelper.resolveTileSoundAction(true, true, true, 0.0F, 0.0501F));
        assertEquals(SoundManagerHelper.TILE_SOUND_ACTION_RESTART,
                SoundManagerHelper.resolveTileSoundAction(true, true, true, 0.0501F, 0.0F));
        assertEquals(SoundManagerHelper.TILE_SOUND_ACTION_KEEP,
                SoundManagerHelper.resolveTileSoundAction(true, true, true, 1.0F, Float.NaN));
    }

    @Test
    void putAndRemoveTrackedSoundIsolatesMutableBlockPosKeys() {
        Map<BlockPos, String> soundMap = new HashMap<>();
        BlockPos immutable = new BlockPos(3, 64, -2);
        assertSame(immutable, SoundManagerHelper.toImmutableKey(immutable));

        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos(3, 64, -2);
        BlockPos key = SoundManagerHelper.toImmutableKey(mutable);
        assertNotSame(mutable, key);
        assertEquals(immutable, key);

        assertNull(SoundManagerHelper.putTrackedSound(soundMap, mutable, "motor"));
        mutable.setPos(99, 10, 99);
        assertEquals("motor", SoundManagerHelper.putTrackedSound(soundMap, immutable, "furnace"));
        assertEquals("furnace", SoundManagerHelper.removeTrackedSound(soundMap, immutable));
        assertNull(SoundManagerHelper.removeTrackedSound(soundMap, immutable));
    }

    @Property
    void resolveTileSoundActionMatchesToleranceSymmetrically(
            @ForAll @FloatRange(min = 0.5F, max = 2.0F) float currentPitch,
            @ForAll @FloatRange(min = 0.5F, max = 2.0F) float requestedPitch) {
        int expected = Math.abs(currentPitch - requestedPitch) > SoundManagerHelper.PITCH_RESTART_TOLERANCE ?
                SoundManagerHelper.TILE_SOUND_ACTION_RESTART : SoundManagerHelper.TILE_SOUND_ACTION_KEEP;
        int forward = SoundManagerHelper.resolveTileSoundAction(
                true, true, true, currentPitch, requestedPitch);
        int reverse = SoundManagerHelper.resolveTileSoundAction(
                true, true, true, requestedPitch, currentPitch);
        assertEquals(expected, forward);
        assertEquals(forward, reverse);
    }
}
