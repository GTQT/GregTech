package gregtech.integration.jei.recipe;

import gregtech.api.GTValues;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.RecipeMaps;
import gregtech.api.recipes.category.GTRecipeCategory;
import gregtech.api.recipes.properties.impl.ResearchProperty;
import gregtech.api.recipes.properties.impl.ResearchPropertyData;
import gregtech.api.recipes.ui.JeiRecipeLayout;
import gregtech.api.recipes.ui.RecipeMapUI;
import gregtech.api.util.AssemblyLineManager;
import gregtech.api.util.GTUtility;
import gregtech.api.util.LocalizationUtils;
import gregtech.common.ConfigHolder;
import gregtech.integration.jei.JeiCategoryLayoutHelper;
import gregtech.integration.jei.JustEnoughItemsModule;
import gregtech.integration.jei.utils.render.FluidStackTextRenderer;
import gregtech.integration.jei.utils.render.ItemStackTextRenderer;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.cleanroommc.modularui.drawable.UITexture;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import mezz.jei.api.IGuiHelper;
import mezz.jei.api.gui.IDrawable;
import mezz.jei.api.gui.IGuiFluidStackGroup;
import mezz.jei.api.gui.IGuiItemStackGroup;
import mezz.jei.api.gui.IRecipeLayout;
import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.ingredients.VanillaTypes;
import mezz.jei.api.recipe.IRecipeCategory;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@SideOnly(Side.CLIENT)
public class RecipeMapCategory implements IRecipeCategory<GTRecipeWrapper> {

    private final RecipeMap<?> recipeMap;
    private final GTRecipeCategory category;
    private final JeiRecipeLayout layout;
    private final int itemInputs, fluidInputs;
    private final int contentOffsetX, contentOffsetY;
    private final long animationStart = System.nanoTime();
    private final IDrawable backgroundDrawable;
    private Object iconIngredient;
    private IDrawable icon;

    private static final Map<GTRecipeCategory, RecipeMapCategory> gtCategories = new Object2ObjectOpenHashMap<>();
    private static final Map<RecipeMap<?>, List<RecipeMapCategory>> recipeMapCategories = new Object2ObjectOpenHashMap<>();

    public RecipeMapCategory(@NotNull RecipeMap<?> recipeMap, @NotNull GTRecipeCategory category,
                             IGuiHelper guiHelper) {
        this.recipeMap = recipeMap;
        this.category = category;
        itemInputs = recipeMap.getMaxInputs() + recipeMap.getExtraInput();
        fluidInputs = recipeMap.getMaxFluidInputs();
        RecipeMapUI<?> ui = recipeMap.getRecipeMapUI();
        layout = Objects.requireNonNull(JeiRecipeLayout.resolve(ui, itemInputs, recipeMap.getMaxOutputs(),
                fluidInputs, recipeMap.getMaxFluidOutputs()), "Missing HEI layout");
        // Keep slots and overlays inside the frame even when a layout is larger than its nominal template.
        int width = layout.width;
        int height = layout.height(ui.getPropertyHeightShift());
        int minX = 0;
        int minY = 0;
        for (JeiRecipeLayout.Slot slot : layout.slots) {
            minX = Math.min(minX, slot.x);
            minY = Math.min(minY, slot.y);
            width = Math.max(width, slot.x + 18);
            height = Math.max(height, slot.y + 18);
        }
        for (JeiRecipeLayout.Layer layer : layout.layers) {
            minX = Math.min(minX, layer.x);
            minY = Math.min(minY, layer.y);
            width = Math.max(width, layer.x + layer.width);
            height = Math.max(height, layer.y + layer.height);
        }
        // Existing layouts may already reach the highlight line at -3; shift farther overflow back inside.
        contentOffsetX = Math.max(0, -3 - minX);
        contentOffsetY = Math.max(0, -3 - minY);
        backgroundDrawable = guiHelper.createBlankDrawable(width + contentOffsetX, height + contentOffsetY);
        gtCategories.put(category, this);
        recipeMapCategories.compute(recipeMap, (k, v) -> {
            if (v == null) v = new ArrayList<>();
            v.add(this);
            return v;
        });
    }

    @Override
    @NotNull
    public String getUid() {
        return category.getUniqueID();
    }

    @Override
    @NotNull
    public String getTitle() {
        return LocalizationUtils.format(category.getTranslationKey());
    }

