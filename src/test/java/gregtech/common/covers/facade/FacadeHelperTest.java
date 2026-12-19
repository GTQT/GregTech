package gregtech.common.covers.facade;

import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumBlockRenderType;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class FacadeHelperTest {

    @Test
    void stoneIsValidFacadeAndLookupReturnsDefaultState() {
        ItemStack stone = new ItemStack(Blocks.STONE);

        assertTrue(FacadeHelper.isValidFacade(stone));
        assertEquals(Blocks.STONE.getDefaultState(), FacadeHelper.lookupBlockForItem(stone));
        assertNotNull(new FacadeHelper());
    }

    @Test
    void nonBlockEmptyAndChestStacksAreInvalidAndLookupFallsBackToStone() {
        ItemStack stick = new ItemStack(Items.STICK);
        ItemStack chest = new ItemStack(Blocks.CHEST);

        assertFalse(FacadeHelper.isValidFacade(ItemStack.EMPTY));
        assertFalse(FacadeHelper.isValidFacade(stick));
        assertFalse(FacadeHelper.isValidFacade(chest));
        assertFalse(FacadeHelper.isValidFacade(new ItemStack(Blocks.TORCH)));
        assertEquals(Blocks.STONE.getDefaultState(), FacadeHelper.lookupBlockForItem(stick));
        assertEquals(Blocks.STONE.getDefaultState(), FacadeHelper.lookupBlockForItem(ItemStack.EMPTY));
    }

    @Test
    void blockWithNonModelRenderOrThrowingMetaIsRejected() {
        Block invisibleBlock = new Block(Material.ROCK) {
            @Override
            public EnumBlockRenderType getRenderType(IBlockState state) {
                return EnumBlockRenderType.INVISIBLE;
            }
        };
        Block throwingBlock = new Block(Material.ROCK) {
            @Override
            public IBlockState getStateFromMeta(int meta) {
                throw new IllegalArgumentException("bad meta");
            }
        };
        ItemStack invisible = new ItemStack(new ItemBlock(invisibleBlock));
        ItemStack throwing = new ItemStack(new ItemBlock(throwingBlock));

        assertFalse(FacadeHelper.isValidFacade(invisible));
        assertFalse(FacadeHelper.isValidFacade(throwing));
        assertEquals(Blocks.STONE.getDefaultState(), FacadeHelper.lookupBlockForItem(throwing));
    }

    @Test
    void blockWithStateLevelTileEntityIsRejected() {
        Block teBlock = new Block(Material.ROCK) {
            @Override
            public boolean hasTileEntity(IBlockState state) {
                return true;
            }
        };
        ItemStack teStack = new ItemStack(new ItemBlock(teBlock));

        assertFalse(FacadeHelper.isValidFacade(teStack));
    }

    @Test
    void getValidFacadeItemsCachesResultAndContainsStone() {
        assertFalse(FacadeHelper.getValidFacadeItems().isEmpty());
        assertTrue(FacadeHelper.getValidFacadeItems().stream()
                .anyMatch(s -> s.getItem() == new ItemStack(Blocks.STONE).getItem()));
        assertEquals(FacadeHelper.getValidFacadeItems(), FacadeHelper.getValidFacadeItems());
    }
}
