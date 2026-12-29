package gregtech.api.recipes;

import gregtech.api.recipes.ui.RecipeMapUI;
import gregtech.api.recipes.ui.RecipeMapUIBuilder;
import gregtech.api.recipes.ui.RecipeMapUIFunction;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

public class RecipeMapBuilder<B extends RecipeBuilder<B>> {

    private final String unlocalizedName;
    private final B defaultRecipeBuilder;

    private int itemInputs;
    private boolean modifyItemInputs = true;
    private int itemOutputs;
    private boolean modifyItemOutputs = true;
    private int fluidInputs;
    private boolean modifyFluidInputs = true;
    private int fluidOutputs;
    private boolean modifyFluidOutputs = true;

    private boolean jeiOverclockButton = true;
    private boolean isGenerator = false;
    private boolean isJEIVisible = true;

    private RecipeMapUIFunction recipeMapUIFunction = this::buildUI;

    private SoundEvent sound;
    private boolean allowEmptyOutputs;

    private @Nullable Map<ResourceLocation, RecipeBuildAction<B>> buildActions;

    private boolean sortToBack;

    private @Nullable Consumer<RecipeMapUIBuilder> mapUIBuilder;

    /**
     * @param unlocalizedName      the name of the recipemap
     * @param defaultRecipeBuilder the default recipe builder of the recipemap
     */
    public RecipeMapBuilder(@NotNull String unlocalizedName, @NotNull B defaultRecipeBuilder) {
        this.unlocalizedName = unlocalizedName;
        this.defaultRecipeBuilder = defaultRecipeBuilder;
    }

    /**
     * @param itemInputs the amount of item inputs
     * @return this
     */
    public @NotNull RecipeMapBuilder<B> itemInputs(int itemInputs) {
        this.itemInputs = itemInputs;
        return this;
    }

    /**
     * @param modifyItemInputs if item input limit modification should be allowed
     * @return this
     */
    public @NotNull RecipeMapBuilder<B> modifyItemInputs(boolean modifyItemInputs) {
        this.modifyItemInputs = modifyItemInputs;
        return this;
    }

    /**
     * @param itemOutputs the amount of item outputs
     * @return this
     */
    public @NotNull RecipeMapBuilder<B> itemOutputs(int itemOutputs) {
        this.itemOutputs = itemOutputs;
        return this;
    }

    /**
     * @param modifyItemOutputs if item output limit modification should be allowed
     * @return this
     */
    public @NotNull RecipeMapBuilder<B> modifyItemOutputs(boolean modifyItemOutputs) {
        this.modifyItemOutputs = modifyItemOutputs;
        return this;
    }

    /**
     * @param fluidInputs the amount of fluid inputs
     * @return this
     */
    public @NotNull RecipeMapBuilder<B> fluidInputs(int fluidInputs) {
        this.fluidInputs = fluidInputs;
        return this;
    }

    /**
     * @param modifyFluidInputs if fluid input limit modification should be allowed
     * @return this
     */
    public @NotNull RecipeMapBuilder<B> modifyFluidInputs(boolean modifyFluidInputs) {
        this.modifyFluidInputs = modifyFluidInputs;
        return this;
    }

    /**
     * @param fluidOutputs the amount of fluid outputs
     * @return this
     */
    public @NotNull RecipeMapBuilder<B> fluidOutputs(int fluidOutputs) {
        this.fluidOutputs = fluidOutputs;
        return this;
    }

    /**
     * @param modifyFluidOutputs if fluid output limit modification should be allowed
     * @return this
     */
    public @NotNull RecipeMapBuilder<B> modifyFluidOutputs(boolean modifyFluidOutputs) {
        this.modifyFluidOutputs = modifyFluidOutputs;
        return this;
    }

    /**
     * Mark this recipemap is generating energy
     *
     * @return this
     */
    public @NotNull RecipeMapBuilder<B> generator() {
        this.isGenerator = true;
        return this;
    }

    /**
     * Hide this recipemap from JEI
     *
     * @return this
     */
    public @NotNull RecipeMapBuilder<B> hideJEI() {
        this.isJEIVisible = false;
        return this;
    }

