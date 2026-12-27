package gregtech.integration.jei.basic;

import gregtech.api.mui.GTGuiTextures;
import gregtech.common.metatileentities.MetaTileEntities;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import mezz.jei.api.IGuiHelper;
import mezz.jei.api.gui.IDrawable;
import mezz.jei.api.gui.IGuiFluidStackGroup;
import mezz.jei.api.gui.IRecipeLayout;
import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.recipe.IRecipeWrapper;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import static gregtech.api.GTValues.MODID;

@SideOnly(Side.CLIENT)
public class CoolantCategory extends BasicRecipeCategory<CoolantInfo, CoolantInfo> {

    public static final String UID = MODID + ".coolant";

    protected final IDrawable slot;
    private final IDrawable icon;
    private final IDrawable arrow;

    public CoolantCategory(IGuiHelper guiHelper) {
        super("coolant", "fission.coolant.name", guiHelper.createBlankDrawable(176, 90), guiHelper);

        this.icon = guiHelper.createDrawableIngredient(MetaTileEntities.FISSION_REACTOR.getStackForm());
        this.slot = guiHelper.drawableBuilder(GTGuiTextures.SLOT.getLocation(), 0, 0, 18, 18)
                .setTextureSize(18, 18).build();
        this.arrow = guiHelper.drawableBuilder(GTGuiTextures.PROGRESS_BAR_ARROW.getLocation(), 0, 20, 20, 20)
                .setTextureSize(20, 40).build();
    }

    @Nullable
    @Override
    public IDrawable getIcon() {
        return this.icon;
    }

    @Override
    public void setRecipe(IRecipeLayout recipeLayout, CoolantInfo recipeWrapper, @NotNull IIngredients ingredients) {
        IGuiFluidStackGroup fluidStackGroup = recipeLayout.getFluidStacks();

        fluidStackGroup.init(0, true, 55, 9);
        fluidStackGroup.set(0, recipeWrapper.coolant);
        fluidStackGroup.init(1, false, 105, 9);
        fluidStackGroup.set(1, recipeWrapper.hotCoolant);
    }

    @Override
    public void drawExtras(@NotNull Minecraft minecraft) {
        slot.draw(minecraft, 54, 8);
        slot.draw(minecraft, 104, 8);
        arrow.draw(minecraft, 77, 6);
    }

    @NotNull
    @Override
    public IRecipeWrapper getRecipeWrapper(@NotNull CoolantInfo recipe) {
        return recipe;
    }
}
