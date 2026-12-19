package gregtech.api.metatileentity;

import gregtech.api.capability.IAccelerateMultiblock;
import gregtech.api.capability.IOverclockMultiblock;
import gregtech.api.capability.IParallelMultiblock;
import gregtech.api.capability.IThreadMultiblock;
import gregtech.api.capability.impl.GCYMMultiblockRecipeLogic;
import gregtech.api.metatileentity.multiblock.MultiMapMultiblockController;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.util.tooltips.AccelerateMultiblockInformation;
import gregtech.api.util.tooltips.OverclockMultiblockInformation;
import gregtech.api.util.tooltips.ParallelMultiblockInformation;
import gregtech.api.util.tooltips.ThreadMultiblockInformation;
import gregtech.api.util.tooltips.TiredMultiblockInformation;
import gregtech.api.util.tooltips.TooltipBuilder;
import gregtech.common.ConfigHolder;

import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public abstract class GCYMRecipeMapMultiblockController extends MultiMapMultiblockController
        implements IParallelMultiblock, IOverclockMultiblock, IAccelerateMultiblock, IThreadMultiblock {

    public GCYMRecipeMapMultiblockController(ResourceLocation metaTileEntityId, RecipeMap<?> recipeMap) {
        this(metaTileEntityId, new RecipeMap<?>[] { recipeMap });
    }

    public GCYMRecipeMapMultiblockController(ResourceLocation metaTileEntityId, RecipeMap<?>[] recipeMaps) {
        super(metaTileEntityId, recipeMaps);
        this.recipeMapWorkable = new GCYMMultiblockRecipeLogic(this);
    }

    @Override
    public boolean canBeDistinct() {
        return true;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World player, @NotNull List<String> tooltip,
                               boolean advanced) {
        super.addInformation(stack, player, tooltip, advanced);
        TooltipBuilder.create()
                .addIf(isParallel(), new ParallelMultiblockInformation())
                .addIf(isThread(), new ThreadMultiblockInformation())
                .addIf(isOverclock(), new OverclockMultiblockInformation())
                .addIf(isAccelerate(), new AccelerateMultiblockInformation())
                .addIf(ConfigHolder.globalMultiblocks.enableTieredCasings && isTiered(),
                        new TiredMultiblockInformation())
                .build(this, tooltip);
    }

    @Override
    public boolean isParallel() {
        return true;
    }

    @Override
    public int getParallel() {
        return this.getAbilities(MultiblockAbility.PARALLEL_HATCH).isEmpty() ? 1 :
                this.getAbilities(MultiblockAbility.PARALLEL_HATCH).get(0).getCurrentParallel();
    }

    /**
     * The cross-parallel hatch shares {@link MultiblockAbility#PARALLEL_HATCH} with the ordinary one, so the mode
     * comes from whichever of the two is fitted rather than from the machine.
     */
    @Override
    public boolean isCrossParallel() {
        return !this.getAbilities(MultiblockAbility.PARALLEL_HATCH).isEmpty() &&
                this.getAbilities(MultiblockAbility.PARALLEL_HATCH).get(0).isCrossParallel();
    }

    @Override
    public void setParallel(int thread) {
        if (!this.getAbilities(MultiblockAbility.PARALLEL_HATCH).isEmpty()) {
            this.getAbilities(MultiblockAbility.PARALLEL_HATCH).get(0).setCurrentParallel(thread);
        }
    }

    @Override
    public int getMaxParallel() {
        return this.getAbilities(MultiblockAbility.PARALLEL_HATCH).isEmpty() ? 1 :
                this.getAbilities(MultiblockAbility.PARALLEL_HATCH).get(0).getMaxParallel();
    }

    @Override
    public boolean isThread() {
        return true;
    }

    @Override
    public int getThread() {
        return this.getAbilities(MultiblockAbility.THREAD_HATCH).isEmpty() ? 1 :
                this.getAbilities(MultiblockAbility.THREAD_HATCH).get(0).getCurrentThread();
    }

    @Override
    public void setThread(int thread) {
        if (!this.getAbilities(MultiblockAbility.THREAD_HATCH).isEmpty()) {
            this.getAbilities(MultiblockAbility.THREAD_HATCH).get(0).setCurrentThread(thread);
        }
    }

    @Override
    public int getMaxThread() {
        return this.getAbilities(MultiblockAbility.THREAD_HATCH).isEmpty() ? 1 :
                this.getAbilities(MultiblockAbility.THREAD_HATCH).get(0).getMaxThread();
    }

    @Override
    public boolean isOverclock() {
        return true;
    }

    @Override
    public int getOverclockDurationDivisor() {
        return this.getAbilities(MultiblockAbility.OVERCLOCK_HATCH).isEmpty() ? 0 :
                this.getAbilities(MultiblockAbility.OVERCLOCK_HATCH).get(0).getCurrentDivisor();
    }

    @Override
    public boolean isAccelerate() {
        return true;
    }

    @Override
    public float getAccelerateMultiplier(int recipeTier) {
        if (this.getAbilities(MultiblockAbility.ACCELERATE_HATCH).isEmpty()) {
            return 1.0f;
        }
        return this.getAbilities(MultiblockAbility.ACCELERATE_HATCH).get(0).getEffectiveMultiplier(recipeTier);
    }

    public boolean isTiered() {
        return ConfigHolder.globalMultiblocks.enableTieredCasings;
    }

}
