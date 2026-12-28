package gregtech.integration.jei;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IControllable;
import gregtech.api.capability.IMultipleRecipeMaps;
import gregtech.api.capability.impl.AbstractRecipeLogic;
import gregtech.api.gui.resources.TextureArea;
import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.items.toolitem.IGTTool;
import gregtech.api.items.toolitem.ItemGTToolbelt;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.SteamMetaTileEntity;
import gregtech.api.metatileentity.multiblock.nuclear.fission.CoolantRegistry;
import gregtech.api.metatileentity.multiblock.nuclear.fission.FissionFuelRegistry;
import gregtech.api.metatileentity.multiblock.nuclear.fission.ModeratorRegistry;
import gregtech.api.metatileentity.registry.MTERegistry;
import gregtech.api.modules.GregTechModule;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.RecipeMaps;
import gregtech.api.recipes.category.GTRecipeCategory;
import gregtech.api.recipes.category.ICategoryOverride;
import gregtech.api.recipes.ingredients.GTRecipeOreInput;
import gregtech.api.recipes.ingredients.IntCircuitIngredient;
import gregtech.api.recipes.machines.IResearchRecipeMap;
import gregtech.api.recipes.machines.IScannerRecipeMap;
import gregtech.api.recipes.machines.RecipeMapFurnace;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.util.Mods;
import gregtech.api.util.PostUhvVisibility;
import gregtech.api.worldgen.config.BedrockFluidDepositDefinition;
import gregtech.api.worldgen.config.OreDepositDefinition;
import gregtech.api.worldgen.config.WorldGenRegistry;
import gregtech.common.ConfigHolder;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.crafting.GTShapedOreRecipe;
import gregtech.common.crafting.GTShapelessOreRecipe;
import gregtech.common.crafting.ShapedOreEnergyTransferRecipe;
import gregtech.common.items.MetaItems;
import gregtech.common.items.ToolItems;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.integration.IntegrationSubmodule;
import gregtech.integration.jei.basic.CoolantCategory;
import gregtech.integration.jei.basic.CoolantInfo;
import gregtech.integration.jei.basic.FissionFuelCategory;
import gregtech.integration.jei.basic.FissionFuelInfo;
import gregtech.integration.jei.basic.GTFluidVeinCategory;
import gregtech.integration.jei.basic.GTFluidVeinInfo;
import gregtech.integration.jei.basic.GTOreCategory;
import gregtech.integration.jei.basic.GTOreInfo;
import gregtech.integration.jei.basic.MaterialTree;
import gregtech.integration.jei.basic.MaterialTreeCategory;
import gregtech.integration.jei.basic.ModeratorCategory;
import gregtech.integration.jei.basic.ModeratorInfo;
import gregtech.integration.jei.basic.OreByProduct;
import gregtech.integration.jei.basic.OreByProductCategory;
import gregtech.integration.jei.basic.OreVeinInfoPlugin;
import gregtech.integration.jei.multiblock.MultiblockInfoCategory;
import gregtech.integration.jei.recipe.FacadeRegistryPlugin;
import gregtech.integration.jei.recipe.GTRecipeWrapper;
import gregtech.integration.jei.recipe.IntCircuitCategory;
import gregtech.integration.jei.recipe.IntCircuitRecipeWrapper;
import gregtech.integration.jei.recipe.RecipeMapCategory;
import gregtech.integration.jei.recipe.ResearchRecipeVisibility;
import gregtech.integration.jei.utils.CollapsibleForestryGroups;
import gregtech.integration.jei.utils.CollapsibleItemGroups;
import gregtech.integration.jei.utils.CollapsibleTicGroups;
import gregtech.integration.jei.utils.MachineSubtypeHandler;
import gregtech.integration.jei.utils.MetaItemSubtypeHandler;
import gregtech.integration.jei.utils.ModularUIGuiHandler;
import gregtech.integration.jei.utils.MultiblockInfoRecipeFocusShower;
import gregtech.integration.jei.utils.ToolSubtypeHandler;
import gregtech.integration.jei.utils.render.CompositeDrawable;
import gregtech.modules.GregTechModules;

