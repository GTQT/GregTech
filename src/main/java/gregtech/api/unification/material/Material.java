package gregtech.api.unification.material;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.fluids.FluidBuilder;
import gregtech.api.fluids.FluidPressure;
import gregtech.api.fluids.FluidState;
import gregtech.api.fluids.FluidTemperature;
import gregtech.api.fluids.store.FluidStorageKey;
import gregtech.api.fluids.store.FluidStorageKeys;
import gregtech.api.unification.Element;
import gregtech.api.unification.Elements;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.info.MaterialFlag;
import gregtech.api.unification.material.info.MaterialFlags;
import gregtech.api.unification.material.info.MaterialIconSet;
import gregtech.api.unification.material.properties.BlastProperty;
import gregtech.api.unification.material.properties.DustProperty;
import gregtech.api.unification.material.properties.ExtraToolProperty;
import gregtech.api.unification.material.properties.FluidPipeProperties;
import gregtech.api.unification.material.properties.FluidProperty;
import gregtech.api.unification.material.properties.GemProperty;
import gregtech.api.unification.material.properties.HeatConductorProperties;
import gregtech.api.unification.material.properties.IMaterialProperty;
import gregtech.api.unification.material.properties.IngotProperty;
import gregtech.api.unification.material.properties.ItemPipeProperties;
import gregtech.api.unification.material.properties.MaterialProperties;
import gregtech.api.unification.material.properties.MaterialToolProperty;
import gregtech.api.unification.material.properties.MixProperty;
import gregtech.api.unification.material.properties.OpticalCableProperties;
import gregtech.api.unification.material.properties.OreProperty;
import gregtech.api.unification.material.properties.PolymerProperty;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.material.properties.RotorProperty;
import gregtech.api.unification.material.properties.WireProperties;
import gregtech.api.unification.material.properties.WoodProperty;
import gregtech.api.unification.material.registry.MaterialRegistry;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.unification.stack.MaterialStack;
import gregtech.api.util.ColorUtil;
import gregtech.api.util.FluidTooltipUtil;
import gregtech.api.util.GTUtility;
import gregtech.api.util.LocalizationUtils;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import com.google.common.base.Preconditions;
import com.google.common.collect.ImmutableList;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Range;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_BOLT_SCREW;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_DENSE;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_DOUBLE_PLATE;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_FINE_WIRE;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_FOIL;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_FRAME;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_GEAR;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_LONG_ROD;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_PLATE;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_RING;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_ROD;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_ROTOR;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_ROUND;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_SMALL_GEAR;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_SPRING;
import static gregtech.api.unification.material.info.MaterialFlags.GENERATE_SPRING_SMALL;

public class Material implements Comparable<Material> {

    /**
     * Basic Info of this Material.
     *
     * @see MaterialInfo
     */
    @NotNull
    private final MaterialInfo materialInfo;

    /**
     * Properties of this Material.
     *
     * @see MaterialProperties
     */
    @NotNull
    private final MaterialProperties properties;

    /**
     * Generation flags of this material
     *
     * @see MaterialFlags
     */
    @NotNull
    private final MaterialFlags flags;

    /**
     * Chemical formula of this material
     */
    private String chemicalFormula;
    /**
     * Tooltips of this material
     */
    private String tooltips;

    private Material(@NotNull MaterialInfo materialInfo, @NotNull MaterialProperties properties,
                     @NotNull MaterialFlags flags) {
        this.materialInfo = materialInfo;
        this.properties = properties;
        this.flags = flags;
        this.properties.setMaterial(this);
        registerMaterial();
    }

    // thou shall not call
    protected Material(@NotNull ResourceLocation resourceLocation) {
        materialInfo = new MaterialInfo(0, resourceLocation);
        materialInfo.iconSet = MaterialIconSet.DULL;
        properties = new MaterialProperties();
        flags = new MaterialFlags();
    }

    /**
     * Create a new {@link Material.Builder}.
     *
     * @param id               The MetaItemSubID for this Material. Must be unique to your mods material registry.
     * @param resourceLocation The ModId and Name of this Material. Will be formatted as "<modid>.material.<name>" for
     *                         the Translation Key.
     */
    @Contract("_, _ -> new")
    public static @NotNull Builder builder(int id, @NotNull ResourceLocation resourceLocation) {
        return new Builder(id, resourceLocation);
    }

    @NotNull
    private String calculateChemicalFormula() {
        return MaterialCalculationHelper.calculateChemicalFormula(
                this.chemicalFormula, materialInfo.element, materialInfo.componentList);
    }

    public String getChemicalFormula() {
        return chemicalFormula;
    }

    public Material setFormula(String formula) {
        return setFormula(formula, false);
    }

    public Material setFormula(String formula, boolean withFormatting) {
        this.chemicalFormula = MaterialCalculationHelper.formatFormula(formula, withFormatting);
        return this;
    }

    public String getTooltips() {
        return tooltips;
    }

    public Material setTooltips(String tooltips) {
        this.tooltips = tooltips;
        return this;
    }

    public Material setComponents(MaterialStack... components) {
        this.materialInfo.setComponents(components);
        this.chemicalFormula = null;
        this.chemicalFormula = calculateChemicalFormula();
        return this;
    }

    public ImmutableList<MaterialStack> getMaterialComponents() {
        return materialInfo.componentList;
    }

    public MaterialStack[] getMaterialComponentsCt() {
        return getMaterialComponents().toArray(new MaterialStack[0]);
    }

    protected void registerMaterial() {
        verifyMaterial();
        GregTechAPI.materialManager.getRegistry(getModid()).register(this);
    }

    public void addFlags(MaterialFlag... flags) {
        if (GregTechAPI.materialManager.canModifyMaterials()) {
            this.flags.addFlags(flags).verify(this);
        } else throw new IllegalStateException("Cannot add flag to material when registry is frozen!");
    }

    public void removeFlags(MaterialFlag... flags) {
        if (GregTechAPI.materialManager.canModifyMaterials()) {
            this.flags.removeFlags(flags).verify(this);
        } else throw new IllegalStateException("Cannot remove flag from material when registry is frozen!");
    }

    public void addFlags(String... names) {
        addFlags(Arrays.stream(names)
                .map(MaterialFlag::getByName)
                .filter(Objects::nonNull)
                .toArray(MaterialFlag[]::new));
    }

    public boolean hasFlag(MaterialFlag flag) {
        return flags.hasFlag(flag);
    }

    public boolean isElement() {
        return materialInfo.element != null;
    }

