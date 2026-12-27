package gregtech.integration.jei.basic;

import gregtech.api.GTValues;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.recipes.properties.impl.TemperatureProperty;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.integration.jei.JeiCategoryLayoutHelper;
import gregtech.integration.jei.utils.render.DrawableRegistry;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.google.common.collect.ImmutableList;
import mezz.jei.api.IGuiHelper;
import mezz.jei.api.gui.IDrawable;
import mezz.jei.api.gui.IGuiFluidStackGroup;
import mezz.jei.api.gui.IGuiItemStackGroup;
import mezz.jei.api.gui.IRecipeLayout;
import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.ingredients.VanillaTypes;
import mezz.jei.api.recipe.IRecipeWrapper;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

@SideOnly(Side.CLIENT)
public class MaterialTreeCategory extends BasicRecipeCategory<MaterialTree, MaterialTree> {

    public static final String UID = String.format("%s.material_tree", GTValues.MODID);

    protected String materialName;
    protected String materialFormula;
    protected int materialBFTemp;
    protected String materialAvgM;
    protected String materialAvgP;
    protected String materialAvgN;

    protected final IDrawable slot;
    protected final IDrawable icon;

    protected List<Boolean> itemExists = new ArrayList<>();
    protected List<Boolean> fluidExists = new ArrayList<>();
    // XY positions of ingredients
    protected final static ImmutableList<Integer> ITEM_LOCATIONS = ImmutableList.of(
            // corresponds pair-to-one with PREFIXES in MaterialTree.java
            4, 67,      // dustTiny 0
            4, 101,     // dust
            4, 135,     // dustSmall
            29, 55,     // cableGtSingle
            29, 85,     // ingotHot
            29, 117,    // ingot 5
            29, 117,    // gem
            29, 147,    // block
            54, 55,     // wireGtSingle
            54, 85,     // stick
            54, 117,    // nugget 10
            54, 147,    // plate
            79, 55,     // wireFine
            79, 85,     // frameGt
            79, 117,    // round
            79, 147,    // pipeNormalFluid 15
            79, 147,    // pipeNormalItem
            104, 55,    // screw
            104, 85,    // bolt
            104, 117,   // gear
            104, 147,   // plateDouble 20
            129, 55,    // spring
            129, 85,    // stickLong
            129, 117,   // gearSmall
            129, 147,   // plateDense
            154, 55,    // springSmall 25
            154, 78,    // ring
            154, 124,   // lens
            154, 147    // foil
    );
    protected ImmutableList<Integer> FLUID_LOCATIONS = ImmutableList.of(
            154, 101    // fluid
    );

    public MaterialTreeCategory(IGuiHelper guiHelper) {
        super("material_tree",
                "recipemap.materialtree.name",
                guiHelper.createBlankDrawable(176, 166),
                guiHelper);

        this.slot = guiHelper.drawableBuilder(GTGuiTextures.SLOT.getLocation(), 0, 0, 18, 18)
                .setTextureSize(18, 18).build();
        this.icon = guiHelper.createDrawableIngredient(OreDictUnifier.get(OrePrefix.ingot, Materials.TungstenSteel));

        /*
         * couldn't think of a better way to register all these
         * generated with bash, requires imagemagick and sed
         * for file in ./*.png; do
         * dimstring=$(identify -ping -format '%w, %h' "$file")
         * basename "$file" .png | sed "s/\(.*\)/registerArrow(guiHelper, \"\1\", $dimstring);/"
         * done
         */
        registerArrow(guiHelper, "2d12", 5, 12);
        registerArrow(guiHelper, "2d16", 5, 16);
        registerArrow(guiHelper, "2r16d37", 18, 40);
        registerArrow(guiHelper, "d14", 5, 14);
        registerArrow(guiHelper, "d7r25u6", 28, 7);
        registerArrow(guiHelper, "d7r50d7", 53, 14);
        registerArrow(guiHelper, "d7r50u6", 53, 7);
        registerArrow(guiHelper, "d7r75d7", 78, 14);
        registerArrow(guiHelper, "d7r75u6", 78, 7);
        registerArrow(guiHelper, "d7r87u22r4", 92, 25);
        registerArrow(guiHelper, "d7r87u46r4", 92, 49);
        registerArrow(guiHelper, "l7", 7, 5);
        registerArrow(guiHelper, "r3d16r4", 7, 19);
        registerArrow(guiHelper, "r3d26r4", 7, 29);
        registerArrow(guiHelper, "r3u15r4", 7, 18);
        registerArrow(guiHelper, "r3u32r4", 7, 35);
        registerArrow(guiHelper, "r3u57r4", 7, 60);
        registerArrow(guiHelper, "r7", 7, 5);
        registerArrow(guiHelper, "u12", 5, 12);
        registerArrow(guiHelper, "u7r25d6", 28, 7);
        registerArrow(guiHelper, "u7r50d6", 53, 7);
        registerArrow(guiHelper, "u7r50u5", 53, 12);
        registerArrow(guiHelper, "u7r75d6", 78, 7);
        registerArrow(guiHelper, "u7r75u5", 78, 12);
        registerArrow(guiHelper, "u7r87d15r4", 92, 18);
        registerArrow(guiHelper, "u7r87u8r4", 92, 17);
        registerArrow(guiHelper, "r3u62r29", 32, 65);
    }

