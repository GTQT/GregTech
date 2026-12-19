package gregtech.common.items.behaviors.multiblock.mover;

import gregtech.common.items.behaviors.multiblock.mover.MoverSessionManager.MoverFailure;
import gregtech.common.items.behaviors.multiblock.mover.MoverTransform.RotationStep;

import net.minecraft.block.Block;
import net.minecraft.block.BlockFurnace;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Rotation;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MoverTransformStateRotationTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void rotateAndVerifyState_handlesNoneWoolAndFurnaceFacing() throws MoverFailure {
        IBlockState wool = Blocks.WOOL.getDefaultState();
        IBlockState furnace = Blocks.FURNACE.getDefaultState().withProperty(BlockFurnace.FACING, EnumFacing.NORTH);

        assertSame(wool, MoverTransform.rotateAndVerifyState(wool, RotationStep.NONE));
        assertEquals(wool, MoverTransform.rotateAndVerifyState(wool, RotationStep.CLOCKWISE_90));
        assertEquals(EnumFacing.EAST,
                MoverTransform.rotateAndVerifyState(furnace, RotationStep.CLOCKWISE_90).getValue(BlockFurnace.FACING));
        assertEquals(EnumFacing.SOUTH,
                MoverTransform.rotateAndVerifyState(furnace, RotationStep.CLOCKWISE_180).getValue(BlockFurnace.FACING));
        assertEquals(EnumFacing.WEST,
                MoverTransform.rotateAndVerifyState(furnace, RotationStep.COUNTERCLOCKWISE_90)
                        .getValue(BlockFurnace.FACING));
    }

    @Test
    void rotateAndVerifyState_rejectsNullDifferentWrongFacingAndBrokenInverse() {
        Block returnsNull = new TestRotBlock((s, r) -> null);
        Block returnsOther = new TestRotBlock((s, r) -> Blocks.STONE.getDefaultState());
        Block wrongFacing = new TestRotBlock((s, r) -> s.withProperty(BlockHorizontal.FACING, EnumFacing.WEST));
        Block badInverse = new TestRotBlock((s, r) -> s.withProperty(BlockHorizontal.FACING,
                r == Rotation.CLOCKWISE_90 ? EnumFacing.EAST : EnumFacing.SOUTH));

        for (Block invalid : Arrays.asList(returnsNull, returnsOther, wrongFacing, badInverse)) {
            MoverFailure fail = assertThrows(MoverFailure.class,
                    () -> MoverTransform.rotateAndVerifyState(invalid.getDefaultState(), RotationStep.CLOCKWISE_90));
            assertEquals("gregtech.multiblock_mover.error.rotation_unsafe_state", fail.getTranslationKey());
        }
    }

    private static final class TestRotBlock extends Block {
        private final BiFunction<IBlockState, Rotation, IBlockState> rotator;

        TestRotBlock(BiFunction<IBlockState, Rotation, IBlockState> rotator) {
            super(Material.ROCK);
            this.rotator = rotator;
            setDefaultState(this.blockState.getBaseState().withProperty(BlockHorizontal.FACING, EnumFacing.NORTH));
        }

        @Override
        protected BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, BlockHorizontal.FACING);
        }

        @Override
        public IBlockState withRotation(IBlockState state, Rotation rot) {
            return rotator.apply(state, rot);
        }
    }
}