    @Nullable
    public Element getElement() {
        return materialInfo.element;
    }

    public boolean hasFlags(MaterialFlag... flags) {
        return Arrays.stream(flags).allMatch(this::hasFlag);
    }

    public boolean hasAnyOfFlags(MaterialFlag... flags) {
        return Arrays.stream(flags).anyMatch(this::hasFlag);
    }

    public boolean hasFlags(List<MaterialFlag> flags) {
        return flags.stream().allMatch(this::hasFlag);
    }

    public boolean hasAnyOfFlags(List<MaterialFlag> flags) {
        return flags.stream().anyMatch(this::hasFlag);
    }

    protected void calculateDecompositionType() {
        if (!materialInfo.componentList.isEmpty() &&
                !hasFlag(MaterialFlags.DECOMPOSITION_BY_CENTRIFUGING) &&
                !hasFlag(MaterialFlags.DECOMPOSITION_BY_ELECTROLYZING) &&
                !hasFlag(MaterialFlags.DISABLE_DECOMPOSITION)) {
            // allow centrifuging of alloy materials only
            if (MaterialCalculationHelper.isAllIngotComponents(materialInfo.componentList)) {
                flags.addFlags(MaterialFlags.DECOMPOSITION_BY_CENTRIFUGING);
            } else {
                flags.addFlags(MaterialFlags.DECOMPOSITION_BY_ELECTROLYZING);
            }
        }
    }

    /**
     * Retrieves a fluid from the material. Attempts to retrieve with {@link FluidProperty#getPrimaryKey()},
     * {@link FluidStorageKeys#LIQUID} and {@link FluidStorageKeys#GAS}.
     *
     * @return the fluid
     * @see #getFluid(FluidStorageKey)
     */
    public Fluid getFluid() {
        FluidProperty prop = getProperty(PropertyKey.FLUID);
        if (prop == null) {
            throw new IllegalArgumentException("Material " + getResourceLocation() + " does not have a Fluid!");
        }

        List<FluidStorageKey> primaryKeys = prop.getPrimaryKeys();
        if (primaryKeys != null && !primaryKeys.isEmpty()) {
            Fluid fluid = prop.get(primaryKeys);
            if (fluid != null) return fluid;
        }

        Fluid fluid = getFluid(FluidStorageKeys.LIQUID);
        if (fluid != null) return fluid;

        return getFluid(FluidStorageKeys.GAS);
    }

    /**
     * @param key the key for the fluid
     * @return the fluid corresponding with the key
     */
    public Fluid getFluid(@NotNull FluidStorageKey key) {
        FluidProperty prop = getProperty(PropertyKey.FLUID);
        if (prop == null) {
            throw new IllegalArgumentException("Material " + getResourceLocation() + " does not have a Fluid!");
        }

        return prop.get(key);
    }

    /**
     * @param keys the keys for the fluid
     * @return the fluid corresponding with the keys
     */
    public Fluid getFluid(@NotNull List<@NotNull FluidStorageKey> keys) {
        FluidProperty prop = getProperty(PropertyKey.FLUID);
        if (prop == null) {
            throw new IllegalArgumentException("Material " + getResourceLocation() + " does not have a Fluid!");
        }

        return prop.get(keys);
    }

    /**
     * @param amount the amount the FluidStack should have
     * @return a FluidStack with the fluid and amount
     * @see #getFluid(FluidStorageKey, int)
     */
    public FluidStack getFluid(int amount) {
        return new FluidStack(getFluid(), amount);
    }

    /**
     *
     * @param key    the key for the fluid
     * @param amount the amount the FluidStack should have
     * @return a FluidStack with the fluid and amount
     */
    public FluidStack getFluid(@NotNull FluidStorageKey key, int amount) {
        return new FluidStack(getFluid(key), amount);
    }

    /**
     * @param keys   the keys for the fluid
     * @param amount the amount the FluidStack should have
     * @return a FluidStack with the fluid and amount
     */
    public FluidStack getFluid(@NotNull List<@NotNull FluidStorageKey> keys, int amount) {
        return new FluidStack(getFluid(keys), amount);
    }

    /**
     * Gets the item form of this material in the form of an {@link OrePrefix}
     *
     * @param prefix the ore prefix to use
     * @return an item stack of the ore prefix using this material
     */
    public @NotNull ItemStack getItemForm(@NotNull OrePrefix prefix) {
        return OreDictUnifier.get(prefix, this);
    }

    /**
     * Gets the item form of this material in the form of an {@link OrePrefix}
     *
     * @param prefix the ore prefix to use
     * @param count  the amount the ItemStack will have
     * @return an item stack of the ore prefix using this material
     */
    public @NotNull ItemStack getItemForm(@NotNull OrePrefix prefix, int count) {
        return OreDictUnifier.get(prefix, this, count);
    }

    public int getBlockHarvestLevel() {
        if (!hasProperty(PropertyKey.DUST)) {
            throw new IllegalArgumentException(
                    "Material " + getResourceLocation() + " does not have a harvest level! Is probably a Fluid");
        }
        int harvestLevel = getProperty(PropertyKey.DUST).getHarvestLevel();
        return harvestLevel > 0 ? harvestLevel - 1 : harvestLevel;
    }

    public int getToolHarvestLevel() {
        if (!hasProperty(PropertyKey.TOOL)) {
            throw new IllegalArgumentException("Material " + getResourceLocation() +
                    " does not have a tool harvest level! Is probably not a Tool Material");
        }
        return getProperty(PropertyKey.TOOL).getToolHarvestLevel();
    }

    public int getMaterialRGB() {
        return materialInfo.color;
    }

    public void setMaterialRGB(int materialRGB) {
        materialInfo.color = materialRGB;
    }

    public MaterialIconSet getMaterialIconSet() {
        return materialInfo.iconSet;
    }

    public void setMaterialIconSet(MaterialIconSet materialIconSet) {
        materialInfo.iconSet = materialIconSet;
    }

    public boolean isRadioactive() {
        if (materialInfo.element != null)
            return materialInfo.element.halfLifeSeconds >= 0;
        for (MaterialStack material : materialInfo.componentList)
            if (material.material.isRadioactive()) return true;
        return false;
    }

    public long getProtons() {
        if (materialInfo.element != null)
            return materialInfo.element.getProtons();
        return MaterialCalculationHelper.calculateWeightedAverage(
                materialInfo.componentList, Material::getProtons, Math.max(1, Elements.Tc.getProtons()));
    }

