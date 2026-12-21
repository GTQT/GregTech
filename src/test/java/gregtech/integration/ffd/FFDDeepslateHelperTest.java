package gregtech.integration.ffd;

import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FFDDeepslateHelperTest {

    private static IModuleManager prevModules;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void resolveBlockPrefersProviderStateThenRegisteredFallback() {
        IBlockState obsidian = Blocks.OBSIDIAN.getDefaultState();
        Block stone = Blocks.STONE;

        assertSame(Blocks.OBSIDIAN, FFDDeepslateHelper.resolveBlock(obsidian, true, stone));
        assertSame(stone, FFDDeepslateHelper.resolveBlock(null, true, stone));
        assertNull(FFDDeepslateHelper.resolveBlock(null, false, stone));
        assertNull(FFDDeepslateHelper.resolveBlock(null, true, null));
    }

    @Test
    void resolveStateAndDeepslateStateFallbackProperly() {
        IBlockState iron = Blocks.IRON_BLOCK.getDefaultState();
        IBlockState stone = Blocks.STONE.getDefaultState();

        assertSame(iron, FFDDeepslateHelper.resolveState(iron, false, stone));
        assertSame(stone, FFDDeepslateHelper.resolveState(null, true, stone));
        assertNull(FFDDeepslateHelper.resolveState(null, false, stone));
        assertSame(stone, FFDDeepslateHelper.resolveDeepslateState(null, stone));
        assertEquals(iron, FFDDeepslateHelper.resolveDeepslateState(Blocks.IRON_BLOCK, stone));
    }

    @Test
    void blockAndStateMatchersHandleNullsAndMismatches() {
        IBlockState stone = Blocks.STONE.getDefaultState();
        IBlockState dirt = Blocks.DIRT.getDefaultState();

        assertTrue(FFDDeepslateHelper.matchesBlock(stone, Blocks.STONE));
        assertFalse(FFDDeepslateHelper.matchesBlock(dirt, Blocks.STONE));
        assertFalse(FFDDeepslateHelper.matchesBlock(null, Blocks.STONE));
        assertFalse(FFDDeepslateHelper.matchesBlock(stone, null));

        assertTrue(FFDDeepslateHelper.matchesStateBlock(stone, stone));
        assertFalse(FFDDeepslateHelper.matchesStateBlock(dirt, stone));
        assertFalse(FFDDeepslateHelper.matchesStateBlock(null, stone));
        assertFalse(FFDDeepslateHelper.matchesStateBlock(stone, null));
    }
}