    @Nullable
    @Override
    public IDrawable getIcon() {
        if (icon != null) {
            return icon;
        } else if (iconIngredient instanceof IDrawable drawable) {
            return icon = drawable;
        } else if (iconIngredient != null) {
            // cache the icon drawable for less gc pressure
            return icon = JustEnoughItemsModule.guiHelper.createDrawableIngredient(iconIngredient);
        }
        // JEI will automatically populate the icon as the first registered catalyst if null
        return null;
    }

    public void setIcon(Object icon) {
        if (iconIngredient == null) {
            iconIngredient = icon;
        }
    }

    @Override
    @NotNull
    public String getModName() {
        return GTValues.MODID;
    }

    @Override
    @NotNull
    public IDrawable getBackground() {
        return backgroundDrawable;
    }

    @Override
    public void setRecipe(IRecipeLayout recipeLayout, @NotNull GTRecipeWrapper recipeWrapper,
                          @NotNull IIngredients ingredients) {
        IGuiItemStackGroup itemStackGroup = recipeLayout.getItemStacks();
        IGuiFluidStackGroup fluidStackGroup = recipeLayout.getFluidStacks();
        recipeWrapper.setLayoutDraw(bindLayout(recipeWrapper));
        for (JeiRecipeLayout.Slot slot : layout.slots) {
            int id = slot.heiIndex(itemInputs, fluidInputs);
            if (slot.fluid) {
                initFluid(fluidStackGroup, recipeWrapper, ingredients, slot.output, slot.index, id,
                        slot.x + 1 + contentOffsetX, slot.y + 1 + contentOffsetY, 16, 16);
            } else {
                initItem(itemStackGroup, recipeWrapper, slot.output, slot.index, id,
                        slot.x + 1 + contentOffsetX, slot.y + 1 + contentOffsetY, 16, 16);
            }
        }

        if (ConfigHolder.machines.enableResearch && this.recipeMap == RecipeMaps.ASSEMBLY_LINE_RECIPES) {
            ResearchPropertyData data = recipeWrapper.getRecipe().getProperty(ResearchProperty.getInstance(), null);
            if (data != null) {
                List<ItemStack> dataItems = new ArrayList<>();
                for (ResearchPropertyData.ResearchEntry entry : data) {
                    ItemStack dataStick = entry.dataItem().copy();
                    AssemblyLineManager.writeResearchToNBT(GTUtility.getOrCreateNbtCompound(dataStick),
                            entry.researchId());
                    dataItems.add(dataStick);
                }
                itemStackGroup.set(16, dataItems);
            }
        }

        itemStackGroup.addTooltipCallback(recipeWrapper::addItemTooltip);
        fluidStackGroup.addTooltipCallback(recipeWrapper::addFluidTooltip);
        itemStackGroup.set(ingredients);
        fluidStackGroup.set(ingredients);
    }

    private static void initItem(IGuiItemStackGroup group, GTRecipeWrapper wrapper, boolean output, int index,
                                 int id, int x, int y, int width, int height) {
        ItemStackTextRenderer renderer = output ?
                new ItemStackTextRenderer(wrapper.getOutputChance(index - wrapper.getRecipe().getOutputs().size()),
                        wrapper.getChancedOutputLogic()) :
                new ItemStackTextRenderer(wrapper.isNotConsumedItem(index));
        group.init(id, !output, renderer, x, y, width, height, 0, 0);
    }

    private static void initFluid(IGuiFluidStackGroup group, GTRecipeWrapper wrapper, IIngredients ingredients,
                                  boolean output, int index, int id, int x, int y, int width, int height) {
        List<List<FluidStack>> stacks = output ? ingredients.getOutputs(VanillaTypes.FLUID) :
                ingredients.getInputs(VanillaTypes.FLUID);
        int amount = index < stacks.size() && !stacks.get(index).isEmpty() ? stacks.get(index).get(0).amount : 0;
        FluidStackTextRenderer renderer = output ?
                new FluidStackTextRenderer(amount, false, width, height, null,
                        wrapper.getFluidOutputChance(index - wrapper.getRecipe().getFluidOutputs().size()),
                        wrapper.getChancedFluidOutputLogic()) :
                new FluidStackTextRenderer(amount, false, width, height, null)
                        .setNotConsumed(wrapper.isNotConsumedFluid(index));
        group.init(id, !output, renderer, x, y, width, height, 0, 0);
    }