    public long getNeutrons() {
        if (materialInfo.element != null)
            return materialInfo.element.getNeutrons();
        return MaterialCalculationHelper.calculateWeightedAverage(
                materialInfo.componentList, Material::getNeutrons, Elements.Tc.getNeutrons());
    }

    public long getMass() {
        if (materialInfo.element != null)
            return materialInfo.element.getMass();
        return MaterialCalculationHelper.calculateWeightedAverage(
                materialInfo.componentList, Material::getMass, Elements.Tc.getMass());
    }

    public int getBlastTemperature() {
        BlastProperty prop = properties.getProperty(PropertyKey.BLAST);
        return prop == null ? 0 : prop.getBlastTemperature();
    }

    public int getWorkingTier() {
        return materialInfo.workingTier;
    }

    public void setWorkingTier(int workingTier) {
        MaterialCalculationHelper.validateWorkingTier(workingTier, materialInfo.resourceLocation);
        materialInfo.workingTier = workingTier;
    }

    public FluidStack getPlasma(int amount) {
        return getFluid(FluidStorageKeys.PLASMA, amount);
    }

    // TODO clean up the name-related methods
    @NotNull
    public String getName() {
        return getResourceLocation().getPath();
    }

    @NotNull
    public String getModid() {
        return getResourceLocation().getNamespace();
    }

    @NotNull
    public ResourceLocation getResourceLocation() {
        return materialInfo.resourceLocation;
    }

    public String toCamelCaseString() {
        return GTUtility.lowerUnderscoreToUpperCamel(toString());
    }

    public String getUnlocalizedName() {
        ResourceLocation location = getResourceLocation();
        return location.getNamespace() + ".material." + location.getPath();
    }

    @NotNull
    public String getRegistryName() {
        ResourceLocation location = getResourceLocation();
        return location.getNamespace() + ':' + location.getPath();
    }

    public String getLocalizedName() {
        return LocalizationUtils.format(getUnlocalizedName());
    }

    @Override
    public int compareTo(Material material) {
        return getName().compareTo(material.getName());
    }

    @Override
    public String toString() {
        return getName();
    }

    public int getId() {
        return materialInfo.metaItemSubId;
    }

    // must be named multiply for GroovyScript to allow `mat * quantity -> MaterialStack`
    public MaterialStack multiply(long amount) {
        return new MaterialStack(this, amount);
    }

    @NotNull
    public MaterialProperties getProperties() {
        return properties;
    }

    public <T extends IMaterialProperty> boolean hasProperty(PropertyKey<T> key) {
        return getProperty(key) != null;
    }

    public <T extends IMaterialProperty> T getProperty(PropertyKey<T> key) {
        return properties.getProperty(key);
    }

    public <T extends IMaterialProperty> void setProperty(PropertyKey<T> key, IMaterialProperty property) {
        if (!GregTechAPI.materialManager.canModifyMaterials()) {
            throw new IllegalStateException("Cannot set property on material when registry is frozen!");
        }
        properties.setProperty(key, property);
        properties.verify();
    }

    public void removeProperty(PropertyKey<?> key) {
        if (!GregTechAPI.materialManager.canModifyMaterials()) {
            throw new IllegalStateException("Cannot remove property from material when registry is frozen!");
        }
        properties.removeProperty(key);
    }

    public boolean isSolid() {
        return hasProperty(PropertyKey.INGOT) || hasProperty(PropertyKey.GEM);
    }

    public boolean hasFluid() {
        return hasProperty(PropertyKey.FLUID);
    }

    public void verifyMaterial() {
        properties.verify();
        flags.verify(this);
        this.chemicalFormula = calculateChemicalFormula();
        calculateDecompositionType();
    }

    @NotNull
    public MaterialRegistry getRegistry() {
        return GregTechAPI.materialManager.getRegistry(getModid());
    }

    public double getDecaysPerSecond() {
        if (!isRadioactive()) {
            return 0;
        }
        if (getElement() != null) {
            return MaterialCalculationHelper.calculateElementDecaysPerSecond(getElement().getHalfLiveSeconds());
        }
        return MaterialCalculationHelper.calculateCompoundDecaysPerSecond(getMaterialComponents());
    }

    /**
     * @since GTCEu 2.0.0
     */
    public static class Builder {

        private final MaterialInfo materialInfo;
        private final MaterialProperties properties;
        private final MaterialFlags flags;

        private final List<Consumer<Material>> postProcessors = new ArrayList<>(1);

        /*
         * The temporary list of components for this Material.
         */
        private List<MaterialStack> composition = new ArrayList<>();

        /*
         * Temporary value to use to determine how to calculate default RGB
         */
        private boolean averageRGB = false;

        /*
         * Pending fluid entry awaiting optional chained .temperature(...) / .pressure(...) modifiers
         */
        private @Nullable PendingFluid pendingFluid = null;

        /**
         * Constructs a {@link Material}. This Builder replaces the old constructors, and no longer uses a class
         * hierarchy, instead using a {@link MaterialProperties} system.
         *
         * @param id               The MetaItemSubID for this Material. Must be unique.
         * @param resourceLocation The ModId and Name of this Material. Will be formatted as "<modid>.material.<name>"
         *                         for the Translation Key.
         * @since GTCEu 2.0.0
         */
        public Builder(int id, @NotNull ResourceLocation resourceLocation) {
            MaterialCalculationHelper.validateMaterialName(resourceLocation);
            materialInfo = new MaterialInfo(id, resourceLocation);
            properties = new MaterialProperties();
            flags = new MaterialFlags();
        }

        /*
         * Material Types
         */

        /**
         * Add a {@link FluidProperty} to this Material.<br> Will be created as a {@link FluidStorageKeys#LIQUID}, with
         * standard {@link FluidBuilder} defaults.
         * <p>
         * Can be called multiple times to add multiple fluids.
         */
        public Builder fluid() {
            return fluid(FluidStorageKeys.LIQUID, new FluidBuilder());
        }

        /**
         * Add a {@link FluidProperty} to this Material.<br> Will be created with the specified state a with standard
         * {@link FluidBuilder} defaults.
         * <p>
         * Can be called multiple times to add multiple fluids.
         */
        public Builder fluid(@NotNull FluidStorageKey key, @NotNull FluidState state) {
            return fluid(key, new FluidBuilder().state(state));
        }

        /**
         * Add a {@link FluidProperty} to this Material.<br>
         * <p>
         * Can be called multiple times to add multiple fluids.
         */
        public Builder fluid(@NotNull FluidStorageKey key, @NotNull FluidBuilder builder) {
            return fluid(Collections.singletonList(key), builder);
        }