    @Override
    public void setRecipe(IRecipeLayout recipeLayout, @NotNull MaterialTree recipeWrapper, IIngredients ingredients) {
        // place and check existence of items
        IGuiItemStackGroup itemStackGroup = recipeLayout.getItemStacks();
        List<List<ItemStack>> itemInputs = ingredients.getInputs(VanillaTypes.ITEM);
        itemExists.clear();
        for (int i = 0; i < ITEM_LOCATIONS.size(); i += 2) {
            itemStackGroup.init(i, true, ITEM_LOCATIONS.get(i), ITEM_LOCATIONS.get(i + 1));
            itemExists.add(itemInputs.get(i / 2).size() > 0);
        }
        itemStackGroup.set(ingredients);

        // place and check existence of fluid(s)
        IGuiFluidStackGroup fluidStackGroup = recipeLayout.getFluidStacks();
        List<List<FluidStack>> fluidInputs = ingredients.getInputs(VanillaTypes.FLUID);
        fluidExists.clear();
        for (int i = 0; i < FLUID_LOCATIONS.size(); i += 2) {
            // fluids annoyingly need to be offset by 1 to fit in the slot graphic
            fluidStackGroup.init(i / 2, true, FLUID_LOCATIONS.get(i) + 1, FLUID_LOCATIONS.get(i + 1) + 1);
            fluidExists.add(fluidInputs.get(i / 2).size() > 0);
        }
        fluidStackGroup.set(ingredients);

        // set info of current material
        materialName = recipeWrapper.getMaterialName();
        materialFormula = recipeWrapper.getMaterialFormula();
        materialBFTemp = recipeWrapper.getBlastTemp();
        materialAvgM = I18n.format("gregtech.jei.materials.average_mass", recipeWrapper.getAvgM());
        materialAvgP = I18n.format("gregtech.jei.materials.average_protons", recipeWrapper.getAvgP());
        materialAvgN = I18n.format("gregtech.jei.materials.average_neutrons", recipeWrapper.getAvgN());
    }

    @NotNull
    @Override
    public IRecipeWrapper getRecipeWrapper(@NotNull MaterialTree recipe) {
        return recipe;
    }

