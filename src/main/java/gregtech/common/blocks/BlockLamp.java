package gregtech.common.blocks;

import gregtech.api.GTValues;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.client.model.lamp.LampBakedModel;
import gregtech.client.model.lamp.LampModelType;
import gregtech.client.utils.BloomEffectUtil;
import gregtech.common.creativetab.GTCreativeTabs;

import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class BlockLamp extends Block {

    public static final PropertyBool BLOOM = PropertyBool.create("bloom");
    public static final PropertyBool LIGHT = PropertyBool.create("light");
    public static final PropertyBool INVERTED = PropertyBool.create("inverted");
    public static final PropertyBool POWERED = PropertyBool.create("powered");

    public static final int BLOOM_FLAG = BlockLampHelper.BLOOM_FLAG;
    public static final int LIGHT_FLAG = BlockLampHelper.LIGHT_FLAG;
    public static final int INVERTED_FLAG = BlockLampHelper.INVERTED_FLAG;
    public static final int POWERED_FLAG = BlockLampHelper.POWERED_FLAG;

    public static final int ITEM_FLAGS = BlockLampHelper.ITEM_FLAGS; // ignore powered state

    public final EnumDyeColor color;

    public BlockLamp(EnumDyeColor color) {
        super(Material.REDSTONE_LIGHT, MapColor.getBlockColor(color));
        this.color = color;
        setHardness(0.3f);
        setResistance(8.0f);
        setSoundType(SoundType.GLASS);
        setDefaultState(getBlockState().getBaseState()
                .withProperty(BLOOM, true)
                .withProperty(LIGHT, true)
                .withProperty(INVERTED, false)
                .withProperty(POWERED, false));
        setCreativeTab(GTCreativeTabs.TAB_GREGTECH_DECORATIONS);
    }

    public boolean isLightEnabled(ItemStack stack) {
        return BlockLampHelper.isLightEnabled(stack.getMetadata());
    }

    public boolean isBloomEnabled(ItemStack stack) {
        return BlockLampHelper.isBloomEnabled(stack.getMetadata());
    }

    public boolean isInverted(IBlockState state) {
        return state.getValue(INVERTED);
    }

    public boolean isLightEnabled(IBlockState state) {
        return state.getValue(LIGHT);
    }

    public boolean isBloomEnabled(IBlockState state) {
        return state.getValue(BLOOM);
    }

    public int getItemMetadataStates() {
        return BlockLampHelper.ITEM_METADATA_STATES;
    }

    @NotNull
    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, INVERTED, BLOOM, LIGHT, POWERED);
    }

    @Override
    public int damageDropped(@NotNull IBlockState state) {
        return BlockLampHelper.damageDropped(getMetaFromState(state));
    }

    @NotNull
    @Override
    @SuppressWarnings("deprecation")
    public IBlockState getStateFromMeta(int meta) {
        return getDefaultState()
                .withProperty(BLOOM, BlockLampHelper.isBloomEnabled(meta))
                .withProperty(LIGHT, BlockLampHelper.isLightEnabled(meta))
                .withProperty(INVERTED, BlockLampHelper.isInverted(meta))
                .withProperty(POWERED, BlockLampHelper.isPowered(meta));
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return BlockLampHelper.encodeMeta(state.getValue(BLOOM), state.getValue(LIGHT),
                state.getValue(INVERTED), state.getValue(POWERED));
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getLightValue(IBlockState state) {
        return BlockLampHelper.getLightValue(state.getValue(LIGHT), state.getValue(INVERTED),
                state.getValue(POWERED));
    }

    @Override
    public void onBlockAdded(World world, @NotNull BlockPos pos, @NotNull IBlockState state) {
        if (!world.isRemote) {
            int action = BlockLampHelper.resolveBlockAddedAction(state.getValue(POWERED), world.isBlockPowered(pos));
            if (action == BlockLampHelper.ACTION_SET_POWERED || action == BlockLampHelper.ACTION_SET_UNPOWERED) {
                world.setBlockState(pos, state.withProperty(POWERED, action == BlockLampHelper.ACTION_SET_POWERED),
                        BlockLampHelper.getSetBlockStateFlags(state.getValue(LIGHT)));
            }
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void neighborChanged(@NotNull IBlockState state, World world, @NotNull BlockPos pos, @NotNull Block block,
                                @NotNull BlockPos fromPos) {
        if (!world.isRemote) {
            int action = BlockLampHelper.resolveNeighborChangedAction(state.getValue(POWERED),
                    world.isBlockPowered(pos));
            if (action == BlockLampHelper.ACTION_SCHEDULE_UNPOWER) {
                world.scheduleUpdate(pos, this, BlockLampHelper.UNPOWER_DELAY_TICKS);
            } else if (action == BlockLampHelper.ACTION_SET_POWERED) {
                world.setBlockState(pos, state.withProperty(POWERED, true),
                        BlockLampHelper.getSetBlockStateFlags(state.getValue(LIGHT)));
            }
        }
    }

    @Override
    public void updateTick(World world, @NotNull BlockPos pos, @NotNull IBlockState state, @NotNull Random rand) {
        if (!world.isRemote && state.getValue(POWERED) &&
                BlockLampHelper.resolveUpdateTickAction(true, world.isBlockPowered(pos)) ==
                        BlockLampHelper.ACTION_SET_UNPOWERED) {
            world.setBlockState(pos, state.withProperty(POWERED, false),
                    BlockLampHelper.getSetBlockStateFlags(state.getValue(LIGHT)));
        }
    }

    @Override
    public void getSubBlocks(@NotNull CreativeTabs tab, @NotNull NonNullList<ItemStack> list) {
        for (int meta = 0; meta < getItemMetadataStates(); meta++) {
            list.add(new ItemStack(this, 1, meta));
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(@NotNull ItemStack stack, @Nullable World player, @NotNull List<String> tooltip,
                               @NotNull ITooltipFlag advanced) {
        IBlockState state = getStateFromMeta(stack.getMetadata());
        BlockLampHelper.appendTooltipKeys(state.getValue(INVERTED), state.getValue(BLOOM), state.getValue(LIGHT),
                key -> tooltip.add(I18n.format(key)));
    }

    @Override
    public boolean canRenderInLayer(@NotNull IBlockState state, @NotNull BlockRenderLayer layer) {
        if (layer == BlockRenderLayer.SOLID) return true;
        return layer == BloomEffectUtil.getEffectiveBloomLayer(
                BlockLampHelper.isBloomRenderActive(state.getValue(BLOOM), state.getValue(INVERTED),
                        state.getValue(POWERED)));
    }

    @SideOnly(Side.CLIENT)
    public void onModelRegister() {
        Map<IBlockState, ModelResourceLocation> models = new HashMap<>();
        for (IBlockState state : getBlockState().getValidStates()) {
            LampBakedModel.Entry entry = LampBakedModel.register(color, getModelType(), state.getValue(BLOOM),
                    isLightActive(state));
            models.put(state, entry.getBlockModelId());
            if (state.getValue(POWERED)) continue;
            Item item = Item.getItemFromBlock(this);
            ModelLoader.setCustomModelResourceLocation(item, getMetaFromState(state), entry.getItemModelId());
            ModelLoader.registerItemVariants(item, entry.getOriginalModelLocation());
        }
        ModelLoader.setCustomStateMapper(this, b -> models);
    }

    @NotNull
    @SideOnly(Side.CLIENT)
    protected LampModelType getModelType() {
        return LampModelType.LAMP;
    }

    public void registerOreDict() {
        OreDictUnifier.registerOre(new ItemStack(this, 1, GTValues.W), OrePrefix.lampGt,
                MarkerMaterials.Color.COLORS.get(color));
    }

    public static boolean isLightActive(IBlockState state) {
        return BlockLampHelper.isLightActive(state.getValue(INVERTED), state.getValue(POWERED));
    }
}
