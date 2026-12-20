package gregtech.api.unification.ore;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

import com.google.common.base.Predicate;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StoneTypeResolverAndCacheTest {

    private static class CustomReplaceableBlock extends Block {
        CustomReplaceableBlock() {
            super(Material.ROCK);
        }

        @Override
        public boolean isReplaceableOreGen(IBlockState state, IBlockAccess world, BlockPos pos,
                                             Predicate<IBlockState> target) {
            return target.apply(state);
        }
    }

    @Test
    void claimNextFreeIdSkipsRegisteredAndClaimedAndThrowsWhenFull() {
        Set<Integer> claimed = new HashSet<>(Arrays.asList(0, 2));
        assertEquals(1, StoneTypeResolver.claimNextFreeId(4, id -> id == 3, claimed));
        assertTrue(claimed.contains(1));
        assertThrows(IllegalStateException.class, () -> StoneTypeResolver.claimNextFreeId(4, id -> id == 3, claimed));
        assertTrue(StoneTypeResolver.shouldDropAsItem(true, false));
        assertTrue(StoneTypeResolver.shouldDropAsItem(false, true));
        assertFalse(StoneTypeResolver.shouldDropAsItem(false, false));
    }

    @Test
    void resolveStoneTypeUsesCachedLookupForStateOnlyBlocks() {
        AtomicBoolean probed = new AtomicBoolean();
        String result = StoneTypeResolver.resolveStoneType(true,
                () -> "cached",
                () -> {
                    probed.set(true);
                    return true;
                },
                () -> false, () -> {},
                Collections.singletonList("other"),
                s -> true, s -> true);
        assertEquals("cached", result);
        assertFalse(probed.get());
    }

    @Test
    void resolveStoneTypeHandlesWorldAwareLazyMissAndResetsDummyFlagOnThrow() {
        AtomicBoolean ran = new AtomicBoolean(true);
        assertEquals("b", StoneTypeResolver.resolveStoneType(false, () -> null,
                () -> { ran.set(true); return true; }, ran::get, () -> ran.set(false),
                Arrays.asList("a", "b"), "b"::equals, "a"::equals));
        assertFalse(ran.get());
        assertNull(StoneTypeResolver.resolveStoneType(false, () -> null,
                () -> { ran.set(true); return true; }, ran::get, () -> ran.set(false),
                Collections.singletonList("a"), s -> false, s -> true));
        assertNull(StoneTypeResolver.resolveStoneType(false, () -> null,
                () -> true, () -> false, () -> {},
                Collections.singletonList("a"), s -> true, s -> false));
        AtomicBoolean stale = new AtomicBoolean(true);
        assertEquals("a", StoneTypeResolver.resolveStoneType(false, () -> null,
                () -> true, stale::get, () -> stale.set(false),
                Arrays.asList("a", "b"), "b"::equals, "a"::equals));
        assertFalse(stale.get());
        assertNull(StoneTypeResolver.resolveStoneType(false, () -> null,
                () -> false, () -> false, () -> {},
                Collections.singletonList("a"), s -> true, s -> true));
        AtomicBoolean leaked = new AtomicBoolean();
        assertThrows(IllegalStateException.class, () -> StoneTypeResolver.resolveStoneType(false, () -> null,
                () -> { leaked.set(true); throw new IllegalStateException("boom"); },
                leaked::get, () -> leaked.set(false),
                Collections.singletonList("a"), s -> true, s -> true));
        assertFalse(leaked.get());
    }

    @Test
    void stoneTypeCacheDistinguishesVanillaVsOverridingBlocksAndCachesHitsAndMisses() {
        assertTrue(StoneTypeCache.isStateOnly(new Block(Material.ROCK) {}));
        assertFalse(StoneTypeCache.isStateOnly(new CustomReplaceableBlock()));
        IBlockState hitState = Mockito.mock(IBlockState.class);
        IBlockState missState = Mockito.mock(IBlockState.class);
        StoneType expected = Mockito.mock(StoneType.class);
        AtomicInteger calls = new AtomicInteger();
        try {
            assertSame(expected, StoneTypeCache.getOrCompute(hitState, s -> {
                calls.incrementAndGet();
                return expected;
            }));
            assertSame(expected, StoneTypeCache.getOrCompute(hitState, s -> {
                calls.incrementAndGet();
                return null;
            }));
            assertNull(StoneTypeCache.getOrCompute(missState, s -> {
                calls.incrementAndGet();
                return null;
            }));
            assertNull(StoneTypeCache.getOrCompute(missState, s -> expected));
            assertEquals(2, calls.get());
        } finally {
            StoneTypeCache.evict(hitState);
            StoneTypeCache.evict(missState);
        }
    }
}
