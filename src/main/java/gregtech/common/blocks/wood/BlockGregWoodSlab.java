package gregtech.common.blocks.wood;

import gregtech.api.items.toolitem.ToolClasses;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.creativetab.GTCreativeTabs;

import net.minecraft.block.BlockSlab;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

import org.jetbrains.annotations.NotNull;

import java.util.Random;

public abstract class BlockGregWoodSlab extends BlockSlab {

    private static final PropertyEnum<BlockGregPlanks.BlockType> VARIANT = PropertyEnum.create("variant",
            BlockGregPlanks.BlockType.class);

    public BlockGregWoodSlab() {
        super(Material.WOOD);
        setTranslationKey("wood_slab");
        setHardness(2.0F);
        setResistance(5.0F);
        setSoundType(SoundType.WOOD);
        setHarvestLevel(ToolClasses.AXE, 0);
        setCreativeTab(GTCreativeTabs.TAB_GREGTECH_DECORATIONS);
        this.useNeighborBrightness = true;
    }

    @NotNull
    @Override
    public IProperty<BlockGregPlanks.BlockType> getVariantProperty() {
        return VARIANT;
    }

    @Override
    public int damageDropped(IBlockState state) {
        return state.getValue(VARIANT).ordinal();
    }

    @NotNull
    @Override
    public Item getItemDropped(@NotNull IBlockState state, @NotNull Random rand, int fortune) {
        return Item.getItemFromBlock(MetaBlocks.WOOD_SLAB);
    }

    @NotNull
    @Override
    public String getTranslationKey(int meta) {
        return WoodBlockHelper.slabTranslationKey(super.getTranslationKey(), meta);
    }

    @NotNull
    @Override
    public BlockGregPlanks.BlockType getTypeForItem(ItemStack stack) {
        return WoodBlockHelper.slabBlockTypeFromMeta(stack.getMetadata());
    }

    @Override
    public void getSubBlocks(@NotNull CreativeTabs tab, @NotNull NonNullList<ItemStack> items) {
        for (BlockGregPlanks.BlockType type : BlockGregPlanks.BlockType.values()) {
            items.add(new ItemStack(this, 1, type.ordinal()));
        }
    }

    public static class Half extends BlockGregWoodSlab {

        public Half() {
            this.setDefaultState(this.blockState.getBaseState()
                    .withProperty(HALF, EnumBlockHalf.BOTTOM)
                    .withProperty(VARIANT, BlockGregPlanks.BlockType.RUBBER_PLANK));
        }

        @Override
        public boolean isDouble() {
            return false;
        }

        @NotNull
        @SuppressWarnings("deprecation")
        @Override
        public IBlockState getStateFromMeta(int meta) {
            return this.getDefaultState()
                    .withProperty(VARIANT, WoodBlockHelper.slabBlockTypeFromMeta(meta))
                    .withProperty(HALF, WoodBlockHelper.slabHalfFromMeta(meta));
        }

        @Override
        public int getMetaFromState(IBlockState state) {
            return WoodBlockHelper.encodeHalfSlabMeta(state.getValue(VARIANT), state.getValue(HALF));
        }

        @NotNull
        @Override
        protected BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, HALF, VARIANT);
        }

        @Override
        public boolean doesSideBlockChestOpening(@NotNull IBlockState blockState, @NotNull IBlockAccess world,
                                                 @NotNull BlockPos pos, @NotNull EnumFacing side) {
            return false;
        }
    }

    public static class Double extends BlockGregWoodSlab {

        public Double() {
            this.setDefaultState(this.blockState.getBaseState()
                    .withProperty(VARIANT, BlockGregPlanks.BlockType.RUBBER_PLANK));
        }

        @Override
        public boolean isDouble() {
            return true;
        }

        @NotNull
        @SuppressWarnings("deprecation")
        @Override
        public IBlockState getStateFromMeta(int meta) {
            return this.getDefaultState().withProperty(VARIANT, WoodBlockHelper.slabBlockTypeFromMeta(meta));
        }

        @Override
        public int getMetaFromState(IBlockState state) {
            return WoodBlockHelper.encodeDoubleSlabMeta(state.getValue(VARIANT));
        }

        @NotNull
        @Override
        protected BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, VARIANT);
        }
    }
}