    @Nullable
    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public void drawExtras(@NotNull Minecraft minecraft) {
        // item slot rendering
        for (int i = 0; i < ITEM_LOCATIONS.size(); i += 2) {
            if (itemExists.get(i / 2))
                this.slot.draw(minecraft, ITEM_LOCATIONS.get(i), ITEM_LOCATIONS.get(i + 1));
        }

        // fluid slot rendering
        for (int i = 0; i < FLUID_LOCATIONS.size(); i += 2) {
            if (fluidExists.get(i / 2))
                this.slot.draw(minecraft, FLUID_LOCATIONS.get(i), FLUID_LOCATIONS.get(i + 1));
        }

        // arrow rendering — visibility rules evaluated by JeiCategoryLayoutHelper
        drawArrow(minecraft, "2d16", 10, 85, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(0, itemExists));
        drawArrow(minecraft, "2d16", 10, 119, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(1, itemExists));
        drawArrow(minecraft, "2r16d37", 22, 107, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(2, itemExists));
        drawArrow(minecraft, "r3u15r4", 22, 92, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(3, itemExists));
        drawArrow(minecraft, "r3d16r4", 22, 109, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(4, itemExists));
        drawArrow(minecraft, "d14", 35, 103, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(5, itemExists));
        drawArrow(minecraft, "2d12", 35, 135, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(6, itemExists));
        drawArrow(minecraft, "r3u57r4", 47, 66, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(7, itemExists));
        drawArrow(minecraft, "r3u32r4", 47, 91, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(8, itemExists));
        drawArrow(minecraft, "r7", 47, 123, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(9, itemExists));
        drawArrow(minecraft, "r3d26r4", 47, 125, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(10, itemExists));
        drawArrow(minecraft, "r3u62r29", 47, 61, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(11, itemExists));
        drawArrow(minecraft, "r7", 47, 158, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(12, itemExists));
        drawArrow(minecraft, "l7", 47, 57, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(13, itemExists));
        drawArrow(minecraft, "r7", 72, 61, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(14, itemExists));
        drawArrow(minecraft, "d7r25u6", 62, 103, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(15, itemExists));
        drawArrow(minecraft, "d7r50u6", 62, 103, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(16, itemExists));
        drawArrow(minecraft, "d7r50d7", 62, 103, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(17, itemExists));
        drawArrow(minecraft, "d7r75u6", 62, 103, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(18, itemExists));
        drawArrow(minecraft, "d7r75d7", 62, 103, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(19, itemExists));
        drawArrow(minecraft, "d7r87u46r4", 62, 61, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(20, itemExists));
        drawArrow(minecraft, "d7r87u22r4", 62, 85, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(21, itemExists));
        drawArrow(minecraft, "r7", 72, 123, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(22, itemExists));
        drawArrow(minecraft, "u7r25d6", 62, 140, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(23, itemExists));
        drawArrow(minecraft, "u7r50u5", 62, 135, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(24, itemExists));
        drawArrow(minecraft, "u7r50d6", 62, 140, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(25, itemExists));
        drawArrow(minecraft, "u7r75u5", 62, 135, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(26, itemExists));
        drawArrow(minecraft, "u7r75d6", 62, 140, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(27, itemExists));
        drawArrow(minecraft, "u7r87u8r4", 62, 130, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(28, itemExists));
        drawArrow(minecraft, "u7r87d15r4", 62, 140, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(29, itemExists));
        drawArrow(minecraft, "u12", 110, 73, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(30, itemExists));
        drawArrow(minecraft, "u12", 135, 73, JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(31, itemExists));

        // material info rendering
        int linesDrawn = 0;
        if (minecraft.fontRenderer.getStringWidth(materialName) > 176) {
            minecraft.fontRenderer.drawString(minecraft.fontRenderer.trimStringToWidth(materialName, 171) + "...",
                    0, 0, 0x111111);
            linesDrawn++;
        } else if (materialName.length() != 0) {
            minecraft.fontRenderer.drawString(materialName, 0, 0, 0x111111);
            linesDrawn++;
        }
        if (minecraft.fontRenderer.getStringWidth(materialFormula) > 176) {
            minecraft.fontRenderer.drawString(minecraft.fontRenderer.trimStringToWidth(materialFormula, 171) + "...",
                    0, FONT_HEIGHT * linesDrawn, 0x111111);
            linesDrawn++;
        } else if (materialFormula.length() != 0) {
            minecraft.fontRenderer.drawString(materialFormula, 0, FONT_HEIGHT * linesDrawn, 0x111111);
            linesDrawn++;
        }
        // don't think theres a good way to get the coil tier other than this
        if (materialBFTemp != 0) {
            TemperatureProperty.getInstance().drawInfo(minecraft, 0, FONT_HEIGHT * linesDrawn, 0x111111,
                    materialBFTemp);
            linesDrawn++;
        }
        minecraft.fontRenderer.drawString(materialAvgM, 0, FONT_HEIGHT * linesDrawn, 0x111111);
        linesDrawn++;
        minecraft.fontRenderer.drawString(materialAvgN, 0, FONT_HEIGHT * linesDrawn, 0x111111);
        linesDrawn++;
        minecraft.fontRenderer.drawString(materialAvgP, 0, FONT_HEIGHT * linesDrawn, 0x111111);
    }

    // a couple wrappers to make the code look less terrible
    private static void registerArrow(IGuiHelper guiHelper, String name, int width, int height) {
        DrawableRegistry.initDrawable(guiHelper, GTValues.MODID + ":textures/gui/arrows/" + name + ".png", width,
                height, name);
    }

    private static void drawArrow(Minecraft minecraft, String name, int x, int y, boolean shown) {
        if (shown) DrawableRegistry.drawDrawable(minecraft, name, x, y);
    }
}
