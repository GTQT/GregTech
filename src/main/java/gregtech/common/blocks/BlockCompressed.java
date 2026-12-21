package gregtech.common.blocks;

import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.info.MaterialIconType;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.client.model.MaterialStateMapper;
import gregtech.client.model.modelfactories.MaterialBlockModelLoader;
import gregtech.common.ConfigHolder;
import gregtech.common.blocks.properties.PropertyMaterial;
import gregtech.common.creativetab.GTCreativeTabs;

import net.minecraft.block.SoundType;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public abstract class BlockCompressed extends BlockMaterialBase {

    public static BlockCompressed create(Material[] materials) {
        PropertyMaterial property = PropertyMaterial.create("variant", materials);
        return new BlockCompressed() {

            @NotNull
            @Override
            public PropertyMaterial getVariantProperty() {
                return property;
            }
        };
    }

    private BlockCompressed() {
        super(net.minecraft.block.material.Material.IRON);
        setTranslationKey("compressed");
        setHardness(5.0f);
        setResistance(10.0f);
        setCreativeTab(GTCreativeTabs.TAB_GREGTECH_MATERIALS);
    }

    @Override
    @NotNull
    @SuppressWarnings("deprecation")
    public net.minecraft.block.material.Material getMaterial(@NotNull IBlockState state) {
        Material material = getGtMaterial(state);
        int kind = MaterialBlockHelper.classifyCompressedMaterialKind(
                material.hasProperty(PropertyKey.GEM),
                material.hasProperty(PropertyKey.INGOT),
                material.hasProperty(PropertyKey.DUST));
        if (kind == MaterialBlockHelper.COMPRESSED_KIND_METAL) {
            return net.minecraft.block.material.Material.IRON;
        } else if (kind == MaterialBlockHelper.COMPRESSED_KIND_SAND) {
            return net.minecraft.block.material.Material.SAND;
        }
        return net.minecraft.block.material.Material.ROCK;
    }

    @NotNull
    @Override
    public SoundType getSoundType(@NotNull IBlockState state, @NotNull World world, @NotNull BlockPos pos,
                                  @Nullable Entity entity) {
        Material material = getGtMaterial(state);
        int kind = MaterialBlockHelper.classifyCompressedMaterialKind(
                material.hasProperty(PropertyKey.GEM),
                material.hasProperty(PropertyKey.INGOT),
                material.hasProperty(PropertyKey.DUST));
        if (kind == MaterialBlockHelper.COMPRESSED_KIND_METAL) {
            return SoundType.METAL;
        } else if (kind == MaterialBlockHelper.COMPRESSED_KIND_SAND) {
            return SoundType.SAND;
        }
        return SoundType.STONE;
    }

    @Override
    public String getHarvestTool(@NotNull IBlockState state) {
        Material material = getGtMaterial(state);
        return MaterialBlockHelper.resolveCompressedHarvestTool(
                material.isSolid(), material.hasProperty(PropertyKey.DUST));
    }

    @Override
    public int getHarvestLevel(@NotNull IBlockState state) {
        Material material = getGtMaterial(state);
        boolean hasDust = material.hasProperty(PropertyKey.DUST);
        return MaterialBlockHelper.resolveCompressedHarvestLevel(
                hasDust, hasDust ? material.getBlockHarvestLevel() : 0);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(@NotNull ItemStack stack, @Nullable World worldIn, @NotNull List<String> tooltip,
                               @NotNull ITooltipFlag flagIn) {
        if (ConfigHolder.misc.debug) {
            tooltip.add(MaterialBlockHelper.formatDebugMetaItemId("block", getGtMaterial(stack).toCamelCaseString()));
        }
    }

    @SideOnly(Side.CLIENT)
    public void onModelRegister() {
        ModelLoader.setCustomStateMapper(this, new MaterialStateMapper(
                MaterialIconType.block, s -> getGtMaterial(s).getMaterialIconSet()));
        for (IBlockState state : this.getBlockState().getValidStates()) {
            ModelLoader.setCustomModelResourceLocation(Item.getItemFromBlock(this), this.getMetaFromState(state),
                    MaterialBlockModelLoader.registerItemModel(
                            MaterialIconType.block,
                            getGtMaterial(state).getMaterialIconSet()));
        }
    }
}