import net.minecraft.client.resources.I18n;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.event.FMLLoadCompleteEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.cleanroommc.modularui.drawable.UITexture;
import mezz.jei.Internal;
import mezz.jei.api.ICollapsibleGroupRegistry;
import mezz.jei.api.IGuiHelper;
import mezz.jei.api.IJeiHelpers;
import mezz.jei.api.IJeiRuntime;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.IModRegistry;
import mezz.jei.api.IRecipeRegistry;
import mezz.jei.api.ISubtypeRegistry;
import mezz.jei.api.JEIPlugin;
import mezz.jei.api.ingredients.IIngredientRegistry;
import mezz.jei.api.ingredients.VanillaTypes;
import mezz.jei.api.recipe.IRecipeCategory;
import mezz.jei.api.recipe.IRecipeCategoryRegistration;
import mezz.jei.api.recipe.IRecipeWrapper;
import mezz.jei.api.recipe.VanillaRecipeCategoryUid;
import mezz.jei.config.Constants;
import mezz.jei.input.IShowsRecipeFocuses;
import mezz.jei.input.InputHandler;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_BOLT_SCREW;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_RING;
import static gregtech.api.util.Mods.Names.FORESTRY;
import static gregtech.api.util.Mods.Names.TINKERS_CONSTRUCT;
import static net.minecraftforge.fml.common.Loader.isModLoaded;

@JEIPlugin
@GregTechModule(
        moduleID = GregTechModules.MODULE_JEI,
        containerID = GTValues.MODID,
        modDependencies = Mods.Names.JUST_ENOUGH_ITEMS,
        name = "GregTech JEI Integration",
        description = "JustEnoughItems Integration Module")
public class JustEnoughItemsModule extends IntegrationSubmodule implements IModPlugin {

    public static IIngredientRegistry ingredientRegistry;
    public static IJeiRuntime jeiRuntime;
    public static IGuiHelper guiHelper;

    /**
     * Comparator to sort certain GT categories to the front or back of the JEI category list.
     *
     * @return the comparator
     */
    @ApiStatus.Internal
    public static @NotNull Comparator<IRecipeCategory<?>> getRecipeCategoryComparator() {
        List<String> backIds = GTRecipeCategory.getCategories().stream()
                .filter(GTRecipeCategory::shouldSortToBackJEI)
                .map(GTRecipeCategory::getUniqueID)
                .collect(Collectors.toCollection(ArrayList::new));
        backIds.add(IntCircuitCategory.UID);
        backIds.add(MultiblockInfoCategory.UID);
        backIds.add(OreByProductCategory.UID);
        backIds.add(GTOreCategory.UID);
        backIds.add(GTFluidVeinCategory.UID);
        List<String> frontIds;
        if (ConfigHolder.client.preferMaterialTreeInJEI) {
            frontIds = Collections.singletonList(MaterialTreeCategory.UID);
        } else {
            frontIds = Collections.emptyList();
        }

        return (a, b) -> JeiCategoryLayoutHelper.compareCategoryUids(a.getUid(), b.getUid(), backIds, frontIds);
    }

    /**
     * Extracted {@link MetaTileEntity} from all {@link MTERegistry} and sorted them.
     * <p>
     * This method arrange {@link MetaTileEntity} from additional mods after the ones from GregTech.
     *
     * @return the sorted list of all {@link MetaTileEntity}.
     */
    @ApiStatus.Internal
    public static @NotNull List<MetaTileEntity> getAllMetaTileEntities() {
        List<MetaTileEntity> metaTileEntities = new ArrayList<>();
        for (MTERegistry mteRegistry : GregTechAPI.mteManager.getRegistries()) {
            for (ResourceLocation metaTileEntityId : mteRegistry.getKeys()) {
                MetaTileEntity metaTileEntity = mteRegistry.getObject(metaTileEntityId);
                if (metaTileEntity != null) {
                    metaTileEntities.add(metaTileEntity);
                }
            }
        }

        metaTileEntities.sort((a, b) -> JeiCategoryLayoutHelper.compareMteNamespaces(
                a.metaTileEntityId.getNamespace(), b.metaTileEntityId.getNamespace()));

        return metaTileEntities;
    }