    public @NotNull RecipeMapBuilder<B> disableJeiOverclockButton() {
        this.jeiOverclockButton = false;
        return this;
    }

    /** Retained for callers that explicitly selected the current default. */
    @Deprecated
    public @NotNull RecipeMapBuilder<B> usesMui2() {
        return this;
    }

    /**
     * @param recipeMapUIFunction the custom function for creating the RecipeMap's ui
     * @return this
     */
    public @NotNull RecipeMapBuilder<B> ui(@NotNull RecipeMapUIFunction recipeMapUIFunction) {
        this.recipeMapUIFunction = recipeMapUIFunction;
        return this;
    }

    public @NotNull RecipeMapBuilder<B> uiBuilder(@NotNull Consumer<RecipeMapUIBuilder> mapUIBuilder) {
        this.mapUIBuilder = Objects.requireNonNull(mapUIBuilder, "ui builder is null");
        return this;
    }

    /**
     * @param recipeMap the recipemap associated with the ui
     * @return the RecipeMap's ui
     */
    private @NotNull RecipeMapUI<?> buildUI(@NotNull RecipeMap<?> recipeMap) {
        RecipeMapUI<?> ui = new RecipeMapUI<>(recipeMap, modifyItemInputs, modifyItemOutputs, modifyFluidInputs,
                modifyFluidOutputs, isGenerator, isJEIVisible);
        if (this.mapUIBuilder != null) {
            ui.buildMui2(this.mapUIBuilder);
        }

        return ui;
    }

    /**
     * @param sound the sound to use
     * @return this
     */
    public @NotNull RecipeMapBuilder<B> sound(@NotNull SoundEvent sound) {
        this.sound = sound;
        return this;
    }

    /**
     * Make the recipemap accept recipes without any outputs
     *
     * @return this
     */
    public @NotNull RecipeMapBuilder<B> allowEmptyOutputs() {
        this.allowEmptyOutputs = true;
        return this;
    }

    /**
     * Add a recipe build action to be performed upon this RecipeMap's builder's recipe registration.
     *
     * @param name   the unique name of the action
     * @param action the action to perform
     * @return this
     */
    public @NotNull RecipeMapBuilder<B> onBuild(@NotNull ResourceLocation name, @NotNull RecipeBuildAction<B> action) {
        if (buildActions == null) {
            buildActions = new Object2ObjectOpenHashMap<>();
        } else if (buildActions.containsKey(name)) {
            throw new IllegalArgumentException("Cannot register RecipeBuildAction with duplicate name: " + name);
        }
        buildActions.put(name, action);
        return this;
    }

    /**
     * Have the primary {@link gregtech.api.recipes.category.GTRecipeCategory} for the RecipeMap be sorted to the end
     * of the JEI recipe category list.
     *
     * @param sortToBack if it should be sorted to the back
     * @return this
     */
    public @NotNull RecipeMapBuilder<B> jeiSortToBack(boolean sortToBack) {
        this.sortToBack = sortToBack;
        return this;
    }

    /**
     * <strong>Do not call this twice. RecipeMapBuilders are not re-usable.</strong>
     *
     * @return a new RecipeMap
     */
    public @NotNull RecipeMap<B> build() {
        RecipeMap<B> recipeMap = new RecipeMap<>(unlocalizedName, defaultRecipeBuilder, this.recipeMapUIFunction,
                itemInputs, itemOutputs, fluidInputs, fluidOutputs);
        recipeMap.setSound(sound);
        if (allowEmptyOutputs) {
            recipeMap.allowEmptyOutput();
        }
        if (buildActions != null) {
            recipeMap.onRecipeBuild(buildActions);
        }
        if (!jeiOverclockButton) {
            recipeMap.disableJeiOverclockButton();
        }
        if(isGenerator){
            recipeMap.setGenerator();
        }
        recipeMap.getPrimaryRecipeCategory().jeiSortToBack(sortToBack);
        return recipeMap;
    }
}