        /**
         * Add a {@link FluidProperty} to this Material using a composite list of keys.<br>
         * <p>
         * Can be called multiple times to add multiple fluids.
         */
        public Builder fluid(@NotNull List<@NotNull FluidStorageKey> keys, @NotNull FluidState state) {
            return fluid(keys, new FluidBuilder().state(state));
        }

        /**
         * Add a {@link FluidProperty} to this Material using a composite list of keys.<br>
         * <p>
         * Can be called multiple times to add multiple fluids.
         */
        public Builder fluid(@NotNull List<@NotNull FluidStorageKey> keys, @NotNull FluidBuilder builder) {
            if (builder == null) {
                throw new IllegalArgumentException("FluidBuilder cannot be null");
            }
            List<FluidStorageKey> normalized = FluidStorageKey.normalizeKeys(keys);
            flushPendingFluid();
            properties.ensureSet(PropertyKey.FLUID);
            pendingFluid = new PendingFluid(normalized, builder);
            return this;
        }

        /**
         * Assign an existing fluid to this material. Useful for things like Lava and Water where MC already has a fluid
         * to use, or for cross-mod compatibility.
         *
         * @param fluid The existing liquid
         */
        public Builder fluid(@NotNull Fluid fluid, @NotNull FluidStorageKey key, @NotNull FluidState state) {
            return fluid(fluid, Collections.singletonList(key), state, "null");
        }

        public Builder fluid(@NotNull Fluid fluid, @NotNull FluidStorageKey key, @NotNull FluidState state,
                             @NotNull String tooltip) {
            return fluid(fluid, Collections.singletonList(key), state, tooltip);
        }

        public Builder fluid(@NotNull Fluid fluid, @NotNull List<@NotNull FluidStorageKey> keys,
                             @NotNull FluidState state) {
            return fluid(fluid, keys, state, "null");
        }

        public Builder fluid(@NotNull Fluid fluid, @NotNull List<@NotNull FluidStorageKey> keys,
                             @NotNull FluidState state, @NotNull String tooltip) {
            if (fluid == null) {
                throw new IllegalArgumentException("Fluid cannot be null");
            }
            if (state == null) {
                throw new IllegalArgumentException("FluidState cannot be null");
            }
            if (tooltip == null) {
                throw new IllegalArgumentException("Tooltip cannot be null");
            }
            List<FluidStorageKey> normalized = FluidStorageKey.normalizeKeys(keys);
            flushPendingFluid();
            properties.ensureSet(PropertyKey.FLUID);
            pendingFluid = new PendingFluid(normalized, fluid, state, tooltip);
            return this;
        }

        /**
         * Attach a {@link FluidTemperature} key to the most recently started fluid registration.
         */
        public Builder temperature(@NotNull FluidTemperature temperature) {
            if (temperature == null) {
                throw new IllegalArgumentException("FluidTemperature cannot be null");
            }
            if (pendingFluid == null) {
                throw new IllegalStateException(
                        "Must call a fluid registration method (.fluid/.liquid/.gas/.plasma) before setting temperature/pressure");
            }
            pendingFluid.keys.removeIf(FluidTemperature::isTemperatureKey);
            pendingFluid.keys.add(temperature.getStorageKey());
            return this;
        }

        /**
         * Attach a {@link FluidPressure} key to the most recently started fluid registration.
         */
        public Builder pressure(@NotNull FluidPressure pressure) {
            if (pressure == null) {
                throw new IllegalArgumentException("FluidPressure cannot be null");
            }
            if (pendingFluid == null) {
                throw new IllegalStateException(
                        "Must call a fluid registration method (.fluid/.liquid/.gas/.plasma) before setting temperature/pressure");
            }
            pendingFluid.keys.removeIf(FluidPressure::isPressureKey);
            pendingFluid.keys.add(pressure.getStorageKey());
            return this;
        }

        private void flushPendingFluid() {
            if (pendingFluid == null) {
                return;
            }
            PendingFluid toFlush = pendingFluid;
            pendingFluid = null;
            properties.ensureSet(PropertyKey.FLUID);
            FluidProperty property = properties.getProperty(PropertyKey.FLUID);
            List<FluidStorageKey> normalized = FluidStorageKey.normalizeKeys(toFlush.keys);
            if (toFlush.existingFluid != null) {
                Fluid fluid = toFlush.existingFluid;
                FluidState state = toFlush.existingState;
                String tooltip = toFlush.existingTooltip;
                property.store(normalized, fluid);
                postProcessors.add(m -> FluidTooltipUtil.registerTooltip(fluid,
                        FluidTooltipUtil.createFluidTooltip(m, fluid, tooltip, state)));
            } else {
                property.enqueueRegistration(normalized, toFlush.builder);
            }
        }


        /**
         * Add a liquid for this material.
         *
         * @see #fluid(FluidStorageKey, FluidState)
         */
        public Builder liquid() {
            return fluid(FluidStorageKeys.LIQUID, FluidState.LIQUID);
        }

        /**
         * Add a liquid for this material.
         *
         * @see #fluid(FluidStorageKey, FluidState)
         */
        public Builder liquid(@NotNull FluidBuilder builder) {
            return fluid(FluidStorageKeys.LIQUID, builder.state(FluidState.LIQUID));
        }

        /**
         * Add a plasma for this material.
         *
         * @see #fluid(FluidStorageKey, FluidState)
         */
        public Builder plasma() {
            return fluid(FluidStorageKeys.PLASMA, FluidState.PLASMA);
        }

        /**
         * Add a plasma for this material.
         *
         * @see #fluid(FluidStorageKey, FluidState)
         */
        public Builder plasma(@NotNull FluidBuilder builder) {
            return fluid(FluidStorageKeys.PLASMA, builder.state(FluidState.PLASMA));
        }

        /**
         * Add a gas for this material.
         *
         * @see #fluid(FluidStorageKey, FluidState)
         */
        public Builder gas() {
            return fluid(FluidStorageKeys.GAS, FluidState.GAS);
        }

        /**
         * Add a gas for this material.
         *
         * @see #fluid(FluidStorageKey, FluidState)
         */
        public Builder gas(@NotNull FluidBuilder builder) {
            return fluid(FluidStorageKeys.GAS, builder.state(FluidState.GAS));
        }

        /**
         * Add a {@link DustProperty} to this Material.<br> Will be created with a Harvest Level of 2 and no Burn Time
         * (Furnace Fuel).
         *
         * @throws IllegalArgumentException If a {@link DustProperty} has already been added to this Material.
         */
        public Builder dust() {
            properties.ensureSet(PropertyKey.DUST);
            return this;
        }