    @Override
    public void loadComplete(FMLLoadCompleteEvent event) {
        if (event.getSide() == Side.CLIENT) {
            setupInputHandler();
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void onRuntimeAvailable(@NotNull IJeiRuntime jeiRuntime) {
        JustEnoughItemsModule.jeiRuntime = jeiRuntime;
        if (!PostUhvVisibility.isPostUhvHidden()) return;

        List<ItemStack> hidden = ingredientRegistry.getAllIngredients(VanillaTypes.ITEM).stream()
                .filter(PostUhvVisibility::isStackHidden)
                .collect(Collectors.toCollection(ArrayList::new));
        if (!hidden.isEmpty()) {
            ingredientRegistry.removeIngredientsAtRuntime(VanillaTypes.ITEM, hidden);
        }

        // HEI indexes GT workbench recipes independently of recipe maps and the ingredient list.
        IRecipeRegistry recipes = jeiRuntime.getRecipeRegistry();
        for (IRecipe recipe : CraftingManager.REGISTRY) {
            if (!(recipe instanceof GTShapedOreRecipe || recipe instanceof GTShapelessOreRecipe ||
                    recipe instanceof ShapedOreEnergyTransferRecipe)) continue;
            if (!PostUhvVisibility.isStackHidden(recipe.getRecipeOutput()) && recipe.getIngredients().stream()
                    .noneMatch(input -> PostUhvVisibility.isInputHidden(input.getMatchingStacks()))) continue;
            IRecipeWrapper wrapper = recipes.getRecipeWrapper(recipe, VanillaRecipeCategoryUid.CRAFTING);
            if (wrapper != null) recipes.hideRecipe(wrapper, VanillaRecipeCategoryUid.CRAFTING);
        }
    }

    @Override
    public void registerItemSubtypes(@NotNull ISubtypeRegistry subtypeRegistry) {
        MetaItemSubtypeHandler subtype = new MetaItemSubtypeHandler();
        for (MetaItem<?> metaItem : MetaItems.ITEMS) {
            subtypeRegistry.registerSubtypeInterpreter(metaItem, subtype);
        }
        for (MTERegistry registry : GregTechAPI.mteManager.getRegistries()) {
            subtypeRegistry.registerSubtypeInterpreter(Item.getItemFromBlock(registry.getBlock()),
                    new MachineSubtypeHandler());
        }
        ToolSubtypeHandler toolSubtype = new ToolSubtypeHandler();
        for (IGTTool tool : ToolItems.getAllTools()) {
            if (!(tool instanceof ItemGTToolbelt)) {
                subtypeRegistry.registerSubtypeInterpreter(tool.get(), toolSubtype);
            }
        }
    }

    @Override
    public void registerCollapsibleGroups(@NotNull ICollapsibleGroupRegistry registry) {
        CollapsibleItemGroups.registerGroups(registry);
        if(isModLoaded(FORESTRY))
            CollapsibleForestryGroups.registerGroups(registry);
        if(isModLoaded(TINKERS_CONSTRUCT))
            CollapsibleTicGroups.registerGroups(registry);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerCategories(@NotNull IRecipeCategoryRegistration registry) {
        guiHelper = registry.getJeiHelpers().getGuiHelper();
        registry.addRecipeCategories(new IntCircuitCategory(registry.getJeiHelpers().getGuiHelper()));
        registry.addRecipeCategories(new MultiblockInfoCategory(registry.getJeiHelpers()));
        for (RecipeMap<?> recipeMap : RecipeMap.getRecipeMaps()) {
            if (recipeMap.getRecipeMapUI().isJEIVisible()) {
                for (GTRecipeCategory category : recipeMap.getRecipesByCategory().keySet()) {
                    if (PostUhvVisibility.isCategoryHidden(category.getUniqueID())) continue;
                    registry.addRecipeCategories(
                            new RecipeMapCategory(recipeMap, category, registry.getJeiHelpers().getGuiHelper()));
                }
            }
        }
        registry.addRecipeCategories(new OreByProductCategory(registry.getJeiHelpers().getGuiHelper()));
        registry.addRecipeCategories(new GTOreCategory(registry.getJeiHelpers().getGuiHelper()));
        registry.addRecipeCategories(new GTFluidVeinCategory(registry.getJeiHelpers().getGuiHelper()));
        registry.addRecipeCategories(new MaterialTreeCategory(registry.getJeiHelpers().getGuiHelper()));
        registry.addRecipeCategories(new CoolantCategory(registry.getJeiHelpers().getGuiHelper()));
        registry.addRecipeCategories(new FissionFuelCategory(registry.getJeiHelpers().getGuiHelper()));
        registry.addRecipeCategories(new ModeratorCategory(registry.getJeiHelpers().getGuiHelper()));
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void register(IModRegistry registry) {
        IJeiHelpers jeiHelpers = registry.getJeiHelpers();

        registry.addRecipes(IntCircuitRecipeWrapper.create(), IntCircuitCategory.UID);
        MultiblockInfoCategory.registerRecipes(registry);
        registry.addRecipeRegistryPlugin(new FacadeRegistryPlugin());
        registry.addRecipeRegistryPlugin(new OreVeinInfoPlugin());
        registerNuclearRecipes(registry);

        // register transfer handler for all categories
        ModularUIGuiHandler modularUIGuiHandler = new ModularUIGuiHandler(jeiHelpers.recipeTransferHandlerHelper());
        modularUIGuiHandler.blacklistCategory(
                IntCircuitCategory.UID,
                MaterialTreeCategory.UID,
                VanillaRecipeCategoryUid.INFORMATION,
                VanillaRecipeCategoryUid.FUEL);
        registry.getRecipeTransferRegistry().addRecipeTransferHandler(modularUIGuiHandler,
                Constants.UNIVERSAL_RECIPE_TRANSFER_UID);

        registry.addAdvancedGuiHandlers(modularUIGuiHandler);
        registry.addGhostIngredientHandler(modularUIGuiHandler.getGuiContainerClass(), modularUIGuiHandler);

        for (RecipeMap<?> recipeMap : RecipeMap.getRecipeMaps()) {
            if (recipeMap.getRecipeMapUI().isJEIVisible()) {
                for (Map.Entry<GTRecipeCategory, List<Recipe>> entry : recipeMap.getRecipesByCategory().entrySet()) {
                    String uid = entry.getKey().getUniqueID();
                    if (PostUhvVisibility.isCategoryHidden(uid)) continue;
                    Stream<Recipe> recipeStream = entry.getValue().stream()
                            .filter(recipe -> !recipe.isHidden() && recipe.hasValidInputsForDisplay());

                    if (recipeMap.getSmallRecipeMap() != null) {
                        Collection<Recipe> smallRecipes = recipeMap.getSmallRecipeMap().getRecipeList();
                        recipeStream = recipeStream.filter(recipe -> !smallRecipes.contains(recipe));
                    }

                    if (recipeMap instanceof IScannerRecipeMap scannerMap) {
                        recipeStream = Stream.concat(scannerMap.getRepresentativeRecipes().stream(), recipeStream);
                    }
                    if (PostUhvVisibility.isPostUhvHidden()) {
                        recipeStream = recipeStream.filter(recipe -> !PostUhvVisibility.isRecipeHidden(recipe));
                        if (recipeMap instanceof IScannerRecipeMap) {
                            IResearchRecipeMap assemblyLine = (IResearchRecipeMap) RecipeMaps.ASSEMBLY_LINE_RECIPES;
                            recipeStream = recipeStream.filter(recipe ->
                                    !ResearchRecipeVisibility.hasOnlyHiddenTargets(recipe, assemblyLine));
                        }
                    }

                    registry.addRecipes(recipeStream.map(r -> new GTRecipeWrapper(recipeMap, r))
                            .collect(Collectors.toList()), uid);
                }
            }
        }

        for (MetaTileEntity metaTileEntity : getAllMetaTileEntities()) {
            if (PostUhvVisibility.isMetaTileEntityHidden(metaTileEntity)) continue;
            if (metaTileEntity instanceof ICategoryOverride override && override.shouldOverride()) {
                registerCatalystOverrides(registry, metaTileEntity, override);
                if (override.shouldReplace()) continue;
            }

            if (metaTileEntity.getCapability(GregtechTileCapabilities.CAPABILITY_CONTROLLABLE, null) != null) {
                IControllable workableCapability = metaTileEntity
                        .getCapability(GregtechTileCapabilities.CAPABILITY_CONTROLLABLE, null);

                if (workableCapability instanceof ICategoryOverride override && override.shouldOverride()) {
                    registerCatalystOverrides(registry, metaTileEntity, override);
                    if (override.shouldReplace()) continue;
                }

                if (workableCapability instanceof AbstractRecipeLogic logic) {
                    if (metaTileEntity instanceof IMultipleRecipeMaps multiMapMetaTileEntity) {
                        for (RecipeMap<?> recipeMap : multiMapMetaTileEntity.getAvailableRecipeMaps()) {
                            registerRecipeMapCatalyst(registry, recipeMap, metaTileEntity);
                        }
                    } else if (logic.getRecipeMap() != null) {
                        registerRecipeMapCatalyst(registry, logic.getRecipeMap(), metaTileEntity);
                    }
                } else {
                    // Fallback for machines where CAPABILITY_CONTROLLABLE returns the MTE itself
                    // (e.g. MetaTileEntityBaseWithControl subclasses) instead of AbstractRecipeLogic.
                    // Retrieve recipe maps directly from the MTE.
                    if (metaTileEntity instanceof IMultipleRecipeMaps multiMapMetaTileEntity) {
                        for (RecipeMap<?> recipeMap : multiMapMetaTileEntity.getAvailableRecipeMaps()) {
                            registerRecipeMapCatalyst(registry, recipeMap, metaTileEntity);
                        }
                    } else if (metaTileEntity.getRecipeMap() != null) {
                        registerRecipeMapCatalyst(registry, metaTileEntity.getRecipeMap(), metaTileEntity);
                    }
                }
            }

        }

        OreByProduct.addOreByProductPrefix(OrePrefix.rawOre);

        List<OreByProduct> oreByproductList = new ArrayList<>();
        List<MaterialTree> materialTreeList = new ArrayList<>();
        for (Material material : GregTechAPI.materialManager.getRegisteredMaterials()) {
            if (material.hasProperty(PropertyKey.ORE)) {
                oreByproductList.add(new OreByProduct(material));
            }
            if (material.hasProperty(PropertyKey.DUST)) {
                materialTreeList.add(new MaterialTree(material));
            }
            if (material.hasFlag(GENERATE_BOLT_SCREW) && material.hasFlag(GENERATE_RING) &&
                    material.hasProperty(PropertyKey.TOOL)) {
                registerIngredientInfo(registry, ToolItems.TOOLBELT.get(material),
                        "item.gt.tool.toolbelt.tooltip", "item.gt.tool.toolbelt.paint", "item.gt.tool.toolbelt.dye",
                        "item.gt.tool.toolbelt.maintenance");
            }
        }

        registry.addRecipes(oreByproductList, OreByProductCategory.UID);
        MetaTileEntity[][] machineLists = {
                MetaTileEntities.MACERATOR,
                MetaTileEntities.ORE_WASHER,
                MetaTileEntities.CENTRIFUGE,
                MetaTileEntities.THERMAL_CENTRIFUGE,
                MetaTileEntities.CHEMICAL_BATH,
                MetaTileEntities.ELECTROMAGNETIC_SEPARATOR,
                MetaTileEntities.SIFTER
        };
        for (MetaTileEntity[] machine : machineLists) {
            if (machine.length < GTValues.LV + 1 || machine[GTValues.LV] == null) continue;
            registerMachineCatalyst(registry, machine[GTValues.LV], OreByProductCategory.UID);
        }

        // Material Tree
        registry.addRecipes(materialTreeList, MaterialTreeCategory.UID);

        // Ore Veins
        List<OreDepositDefinition> oreVeins = WorldGenRegistry.getOreDeposits();
        List<GTOreInfo> oreInfoList = new ArrayList<>();
        for (OreDepositDefinition vein : oreVeins) {
            oreInfoList.add(new GTOreInfo(vein));
        }

        String oreSpawnID = GTOreCategory.UID;
        registry.addRecipes(oreInfoList, oreSpawnID);
        registry.addRecipeCatalyst(MetaItems.PROSPECTOR_LV.getStackForm(), oreSpawnID);
        registry.addRecipeCatalyst(MetaItems.PROSPECTOR_MV.getStackForm(), oreSpawnID);
        registry.addRecipeCatalyst(MetaItems.PROSPECTOR_HV.getStackForm(), oreSpawnID);
        registry.addRecipeCatalyst(MetaItems.PROSPECTOR_EV.getStackForm(), oreSpawnID);
        registry.addRecipeCatalyst(MetaItems.PROSPECTOR_IV.getStackForm(), oreSpawnID);
        registry.addRecipeCatalyst(MetaItems.PROSPECTOR_LuV.getStackForm(), oreSpawnID);
        registry.addRecipeCatalyst(MetaItems.PROSPECTOR_ZPM.getStackForm(), oreSpawnID);
        registry.addRecipeCatalyst(MetaItems.PROSPECTOR_UV.getStackForm(), oreSpawnID);
        registry.addRecipeCatalyst(MetaItems.ELECTRIC_PROSPECTOR_LuV.getStackForm(), oreSpawnID);
        registry.addRecipeCatalyst(MetaItems.ELECTRIC_PROSPECTOR_ZPM.getStackForm(), oreSpawnID);
        registry.addRecipeCatalyst(MetaItems.ELECTRIC_PROSPECTOR_UV.getStackForm(), oreSpawnID);
        // Ore Veins End

        // Fluid Veins
        List<BedrockFluidDepositDefinition> fluidVeins = WorldGenRegistry.getBedrockVeinDeposits();
        List<GTFluidVeinInfo> fluidVeinInfos = new ArrayList<>();
        for (BedrockFluidDepositDefinition fluidVein : fluidVeins) {
            fluidVeinInfos.add(new GTFluidVeinInfo(fluidVein));
        }

        String fluidVeinSpawnID = GTFluidVeinCategory.UID;
        registry.addRecipes(fluidVeinInfos, fluidVeinSpawnID);
        registry.addRecipeCatalyst(MetaItems.PROSPECTOR_HV.getStackForm(), fluidVeinSpawnID);
        registry.addRecipeCatalyst(MetaItems.PROSPECTOR_EV.getStackForm(), fluidVeinSpawnID);
        registry.addRecipeCatalyst(MetaItems.PROSPECTOR_IV.getStackForm(), fluidVeinSpawnID);
        registry.addRecipeCatalyst(MetaItems.PROSPECTOR_LuV.getStackForm(), fluidVeinSpawnID);
        registry.addRecipeCatalyst(MetaItems.PROSPECTOR_ZPM.getStackForm(), fluidVeinSpawnID);
        registry.addRecipeCatalyst(MetaItems.PROSPECTOR_UV.getStackForm(), fluidVeinSpawnID);
        registry.addRecipeCatalyst(MetaItems.ELECTRIC_PROSPECTOR_LuV.getStackForm(), fluidVeinSpawnID);
        registry.addRecipeCatalyst(MetaItems.ELECTRIC_PROSPECTOR_ZPM.getStackForm(), fluidVeinSpawnID);
        registry.addRecipeCatalyst(MetaItems.ELECTRIC_PROSPECTOR_UV.getStackForm(), fluidVeinSpawnID);
        // Fluid Veins End

        ingredientRegistry = registry.getIngredientRegistry();
        for (int i = 0; i <= IntCircuitIngredient.CIRCUIT_MAX; i++) {
            registerIngredientInfo(registry, IntCircuitIngredient.getIntegratedCircuit(i),
                    "metaitem.circuit.integrated.jei_description");
        }

        for (MetaTileEntity machine : MetaTileEntities.CANNER) {
            if (machine == null || PostUhvVisibility.isMetaTileEntityHidden(machine)) continue;
            registerIngredientInfo(registry, machine.getStackForm(), "gregtech.machine.canner.jei_description");
        }

        // Multiblock info page registration
        MultiblockInfoCategory.REGISTER.forEach(mte -> {
            if (PostUhvVisibility.isMetaTileEntityHidden(mte)) return;
            String[] desc = mte.getDescription();
            if (desc.length > 0) {
                registerIngredientInfo(registry, mte.getStackForm(), desc);
            }
        });
        registerIngredientInfo(registry, new ItemStack(MetaBlocks.BRITTLE_CHARCOAL),
                I18n.format("tile.brittle_charcoal.tooltip.1", I18n.format("tile.brittle_charcoal.tooltip.2")));

        // Refresh Ore Ingredients Cache
        GTRecipeOreInput.refreshStackCache();
    }

    @SideOnly(Side.CLIENT)
    private static void registerIngredientInfo(IModRegistry registry, ItemStack stack, String... description) {
        if (!PostUhvVisibility.isStackHidden(stack)) {
            registry.addIngredientInfo(stack, VanillaTypes.ITEM, description);
        }
    }

    @SideOnly(Side.CLIENT)
    private static void registerMachineCatalyst(IModRegistry registry, MetaTileEntity machine, String uid) {
        if (!PostUhvVisibility.isMetaTileEntityHidden(machine) && !PostUhvVisibility.isCategoryHidden(uid)) {
            registry.addRecipeCatalyst(machine.getStackForm(), uid);
        }
    }

    @SideOnly(Side.CLIENT)
    private static void registerNuclearRecipes(IModRegistry registry) {
        Collection<ItemStack> fissionFuels = FissionFuelRegistry.getAllFissionableRods();
        List<FissionFuelInfo> fissionFuelInfos = new ArrayList<>();
        for (ItemStack fuel : fissionFuels) {
            fissionFuelInfos.add(new FissionFuelInfo(fuel));
        }
        registry.addRecipes(fissionFuelInfos, FissionFuelCategory.UID);
        registerMachineCatalyst(registry, MetaTileEntities.FISSION_REACTOR, FissionFuelCategory.UID);

        Collection<net.minecraftforge.fluids.Fluid> coolants = CoolantRegistry.getAllCoolants();
        List<CoolantInfo> coolantInfos = new ArrayList<>();
        for (net.minecraftforge.fluids.Fluid coolant : coolants) {
            coolantInfos.add(new CoolantInfo(coolant, CoolantRegistry.getCoolant(coolant).getHotCoolant()));
        }
        registry.addRecipes(coolantInfos, CoolantCategory.UID);
        registerMachineCatalyst(registry, MetaTileEntities.FISSION_REACTOR, CoolantCategory.UID);

        Collection<ModeratorRegistry.ModeratorInfo> moderators = ModeratorRegistry.getAllModerators();
        List<ModeratorInfo> moderatorInfos = new ArrayList<>();
        for (ModeratorRegistry.ModeratorInfo moderator : moderators) {
            moderatorInfos.add(new ModeratorInfo(moderator.getRegistryName(), moderator.getMeta()));
        }
        registry.addRecipes(moderatorInfos, ModeratorCategory.UID);
        registerMachineCatalyst(registry, MetaTileEntities.FISSION_REACTOR, ModeratorCategory.UID);
        registerMachineCatalyst(registry, MetaTileEntities.MODERATOR_PORT, ModeratorCategory.UID);
    }

    @SideOnly(Side.CLIENT)
    private void setupInputHandler() {
        try {
            InputHandler inputHandler = Internal.getInputHandler();
            Field focusSourcesField = InputHandler.class.getDeclaredField("showsRecipeFocuses");
            focusSourcesField.setAccessible(true);
            if (inputHandler == null || !(focusSourcesField.get(inputHandler) instanceof List<?> sources)) {
                getLogger().error("JEI's recipe focus source list was unavailable");
                return;
            }

            @SuppressWarnings("unchecked")
            List<IShowsRecipeFocuses> focusSources = (List<IShowsRecipeFocuses>) sources;
            if (focusSources.stream().noneMatch(MultiblockInfoRecipeFocusShower.class::isInstance)) {
                focusSources.add(new MultiblockInfoRecipeFocusShower());
            }
        } catch (NoSuchFieldException | IllegalAccessException | SecurityException | UnsupportedOperationException e) {
            getLogger().error("Could not register GregTech's multiblock recipe focus with JEI", e);
        }
    }

    @SideOnly(Side.CLIENT)
    private void registerCatalystOverrides(IModRegistry registry, MetaTileEntity machine, ICategoryOverride override) {
        for (RecipeMap<?> recipeMap : override.getJEIRecipeMapCategoryOverrides()) {
            registerRecipeMapCatalyst(registry, recipeMap, machine);
        }
        for (String uid : override.getJEICategoryOverrides()) {
            registerMachineCatalyst(registry, machine, uid);
        }
    }

    @SideOnly(Side.CLIENT)
    private void registerRecipeMapCatalyst(IModRegistry registry, RecipeMap<?> recipeMap,
                                           MetaTileEntity metaTileEntity) {
        for (GTRecipeCategory category : recipeMap.getRecipesByCategory().keySet()) {
            if (PostUhvVisibility.isCategoryHidden(category.getUniqueID())) continue;
            RecipeMapCategory jeiCategory = RecipeMapCategory.getCategoryFor(category);
            if (jeiCategory != null) {
                registry.addRecipeCatalyst(metaTileEntity.getStackForm(), jeiCategory.getUid());
            }
        }

        if (recipeMap instanceof RecipeMapFurnace) {
            registerMachineCatalyst(registry, metaTileEntity, VanillaRecipeCategoryUid.SMELTING);
            return;
        }
        if (recipeMap.getSmallRecipeMap() != null) {
            registerMachineCatalyst(registry, metaTileEntity,
                    GTValues.MODID + "." + recipeMap.getSmallRecipeMap().unlocalizedName);
            return;
        }

        for (GTRecipeCategory category : recipeMap.getRecipesByCategory().keySet()) {
            if (PostUhvVisibility.isCategoryHidden(category.getUniqueID())) continue;
            RecipeMapCategory jeiCategory = RecipeMapCategory.getCategoryFor(category);
            // don't allow a Steam Machine to be a JEI tab icon
            if (jeiCategory != null && !(metaTileEntity instanceof SteamMetaTileEntity)) {
                jeiCategory.setIcon(CategoryIcon.resolve(category.getJEIIcon(), guiHelper,
                        metaTileEntity::getStackForm));
            }
        }
    }

    @SideOnly(Side.CLIENT)
    static final class CategoryIcon {

        private static final int SIZE = 18;

        static Object resolve(Object icon, IGuiHelper helper, Supplier<ItemStack> fallback) {
            if (icon instanceof UITexture texture) {
                return CompositeDrawable.startBuilder(SIZE, SIZE)
                        .then((minecraft, x, y) -> texture.draw(x, y, SIZE, SIZE))
                        .build();
            }
            if (icon instanceof TextureArea area) {
                return helper.drawableBuilder(area.imageLocation, 0, 0, SIZE, SIZE)
                        .setTextureSize(SIZE, SIZE)
                        .build();
            }
            if (icon == null || (icon instanceof ItemStack stack && PostUhvVisibility.isStackHidden(stack))) {
                return fallback.get();
            }
            return icon;
        }
    }
}
