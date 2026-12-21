package gregtech.common.blocks;

import gregtech.api.block.ICleanroomFilter;
import gregtech.api.block.IStateHarvestLevel;
import gregtech.api.block.VariantBlock;
import gregtech.api.metatileentity.multiblock.CleanroomType;

import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLiving;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class BlockCleanroomCasing extends VariantBlock<BlockCleanroomCasing.CasingType> implements IStateHarvestLevel {

    public BlockCleanroomCasing() {
        super(Material.IRON);
        setTranslationKey("cleanroom_casing");
        setHardness(2.0f);
        setResistance(8.0f);
        setSoundType(SoundType.METAL);
        setDefaultState(getState(CasingType.PLASCRETE));
    }

    @Override
    public boolean canCreatureSpawn(@NotNull IBlockState state, @NotNull IBlockAccess world, @NotNull BlockPos pos,
                                    @NotNull EntityLiving.SpawnPlacementType type) {
        return false;
    }

    public enum CasingType implements IStringSerializable, ICleanroomFilter {

        PLASCRETE("plascrete", null),
        FILTER_CASING("filter_casing", CleanroomType.CLEANROOM),
        FILTER_CASING_STERILE("filter_casing_sterile", CleanroomType.STERILE_CLEANROOM);

        private final String name;
        private final CleanroomType cleanroomType;

        CasingType(String name, CleanroomType cleanroomType) {
            this.name = name;
            this.cleanroomType = cleanroomType;
        }

        @NotNull
        @Override
        public String getName() {
            return this.name;
        }

        @NotNull
        @Override
        public String toString() {
            return getName();
        }

        @Override
        @Nullable
        public CleanroomType getCleanroomType() {
            return cleanroomType;
        }

        @Override
        public int getTier() {
            return this.ordinal() - 1;
        }
    }

    @Override
    public int getHarvestLevel(@NotNull IBlockState state) {
        return CasingBlockHelper.getCleanroomHarvestLevel(state == getState(CasingType.PLASCRETE));
    }

    @Nullable
    @Override
    public String getHarvestTool(@NotNull IBlockState state) {
        return CasingBlockHelper.getCleanroomHarvestTool(state == getState(CasingType.PLASCRETE));
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(@NotNull ItemStack stack, @Nullable World player, @NotNull List<String> tooltip,
                               @NotNull ITooltipFlag advanced) {
        super.addInformation(stack, player, tooltip, advanced);
        CasingType type = stack.isItemEqual(getItemVariant(CasingType.FILTER_CASING)) ? CasingType.FILTER_CASING :
                stack.isItemEqual(getItemVariant(CasingType.FILTER_CASING_STERILE)) ? CasingType.FILTER_CASING_STERILE :
                        CasingType.PLASCRETE;
        String filterTooltip = CasingBlockHelper.getCleanroomFilterTooltipKey(type);
        if (filterTooltip != null) {
            tooltip.add(I18n.format(filterTooltip));
        }
    }
}