        /**
         * Add a {@link DustProperty} to this Material.<br> Will be created with no Burn Time (Furnace Fuel).
         *
         * @param harvestLevel The Harvest Level of this block for Mining.<br> If this Material also has a
         *                     {@link MaterialToolProperty}, this value will also be used to determine the tool's Mining
         *                     Level.
         * @throws IllegalArgumentException If a {@link DustProperty} has already been added to this Material.
         */
        public Builder dust(int harvestLevel) {
            return dust(harvestLevel, 0);
        }

        /**
         * Add a {@link DustProperty} to this Material.
         *
         * @param harvestLevel The Harvest Level of this block for Mining.<br> If this Material also has a
         *                     {@link MaterialToolProperty}, this value will also be used to determine the tool's Mining
         *                     Level.
         * @param burnTime     The Burn Time (in ticks) of this Material as a Furnace Fuel.
         * @throws IllegalArgumentException If a {@link DustProperty} has already been added to this Material.
         */
        public Builder dust(int harvestLevel, int burnTime) {
            properties.setProperty(PropertyKey.DUST, new DustProperty(harvestLevel, burnTime));
            return this;
        }

        /**
         * Add a {@link WoodProperty} to this Material.<br> Will be created with a Harvest Level of 0 and a Burn Time of
         * 300 (Furnace Fuel).
         */
        public Builder wood() {
            return wood(0, 300);
        }

        /**
         * Add a {@link WoodProperty} to this Material.<br> Will be created with a Burn Time of 300 (Furnace Fuel).
         *
         * @param harvestLevel The Harvest Level of this block for Mining.<br> If this Material also has a
         *                     {@link MaterialToolProperty}, this value will also be used to determine the tool's Mining
         *                     Level.
         */
        public Builder wood(int harvestLevel) {
            return wood(harvestLevel, 300);
        }

        /**
         * Add a {@link WoodProperty} to this Material.
         *
         * @param harvestLevel The Harvest Level of this block for Mining.<br> If this Material also has a
         *                     {@link MaterialToolProperty}, this value will also be used to determine the tool's Mining
         *                     Level.
         * @param burnTime     The Burn Time (in ticks) of this Material as a Furnace Fuel.
         */
        public Builder wood(int harvestLevel, int burnTime) {
            properties.setProperty(PropertyKey.DUST, new DustProperty(harvestLevel, burnTime));
            properties.setProperty(PropertyKey.WOOD, new WoodProperty());
            return this;
        }

        /**
         * Add an {@link IngotProperty} to this Material.<br> Will be created with a Harvest Level of 2 and no Burn Time
         * (Furnace Fuel).<br> Will automatically add a {@link DustProperty} to this Material if it does not already
         * have one.
         *
         * @throws IllegalArgumentException If an {@link IngotProperty} has already been added to this Material.
         */
        public Builder ingot() {
            properties.ensureSet(PropertyKey.INGOT);
            this.flags.addFlags(GENERATE_SPRING, GENERATE_SPRING_SMALL, GENERATE_FOIL, GENERATE_DENSE,
                    GENERATE_FINE_WIRE, GENERATE_PLATE, GENERATE_DOUBLE_PLATE, GENERATE_ROD, GENERATE_LONG_ROD,
                    GENERATE_RING, GENERATE_ROUND, GENERATE_BOLT_SCREW, GENERATE_FRAME, GENERATE_GEAR,
                    GENERATE_SMALL_GEAR, GENERATE_ROTOR);
            return this;
        }

        /**
         * Add an {@link IngotProperty} to this Material.<br> Will be created with no Burn Time (Furnace Fuel).<br> Will
         * automatically add a {@link DustProperty} to this Material if it does not already have one.
         *
         * @param harvestLevel The Harvest Level of this block for Mining. 2 will make it require a iron tool.<br> If
         *                     this Material also has a {@link MaterialToolProperty}, this value will also be used to
         *                     determine the tool's Mining level (-1). So 2 will make the tool harvest diamonds.<br> If
         *                     this Material already had a Harvest Level defined, it will be overridden.
         * @throws IllegalArgumentException If an {@link IngotProperty} has already been added to this Material.
         */
        public Builder ingot(int harvestLevel) {
            return ingot(harvestLevel, 0);
        }

        /**
         * Add an {@link IngotProperty} to this Material.<br> Will automatically add a {@link DustProperty} to this
         * Material if it does not already have one.
         *
         * @param harvestLevel The Harvest Level of this block for Mining. 2 will make it require a iron tool.<br> If
         *                     this Material also has a {@link MaterialToolProperty}, this value will also be used to
         *                     determine the tool's Mining level (-1). So 2 will make the tool harvest diamonds.<br> If
         *                     this Material already had a Harvest Level defined, it will be overridden.
         * @param burnTime     The Burn Time (in ticks) of this Material as a Furnace Fuel.<br> If this Material already
         *                     had a Burn Time defined, it will be overridden.
         * @throws IllegalArgumentException If an {@link IngotProperty} has already been added to this Material.
         */
        public Builder ingot(int harvestLevel, int burnTime) {
            DustProperty prop = properties.getProperty(PropertyKey.DUST);
            if (prop == null) dust(harvestLevel, burnTime);
            else {
                if (prop.getHarvestLevel() == 2) prop.setHarvestLevel(harvestLevel);
                if (prop.getBurnTime() == 0) prop.setBurnTime(burnTime);
            }
            properties.ensureSet(PropertyKey.INGOT);
            this.flags.addFlags(GENERATE_SPRING, GENERATE_SPRING_SMALL, GENERATE_FOIL, GENERATE_DENSE,
                    GENERATE_FINE_WIRE, GENERATE_PLATE, GENERATE_DOUBLE_PLATE, GENERATE_ROD, GENERATE_LONG_ROD,
                    GENERATE_RING, GENERATE_ROUND, GENERATE_BOLT_SCREW, GENERATE_FRAME, GENERATE_GEAR,
                    GENERATE_SMALL_GEAR, GENERATE_ROTOR);
            return this;
        }

        /**
         * Add a {@link GemProperty} to this Material.<br> Will be created with a Harvest Level of 2 and no Burn Time
         * (Furnace Fuel).<br> Will automatically add a {@link DustProperty} to this Material if it does not already
         * have one.
         *
         * @throws IllegalArgumentException If a {@link GemProperty} has already been added to this Material.
         */
        public Builder gem() {
            properties.ensureSet(PropertyKey.GEM);
            return this;
        }