    // HEI reuses one category for several visible recipes. Bind textures and tier to the wrapper.
    private Runnable bindLayout(GTRecipeWrapper wrapper) {
        Recipe recipe = wrapper.getRecipe();
        int tier = voltageTierOf(wrapper);
        UITexture[] textures = new UITexture[layout.layers.size()];
        for (int i = 0; i < textures.length; i++) {
            textures[i] = Objects.requireNonNull(layout.layers.get(i).texture.apply(recipe), "Missing HEI texture");
        }
        return () -> {
            resetGuiState();
            try {
                long elapsed = (System.nanoTime() - animationStart) / 1_000_000L;
                for (int i = 0; i < textures.length; i++) {
                    drawLayer(layout.layers.get(i), textures[i], elapsed, contentOffsetX, contentOffsetY);
                    resetGuiState();
                }
                if (layout.onDraw != null) {
                    if (contentOffsetX != 0 || contentOffsetY != 0) {
                        GlStateManager.pushMatrix();
                        GlStateManager.translate(contentOffsetX, contentOffsetY, 0.0F);
                        layout.onDraw.accept(recipe);
                        GlStateManager.popMatrix();
                    } else {
                        layout.onDraw.accept(recipe);
                    }
                    resetGuiState();
                }
                for (int i = 0; i < layout.slots.size(); i++) {
                    JeiRecipeLayout.Slot slot = layout.slots.get(i);
                    UITexture base = slot.fluid ? GTGuiTextures.FLUID_SLOT : GTGuiTextures.SLOT;
                    base.draw(slot.x + contentOffsetX, slot.y + contentOffsetY, 18, 18);
                    if (slot.overlay != null) {
                        drawImage(slot.overlay, slot.x + contentOffsetX, slot.y + contentOffsetY, 18, 18);
                    }
                }
                drawVoltageFrame(tier);
            } finally {
                resetGuiState();
            }
        };
    }