        /**
         * Add a {@link GemProperty} to this Material.<br> Will be created with no Burn Time (Furnace Fuel).<br> Will
         * automatically add a {@link DustProperty} to this Material if it does not already have one.
         *
         * @param harvestLevel The Harvest Level of this block for Mining.<br> If this Material also has a
         *                     {@link MaterialToolProperty}, this value will also be used to determine the tool's Mining
         *                     level.<br> If this Material already had a Harvest Level defined, it will be overridden.
         * @throws IllegalArgumentException If a {@link GemProperty} has already been added to this Material.
         */
        public Builder gem(int harvestLevel) {
            return gem(harvestLevel, 0);
        }

        /**
         * Add a {@link GemProperty} to this Material.<br> Will automatically add a {@link DustProperty} to this
         * Material if it does not already have one.
         *
         * @param harvestLevel The Harvest Level of this block for Mining.<br> If this Material also has a
         *                     {@link MaterialToolProperty}, this value will also be used to determine the tool's Mining
         *                     level.<br> If this Material already had a Harvest Level defined, it will be overridden.
         * @param burnTime     The Burn Time (in ticks) of this Material as a Furnace Fuel.<br> If this Material already
         *                     had a Burn Time defined, it will be overridden.
         */
        public Builder gem(int harvestLevel, int burnTime) {
            DustProperty prop = properties.getProperty(PropertyKey.DUST);
            if (prop == null) dust(harvestLevel, burnTime);
            else {
                if (prop.getHarvestLevel() == 2) prop.setHarvestLevel(harvestLevel);
                if (prop.getBurnTime() == 0) prop.setBurnTime(burnTime);
            }
            properties.ensureSet(PropertyKey.GEM);
            return this;
        }

        /**
         * Add a {@link PolymerProperty} to this Material.<br> Will be created with a Harvest Level of 2 and no Burn
         * Time (Furnace Fuel).<br> Will automatically add a {@link DustProperty} to this Material if it does not
         * already have one.
         *
         * @throws IllegalArgumentException If an {@link PolymerProperty} has already been added to this Material.
         */
        public Builder polymer() {
            properties.ensureSet(PropertyKey.POLYMER);
            return this;
        }

        /**
         * Add a {@link PolymerProperty} to this Material.<br> Will automatically add a {@link DustProperty} to this
         * Material if it does not already have one. Will have a burn time of 0
         *
         * @param harvestLevel The Harvest Level of this block for Mining.<br> If this Material also has a
         *                     {@link MaterialToolProperty}, this value will also be used to determine the tool's Mining
         *                     level.<br> If this Material already had a Harvest Level defined, it will be overridden.
         * @throws IllegalArgumentException If an {@link PolymerProperty} has already been added to this Material.
         */
        public Builder polymer(int harvestLevel) {
            DustProperty prop = properties.getProperty(PropertyKey.DUST);
            if (prop == null) dust(harvestLevel, 0);
            else if (prop.getHarvestLevel() == 2) prop.setHarvestLevel(harvestLevel);
            properties.ensureSet(PropertyKey.POLYMER);
            return this;
        }

        public Builder burnTime(int burnTime) {
            DustProperty prop = properties.getProperty(PropertyKey.DUST);
            if (prop == null) {
                dust();
                prop = properties.getProperty(PropertyKey.DUST);
            }
            prop.setBurnTime(burnTime);
            return this;
        }

        /**
         * Set the Color of this Material.<br> Defaults to 0xFFFFFF unless {@link Builder#colorAverage()} was called,
         * where it will be a weighted average of the components of the Material.
         *
         * @param color The RGB-formatted Color.
         */
        public Builder color(int color) {
            this.materialInfo.color = color;
            return this;
        }

        /**
         * Set the color of this Material. Defaults to 0xFFFFFF unless {@link Builder#colorAverage()} was called, where
         * it will be a weighted average of the components of the Material.
         *
         * @param r the red component of the color
         * @param g the green component of the color
         * @param b the blue component of the color
         */
        public Builder color(@Range(from = 0, to = 255) int r, @Range(from = 0, to = 255) int g,
                             @Range(from = 0, to = 255) int b) {
            return color(ColorUtil.combineRGB(r, g, b));
        }

        public Builder colorAverage() {
            this.averageRGB = true;
            return this;
        }

        /**
         * Set the {@link MaterialIconSet} of this Material.<br> Defaults vary depending on if the Material has a:<br>
         * <ul>
         * <li>{@link GemProperty}, it will default to {@link MaterialIconSet#GEM_VERTICAL}
         * <li>{@link IngotProperty} or {@link DustProperty}, it will default to {@link MaterialIconSet#DULL}
         * <li>{@link FluidProperty}, it will default to {@link MaterialIconSet#FLUID}
         * </ul>
         * Default will be determined by first-found Property in this order, unless specified.
         *
         * @param iconSet The {@link MaterialIconSet} of this Material.
         */
        public Builder iconSet(MaterialIconSet iconSet) {
            materialInfo.iconSet = iconSet;
            return this;
        }

        public Builder components(Object... components) {
            Preconditions.checkArgument(
                    components.length % 2 == 0,
                    "Material Components list malformed!");

            for (int i = 0; i < components.length; i += 2) {
                if (!(components[i] instanceof Material)) {
                    throw new IllegalArgumentException(
                            "Material in Components List is invalid for Material " + this.materialInfo.resourceLocation);
                }
                if (!(components[i + 1] instanceof Number)) {
                    throw new IllegalArgumentException(
                            "Component amount is invalid for Material " + this.materialInfo.resourceLocation);
                }
                composition.add(new MaterialStack(
                        (Material) components[i],
                        ((Number) components[i + 1]).longValue()));
            }
            return this;
        }

        public Builder components(MaterialStack... components) {
            composition = new ArrayList<>(Arrays.asList(components));
            return this;
        }

        public Builder components(ImmutableList<MaterialStack> components) {
            composition = new ArrayList<>(components);
            return this;
        }

        /**
         * Add {@link MaterialFlags} to this Material.<br> Dependent Flags (for example,
         * {@link MaterialFlags#GENERATE_LONG_ROD} requiring {@link MaterialFlags#GENERATE_ROD}) will be automatically
         * applied.
         */
        public Builder flags(MaterialFlag... flags) {
            this.flags.addFlags(flags);
            return this;
        }

        /**
         * Add {@link MaterialFlags} to this Material.<br> Dependent Flags (for example,
         * {@link MaterialFlags#GENERATE_LONG_ROD} requiring {@link MaterialFlags#GENERATE_ROD}) will be automatically
         * applied.
         *
         * @param f1 A {@link Collection} of {@link MaterialFlag}. Provided this way for easy Flag presets to be
         *           applied.
         * @param f2 An Array of {@link MaterialFlag}. If no {@link Collection} is required, use
         *           {@link Builder#flags(MaterialFlag...)}.
         */
        public Builder flags(Collection<MaterialFlag> f1, MaterialFlag... f2) {
            this.flags.addFlags(f1.toArray(new MaterialFlag[0]));
            this.flags.addFlags(f2);
            return this;
        }

        public Builder element(Element element) {
            if (properties.hasProperty(PropertyKey.INGOT) || properties.hasProperty(PropertyKey.DUST))
                properties.ensureSet(PropertyKey.ORE);
            this.materialInfo.element = element;
            return this;
        }

        /**
         * Replaced the old toolStats methods which took many parameters. Use {@link MaterialToolProperty.Builder}
         * instead to create a Tool Property.
         */
        public Builder toolStats(MaterialToolProperty materialToolProperty) {
            properties.setProperty(PropertyKey.TOOL, materialToolProperty);
            return this;
        }

        /**
         * Use {@link ExtraToolProperty.Builder} to create a Tool Property Override.
         */
        public Builder overrideToolStats(String toolId, ExtraToolProperty.OverrideToolProperty toolProperty) {
            properties.ensureSet(PropertyKey.EXTRATOOL);
            properties.getProperty(PropertyKey.EXTRATOOL).setOverrideProperty(toolId, toolProperty);
            return this;
        }

        public Builder rotorStats(float speed, float damage, int durability) {
            properties.setProperty(PropertyKey.ROTOR, new RotorProperty(speed, damage, durability));
            return this;
        }

        public Builder blast(int temp) {
            properties.setProperty(PropertyKey.BLAST, new BlastProperty(temp));
            return this;
        }

        public Builder blast(int temp, BlastProperty.GasTier gasTier) {
            properties.setProperty(PropertyKey.BLAST, new BlastProperty(temp, gasTier));
            return this;
        }

        public Builder blast(UnaryOperator<BlastProperty.Builder> b) {
            properties.setProperty(PropertyKey.BLAST, b.apply(new BlastProperty.Builder()).build());
            return this;
        }

        public Builder mix() {
            properties.setProperty(PropertyKey.MIX, new MixProperty());
            return this;
        }

        public Builder mix(int eutOverride, int durationOverride) {
            properties.setProperty(PropertyKey.MIX, new MixProperty(eutOverride, durationOverride));
            return this;
        }

        public Builder mix(int circuit) {
            properties.setProperty(PropertyKey.MIX, new MixProperty(circuit));
            return this;
        }

        public Builder mix(int eutOverride, int durationOverride, int circuit) {
            properties.setProperty(PropertyKey.MIX, new MixProperty(eutOverride, durationOverride, circuit));
            return this;
        }

        public Builder ore() {
            properties.ensureSet(PropertyKey.ORE);
            return this;
        }

        public Builder ore(boolean emissive) {
            properties.setProperty(PropertyKey.ORE, new OreProperty(1, 1, emissive));
            return this;
        }

        public Builder ore(int oreMultiplier, int byproductMultiplier) {
            properties.setProperty(PropertyKey.ORE, new OreProperty(oreMultiplier, byproductMultiplier));
            return this;
        }

        public Builder ore(int oreMultiplier, int byproductMultiplier, boolean emissive) {
            properties.setProperty(PropertyKey.ORE, new OreProperty(oreMultiplier, byproductMultiplier, emissive));
            return this;
        }

        public Builder washedIn(Material m) {
            properties.ensureSet(PropertyKey.ORE);
            properties.getProperty(PropertyKey.ORE).setWashedIn(m);
            return this;
        }

        public Builder washedIn(Material m, int washedAmount) {
            properties.ensureSet(PropertyKey.ORE);
            properties.getProperty(PropertyKey.ORE).setWashedIn(m, washedAmount);
            return this;
        }

        public Builder separatedInto(Material... m) {
            properties.ensureSet(PropertyKey.ORE);
            properties.getProperty(PropertyKey.ORE).setSeparatedInto(m);
            return this;
        }

        public Builder oreSmeltInto(Material m) {
            properties.ensureSet(PropertyKey.ORE);
            properties.getProperty(PropertyKey.ORE).setDirectSmeltResult(m);
            return this;
        }

        public Builder polarizesInto(Material m) {
            properties.ensureSet(PropertyKey.INGOT);
            properties.getProperty(PropertyKey.INGOT).setMagneticMaterial(m);
            return this;
        }

        public Builder arcSmeltInto(Material m) {
            properties.ensureSet(PropertyKey.INGOT);
            properties.getProperty(PropertyKey.INGOT).setArcSmeltingInto(m);
            return this;
        }

        public Builder macerateInto(Material m) {
            properties.ensureSet(PropertyKey.INGOT);
            properties.getProperty(PropertyKey.INGOT).setMacerateInto(m);
            return this;
        }

        public Builder ingotSmeltInto(Material m) {
            properties.ensureSet(PropertyKey.INGOT);
            properties.getProperty(PropertyKey.INGOT).setSmeltingInto(m);
            return this;
        }

        public Builder addOreByproducts(Material... byproducts) {
            properties.ensureSet(PropertyKey.ORE);
            properties.getProperty(PropertyKey.ORE).addOreByProducts(byproducts);
            return this;
        }

        public Builder cableProperties(long voltage, int amperage, int loss) {
            cableProperties(voltage, amperage, loss, false);
            return this;
        }

        public Builder cableProperties(long voltage, int amperage, int loss, boolean isSuperCon) {
            properties.setProperty(PropertyKey.WIRE, new WireProperties(voltage, amperage, loss, isSuperCon));
            return this;
        }

        public Builder cableProperties(long voltage, int amperage, int loss, boolean isSuperCon,
                                       int criticalTemperature) {
            properties.setProperty(PropertyKey.WIRE,
                    new WireProperties(voltage, amperage, loss, isSuperCon, criticalTemperature));
            return this;
        }

        public Builder heatConductorProperties(int maxTemperature, int heatTransferRate, float heatLossPerBlock) {
            properties.setProperty(PropertyKey.HEAT_CONDUCTOR,
                    new HeatConductorProperties(maxTemperature, heatTransferRate, heatLossPerBlock));
            return this;
        }