    private static void resetGuiState() {
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.disableLighting();
        GlStateManager.enableAlpha();
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO);
    }

    private static void drawImage(UITexture texture, int x, int y, int width, int height) {
        texture.applyColor(0xFFFFFFFF);
        texture.draw(x, y, width, height);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void drawLayer(JeiRecipeLayout.Layer layer, UITexture texture, long elapsed,
                                  int offsetX, int offsetY) {
        if (layer.direction == null) {
            drawImage(texture, layer.x + offsetX, layer.y + offsetY, layer.width, layer.height);
            return;
        }
        texture.drawSubArea(layer.x + offsetX, layer.y + offsetY, layer.width, layer.height, 0, 0, 1, 0.5f);
        float progress = layer.fraction(elapsed, ConfigHolder.client.guiConfig.smoothProgressBars);
        if (progress <= 0) return;
        switch (layer.direction) {
            case RIGHT -> drawFill(layer, texture, 0, 0, progress, 1, offsetX, offsetY);
            case LEFT -> drawFill(layer, texture, 1 - progress, 0, 1, 1, offsetX, offsetY);
            case UP -> drawFill(layer, texture, 0, 1 - progress, 1, 1, offsetX, offsetY);
            case DOWN -> drawFill(layer, texture, 0, 0, 1, progress, offsetX, offsetY);
            case CIRCULAR_CW -> {
                float step = progress * 2;
                drawFill(layer, texture, 0, Math.max(0.5f, 1 - step), 0.5f, 1, offsetX, offsetY);
                if (step > 0.5f) {
                    drawFill(layer, texture, 0, 0, Math.min(0.5f, step - 0.5f), 0.5f, offsetX, offsetY);
                }
                if (step > 1) drawFill(layer, texture, 0.5f, 0, 1, Math.min(0.5f, step - 1), offsetX, offsetY);
                if (step > 1.5f) drawFill(layer, texture, 2.5f - step, 0.5f, 1, 1, offsetX, offsetY);
            }
        }
    }

    private static void drawFill(JeiRecipeLayout.Layer layer, UITexture texture,
                                 float u0, float v0, float u1, float v1, int offsetX, int offsetY) {
        texture.drawSubArea(layer.x + offsetX + u0 * layer.width, layer.y + offsetY + v0 * layer.height,
                (u1 - u0) * layer.width, (v1 - v0) * layer.height, u0, 0.5f + v0 * 0.5f, u1, 0.5f + v1 * 0.5f);
    }

    /**
     * Redraws the visible outline of JEI's recipe frame in the recipe's voltage tier colour.
     *
     * <p>
     * JEI's frame is a nine slice texture: besides its outline it also tiles its middle area across the whole
     * rectangle, and that fill <em>is</em> the recipe page background, because this category's background is a
     * blank drawable ({@code guiHelper.createBlankDrawable(...)}) which paints nothing. Tinting the whole nine
     * slice would therefore tint the page itself, so only the outline is repainted here and the corner notches
     * are deliberately left alone.
     *
     * <p>
     * The visible line is two pixels wide (a one pixel outline followed by a one pixel highlight, {@code #D8D8D8}
     * and {@code #B3B3B3} on the bottom), offset three pixels outwards from the page edge so it floats inside
     * JEI's four pixel padding band (JEI's {@code RECIPE_BORDER_PADDING}). Vertex colours are used because
     * {@code Gui.drawRect} assigns its own colour through the same state and would override any tint set
     * beforehand.
     */
    private void drawVoltageFrame(int tier) {
        if (!JeiCategoryLayoutHelper.isValidVoltageTier(tier, GTValues.TIER_COLORS.length)) {
            return;
        }
        int width = backgroundDrawable.getWidth();
        int height = backgroundDrawable.getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        int baseColor = GTValues.TIER_COLORS[tier];
        int outline = shade(baseColor, 0x99);
        int highlight = shade(baseColor, 0xD8);
        int highlightBottom = shade(baseColor, 0xB3);
        // Outline: one pixel, three pixels out from the page. Corner notches stay untouched.
        drawSolidRect(-4, -4, width + 4, -3, outline);
        drawSolidRect(-4, height + 3, width + 4, height + 4, outline);
        drawSolidRect(-4, -3, -3, height + 3, outline);
        drawSolidRect(width + 3, -3, width + 4, height + 3, outline);
        // Highlight: one pixel, just inside the outline.
        drawSolidRect(-3, -3, width + 3, -2, highlight);
        drawSolidRect(-3, height + 2, width + 3, height + 3, highlightBottom);
        drawSolidRect(-3, -2, -2, height + 2, highlight);
        drawSolidRect(width + 2, -2, width + 3, height + 2, highlight);
    }

    /**
     * @return the tier colour multiplied by one channel of a grey sample, which is how JEI's frame shading and
     *         the tier colour combine
     */
    private static int shade(int base, int grey) {
        return JeiCategoryLayoutHelper.shadeColor(base, grey);
    }

    /**
     * Fills a rectangle with a solid ARGB colour. Vertex colours are used because {@code Gui.drawRect}
     * assigns the colour through {@code GlStateManager.color}, which would override any tint set beforehand.
     */
    private static void drawSolidRect(int left, int top, int right, int bottom, int color) {
        if (right <= left || bottom <= top) {
            return;
        }
        float alpha = (color >>> 24) / 255.0F;
        float red = ((color >> 16) & 0xFF) / 255.0F;
        float green = ((color >> 8) & 0xFF) / 255.0F;
        float blue = (color & 0xFF) / 255.0F;
        GlStateManager.disableLighting();
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO);
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        buffer.pos(right, top, 0.0D).color(red, green, blue, alpha).endVertex();
        buffer.pos(left, top, 0.0D).color(red, green, blue, alpha).endVertex();
        buffer.pos(left, bottom, 0.0D).color(red, green, blue, alpha).endVertex();
        buffer.pos(right, bottom, 0.0D).color(red, green, blue, alpha).endVertex();
        tessellator.draw();
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
    }

    /**
     * @return the voltage tier index of the recipe, matching {@link GTValues#VC}
     */
    private static int voltageTierOf(@NotNull GTRecipeWrapper recipeWrapper) {
        return GTUtility.getTierByVoltage(recipeWrapper.getRecipe().getEUt());
    }

    public static int indexOfTank(@NotNull FluidTankList tankList, @Nullable IFluidTank tank) {
        if (tank == null) return -1;
        IFluidTank target = tank instanceof IMultipleTankHandler.ITankEntry entry ? entry.getDelegate() : tank;
        List<IMultipleTankHandler.ITankEntry> tanks = tankList.getFluidTanks();
        for (int i = 0; i < tanks.size(); i++) {
            IMultipleTankHandler.ITankEntry entry = tanks.get(i);
            if (entry == tank || entry.getDelegate().equals(target)) {
                return i;
            }
        }
        return -1;
    }

    @Nullable
    public static RecipeMapCategory getCategoryFor(@NotNull GTRecipeCategory category) {
        return gtCategories.get(category);
    }

    @Nullable
    public static Collection<RecipeMapCategory> getCategoriesFor(@NotNull RecipeMap<?> recipeMap) {
        return recipeMapCategories.get(recipeMap);
    }
}