        /**
         * Marks this material as usable for optical cables.
         *
         * @param maxCWUt       how much CWU/t a single cable of this material can forward
         * @param decayDistance how many blocks a signal travels before it loses all carried information
         */
        public Builder opticalCableProperties(int maxCWUt, int decayDistance) {
            properties.setProperty(PropertyKey.OPTICAL_CABLE, new OpticalCableProperties(maxCWUt, decayDistance));
            return this;
        }

        public Builder fluidPipeProperties(int maxTemp, int throughput, boolean gasProof) {
            return fluidPipeProperties(maxTemp, throughput, gasProof, false, false, false);
        }

        public Builder fluidPipeProperties(int maxTemp, int throughput, boolean gasProof, boolean acidProof,
                                           boolean cryoProof, boolean plasmaProof) {
            return fluidPipeProperties(maxTemp, throughput, gasProof, acidProof, cryoProof, plasmaProof, false);
        }

        public Builder fluidPipeProperties(int maxTemp, int throughput, boolean gasProof, boolean acidProof,
                                           boolean cryoProof, boolean plasmaProof, boolean baseProof) {
            properties.setProperty(PropertyKey.FLUID_PIPE,
                    new FluidPipeProperties(maxTemp, throughput, gasProof, acidProof, cryoProof, plasmaProof, baseProof,
                            1));
            return this;
        }

        public Builder itemPipeProperties(int priority, float stacksPerSec) {
            properties.setProperty(PropertyKey.ITEM_PIPE, new ItemPipeProperties(priority, stacksPerSec));
            return this;
        }

        // TODO Clean this up post 2.5 release
        @Deprecated
        public Builder addDefaultEnchant(Enchantment enchant, int level) {
            if (!properties.hasProperty(PropertyKey.TOOL)) // cannot assign default here
                throw new IllegalArgumentException("Material cannot have an Enchant without Tools!");
            properties.getProperty(PropertyKey.TOOL).addEnchantmentForTools(enchant, level);
            return this;
        }

        /**
         * Sets the tier for "working" recipes to require, such as extruding, bending, etc.
         *
         * @param tier The tier. Defaults to {@link GTValues#LV} if unset, though some recipes may still vary (such as
         *             Extruder recipes or Dense Plates).
         */
        public Builder workingTier(int tier) {
            MaterialCalculationHelper.validateWorkingTier(tier, materialInfo.resourceLocation);
            materialInfo.workingTier = tier;
            return this;
        }

        public Material build() {
            flushPendingFluid();
            materialInfo.componentList = ImmutableList.copyOf(composition);
            materialInfo.verifyInfo(properties, averageRGB);
            Material m = new Material(materialInfo, properties, flags);
            if (!postProcessors.isEmpty()) postProcessors.forEach(p -> p.accept(m));
            return m;
        }

        private static final class PendingFluid {

            private final List<FluidStorageKey> keys;
            private final @Nullable FluidBuilder builder;
            private final @Nullable Fluid existingFluid;
            private final @Nullable FluidState existingState;
            private final @Nullable String existingTooltip;

            private PendingFluid(@NotNull List<FluidStorageKey> keys, @NotNull FluidBuilder builder) {
                this.keys = new ArrayList<>(keys);
                this.builder = builder;
                this.existingFluid = null;
                this.existingState = null;
                this.existingTooltip = null;
            }

            private PendingFluid(@NotNull List<FluidStorageKey> keys, @NotNull Fluid existingFluid,
                                 @NotNull FluidState existingState, @NotNull String existingTooltip) {
                this.keys = new ArrayList<>(keys);
                this.builder = null;
                this.existingFluid = existingFluid;
                this.existingState = existingState;
                this.existingTooltip = existingTooltip;
            }
        }
    }

    /**
     * Holds the basic info for a Material, like the name, color, id, etc..
     */
    private static class MaterialInfo {

        /**
         * The modid and unlocalized name of this Material.
         * <p>
         * Required.
         */
        private final ResourceLocation resourceLocation;

        /**
         * The MetaItem ID of this Material.
         * <p>
         * Required.
         */
        private final int metaItemSubId;

        /**
         * The color of this Material.
         * <p>
         * Default: 0xFFFFFF if no Components, otherwise it will be the average of Components.
         */
        private int color = -1;

        /**
         * The IconSet of this Material.
         * <p>
         * Default: - GEM_VERTICAL if it has GemProperty. - DULL if has DustProperty or IngotProperty. - FLUID if only
         * has FluidProperty.
         */
        private MaterialIconSet iconSet;

        /**
         * The components of this Material.
         * <p>
         * Default: none.
         */
        private ImmutableList<MaterialStack> componentList = ImmutableList.of();

        /**
         * The Element of this Material, if it is a direct Element.
         * <p>
         * Default: none.
         */
        private Element element;

        /**
         * The tier for "working" recipes to require, such as extruding, bending, etc.
         * <p>
         * Default: {@link GTValues#LV}, though some recipes may still vary (such as Dense Plates being MV).
         */
        private int workingTier = GTValues.LV;

        private MaterialInfo(int metaItemSubId, @NotNull ResourceLocation resourceLocation) {
            this.metaItemSubId = metaItemSubId;
            MaterialCalculationHelper.validateMaterialName(resourceLocation);
            this.resourceLocation = resourceLocation;
        }

        private void verifyInfo(MaterialProperties p, boolean averageRGB) {
            // Verify IconSet
            if (iconSet == null) {
                if (p.hasProperty(PropertyKey.GEM)) {
                    iconSet = MaterialIconSet.GEM_VERTICAL;
                } else if (p.hasProperty(PropertyKey.DUST) || p.hasProperty(PropertyKey.INGOT) ||
                        p.hasProperty(PropertyKey.POLYMER)) {
                    iconSet = MaterialIconSet.DULL;
                } else if (p.hasProperty(PropertyKey.FLUID)) {
                    iconSet = MaterialIconSet.FLUID;
                } else {
                    iconSet = MaterialIconSet.DULL;
                }
            }

            // Verify MaterialRGB
            if (color == -1) {
                if (!averageRGB || componentList.isEmpty())
                    color = MaterialCalculationHelper.DEFAULT_RGB;
                else {
                    color = MaterialCalculationHelper.calculateAverageRGB(componentList);
                }
            }
        }

        public MaterialInfo setComponents(MaterialStack... components) {
            this.componentList = ImmutableList.copyOf(Arrays.asList(components));
            return this;
        }
    }
}
