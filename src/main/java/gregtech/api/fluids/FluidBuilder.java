package gregtech.api.fluids;

import gregtech.api.fluids.attribute.AttributedFluid;
import gregtech.api.fluids.attribute.FluidAttribute;
import gregtech.api.fluids.store.FluidStorageKey;
import gregtech.api.unification.FluidUnifier;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.info.MaterialFlags;
import gregtech.api.unification.material.properties.BlastProperty;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.util.FluidTooltipUtil;
import gregtech.api.util.GTLog;
import gregtech.api.util.GTUtility;
import gregtech.api.util.Mods;

import net.minecraft.block.material.MaterialLiquid;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.BlockFluidBase;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

import com.google.common.base.Preconditions;
import io.github.drmanganese.topaddons.reference.Colors;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

public class FluidBuilder {

    private static final int INFER_TEMPERATURE = -1;
    private static final int INFER_COLOR = 0xFFFFFFFF;
    private static final int INFER_DENSITY = -1;
    private static final int INFER_LUMINOSITY = -1;
    private static final int INFER_VISCOSITY = -1;

    private String name = null;
    private String translationKey = null;
    private String tooltip = "null";

    private final Collection<FluidAttribute> attributes = new ArrayList<>();

    private FluidState state = null;
    private int temperature = INFER_TEMPERATURE;
    private int color = INFER_COLOR;
    private boolean isColorEnabled = true;
    private int density = INFER_DENSITY;
    private int luminosity = INFER_LUMINOSITY;
    private int viscosity = INFER_VISCOSITY;

    private ResourceLocation still = null;
    private ResourceLocation flowing = null;
    private boolean hasCustomStill = false;
    private boolean hasCustomFlowing = false;

    private boolean hasFluidBlock = false;
    private boolean hasBucket = true;
    private String alternativeName = null;

    public FluidBuilder() {}

    /**
     * @param name the name of the fluid
     * @return this
     */
    public @NotNull FluidBuilder name(@NotNull String name) {
        this.name = name;
        return this;
    }

    /**
     * @param translationKey the translation key of the fluid
     * @return this
     */
    public @NotNull FluidBuilder translation(@NotNull String translationKey) {
        this.translationKey = translationKey;
        return this;
    }

    /**
     * @param tooltip the tooltip of the fluid
     * @return this
     */
    public @NotNull FluidBuilder tooltip(@NotNull String tooltip) {
        this.tooltip = tooltip;
        return this;
    }

    /**
     * @param state the fluid's state of matter
     * @return this
     */
    public @NotNull FluidBuilder state(@NotNull FluidState state) {
        this.state = state;
        return this;
    }

    /**
     * @param temperature the temperature of the fluid in Kelvin
     * @return this;
     */
    public @NotNull FluidBuilder temperature(int temperature) {
        Preconditions.checkArgument(temperature > 0, "temperature must be > 0");
        this.temperature = temperature;
        return this;
    }

    /**
     * The color may be in either {@code RGB} or {@code ARGB} format.
     * RGB format will assume an alpha of {@code 0xFF}.
     *
     * @param color the color
     * @return this
     */
    public @NotNull FluidBuilder color(int color) {
        this.color = GTUtility.convertRGBtoARGB(color);
        if (this.color == INFER_COLOR) {
            return disableColor();
        }
        return this;
    }

    /**
     * Disables coloring the fluid. A color should still be specified.
     *
     * @return this
     */
    public @NotNull FluidBuilder disableColor() {
        this.isColorEnabled = false;
        return this;
    }

    /**
     * @param mcDensity the density in MC's units
     * @return this
     */
    public @NotNull FluidBuilder density(int mcDensity) {
        this.density = mcDensity;
        return this;
    }

    /**
     * @param density the density in g/cm^3
     * @return this
     */
    public @NotNull FluidBuilder density(double density) {
        return density(convertToMCDensity(density));
    }

    /**
     * Converts a density value in g/cm^3 to an MC fluid density by comparison to air's density.
     * 
     * @param density the density to convert
     * @return the MC integer density
     */
    private static int convertToMCDensity(double density) {
        return FluidPropertyHelper.convertToMCDensity(density);
    }

    /**
     * @param luminosity of the fluid from [0, 16)
     * @return this
     */
    public @NotNull FluidBuilder luminosity(int luminosity) {
        Preconditions.checkArgument(luminosity >= 0 && luminosity < 16, "luminosity must be >= 0 and < 16");
        this.luminosity = luminosity;
        return this;
    }

    /**
     * @param mcViscosity the MC viscosity of the fluid
     * @return this
     */
    public @NotNull FluidBuilder viscosity(int mcViscosity) {
        Preconditions.checkArgument(mcViscosity >= 0, "viscosity must be >= 0");
        this.viscosity = mcViscosity;
        return this;
    }

    /**
     * @param viscosity the viscosity of the fluid in Poise
     * @return this
     */
    public @NotNull FluidBuilder viscosity(double viscosity) {
        return viscosity(convertViscosity(viscosity));
    }

    /**
     * Converts viscosity in Poise to MC viscosity
     * 
     * @param viscosity the viscosity to convert
     * @return the converted value
     */
    private static int convertViscosity(double viscosity) {
        return FluidPropertyHelper.convertViscosity(viscosity);
    }

    /**
     * @param attribute the attribute to add
     * @return this
     */
    public @NotNull FluidBuilder attribute(@NotNull FluidAttribute attribute) {
        this.attributes.add(attribute);
        return this;
    }

    /**
     * @param attributes the attributes to add
     * @return this
     */
    public @NotNull FluidBuilder attributes(@NotNull FluidAttribute @NotNull... attributes) {
        Collections.addAll(this.attributes, attributes);
        return this;
    }

    /**
     * @param name Alternative registry name for this fluid to look for
     * @return this
     */
    public @NotNull FluidBuilder alternativeName(@NotNull String name) {
        this.alternativeName = name;
        return this;
    }

    /**
     * Mark this fluid as having a custom still texture
     * 
     * @return this
     */
    public @NotNull FluidBuilder customStill() {
        this.hasCustomStill = true;
        this.isColorEnabled = false;
        return this;
    }

    /**
     * Mark this fluid as having a custom flowing texture
     * 
     * @return this
     */
    public @NotNull FluidBuilder customFlow() {
        this.hasCustomFlowing = true;
        this.isColorEnabled = false;
        return this;
    }

    /**
     * @param hasCustomStill   if the fluid has a custom still texture
     * @param hasCustomFlowing if the fluid has a custom flowing texture
     * @return this
     */
    public @NotNull FluidBuilder textures(boolean hasCustomStill, boolean hasCustomFlowing) {
        this.hasCustomStill = hasCustomStill;
        this.hasCustomFlowing = hasCustomFlowing;
        this.isColorEnabled = false;
        return this;
    }

    /**
     * Generate a fluid block for the fluid
     *
     * @return this
     */
    public @NotNull FluidBuilder block() {
        this.hasFluidBlock = true;
        return this;
    }

    /**
     * Disables the auto-generated fluid bucket for the fluid
     *
     * @return this
     */
    public @NotNull FluidBuilder disableBucket() {
        this.hasBucket = false;
        return this;
    }

    public @NotNull Fluid build(@NotNull String modid, @Nullable Material material, @Nullable FluidStorageKey key) {
        return buildInternal(modid, material, key != null ? Collections.singletonList(key) : null);
    }

    public @NotNull Fluid buildWithKeys(@NotNull String modid, @Nullable Material material,
                                        @Nullable List<@NotNull FluidStorageKey> keys) {
        return buildInternal(modid, material, keys != null ? FluidStorageKey.normalizeKeys(keys) : null);
    }

    private @NotNull Fluid buildInternal(@NotNull String modid, @Nullable Material material,
                                         @Nullable List<FluidStorageKey> keys) {
        determineName(material, keys);
        determineTextures(material, keys, modid);

        if (name == null) {
            throw new IllegalStateException("Could not determine fluid name");
        }

        state = FluidPropertyHelper.resolveState(state,
                keys != null ? FluidStorageKey.getDefaultFluidState(keys) : null);

        // try to find an already registered fluid that we can use instead of a new one
        Fluid fluid = FluidRegistry.getFluid(name);
        if (fluid == null && alternativeName != null) {
            // try to use alternative fluid name if needed
            fluid = FluidRegistry.getFluid(alternativeName);
        }

        boolean needsRegistration = false;
        if (fluid == null) {
            needsRegistration = true;
            if (material == null) {
                fluid = new GTFluid(name, still, flowing, state);
            } else if (keys != null && !keys.isEmpty()) {
                if (translationKey != null) {
                    fluid = new GTFluid.GTMaterialFluid(name, still, flowing, state, translationKey, material);
                } else if (keys.size() == 1) {
                    fluid = new GTFluid.GTMaterialFluid(name, still, flowing, state,
                            keys.get(0).getTranslationKeyFor(material), material);
                } else {
                    fluid = new GTFluid.GTMaterialFluid(name, still, flowing, state, material,
                            FluidStorageKey.getTranslationKeysFor(keys, material));
                }
            } else {
                throw new IllegalArgumentException("Fluids with materials must have a FluidStorageKey");
            }
        }

        if (fluid instanceof AttributedFluid attrFluid) {
            attributes.forEach(attrFluid::addAttribute);
        } else if (!attributes.isEmpty()) {
            GTLog.logger
                    .warn("Unable to set Fluid Attributes for Fluid {}, as it is owned by another mod! Skipping...",
                            fluid.getName());
        }

        determineTemperature(material);
        fluid.setTemperature(temperature);

        determineColor(material);
        if (isColorEnabled) {
            fluid.setColor(color);
        }

        determineDensity();
        fluid.setDensity(density);

        determineLuminosity(material);
        fluid.setLuminosity(luminosity);

        determineViscosity(material);
        fluid.setViscosity(viscosity);

        if (needsRegistration) {
            GTFluidRegistration.INSTANCE.registerFluid(fluid, modid, hasBucket);
        } else if (hasBucket) {
            // In case it didn't have it before, but now it does
            FluidRegistry.addBucketForFluid(fluid);
        }

        if (material != null) {
            FluidUnifier.registerFluid(fluid, material);
        }

        FluidTooltipUtil.registerTooltip(fluid, FluidTooltipUtil.createFluidTooltip(material, fluid, tooltip ,state));

        if (hasFluidBlock) {
            if (fluid.getBlock() == null) {
                GTFluidBlock block;
                if (material == null) {
                    MaterialLiquid materialLiquid = new GTFluidMaterial(GTUtility.getMapColor(color), false);
                    block = new GTFluidBlock(fluid, materialLiquid, false, false, false);
                } else {
                    MaterialLiquid materialLiquid = new GTFluidMaterial(GTUtility.getMapColor(color),
                            material.hasFlag(MaterialFlags.STICKY));
                    block = new GTFluidBlock(fluid, materialLiquid, material);
                }
                block.setRegistryName(modid, "fluid." + name);
                GTFluidRegistration.INSTANCE.registerFluidBlock(block);
                fluid.setBlock(block);
            } else if (fluid.getBlock() instanceof BlockFluidBase fluidBlock) {
                // refresh the necessary fluid block stats to our new ones
                fluidBlock.setDensity(fluid.getDensity());
                fluidBlock.setTemperature(fluid.getTemperature());
                fluidBlock.setMaxScaledLight(fluid.getLuminosity());
                fluidBlock.setTickRate(fluid.getViscosity() / 200);
            } else {
                GTLog.logger.warn(
                        "Unable to set custom Fluid Block stats for Fluid {}, Fluid Block owned by other mod with unknown type!",
                        fluid.getName());
            }
        }

        // register cross mod compat for colors
        if (Mods.TOPAddons.isModLoaded()) {
            int displayColor = isColorEnabled || material == null ? color : material.getMaterialRGB();
            Colors.FLUID_NAME_COLOR_MAP.put(name, displayColor);
        }

        return fluid;
    }

    private void determineName(@Nullable Material material, @Nullable List<FluidStorageKey> keys) {
        if (name != null) return;
        if (material == null || keys == null || keys.isEmpty()) {
            throw new IllegalArgumentException("Fluid must have a name");
        }
        name = FluidStorageKey.getRegistryNameFor(keys, material);
    }

    private void determineTextures(@Nullable Material material, @Nullable List<FluidStorageKey> keys,
                                   @NotNull String modid) {
        ResourceLocation keyIcon = (material != null && keys != null && !keys.isEmpty()) ?
                keys.get(0).getIconType().getBlockTexturePath(material.getMaterialIconSet()) : null;
        still = FluidPropertyHelper.resolveStillTexture(modid, name, hasCustomStill, keyIcon);
        flowing = FluidPropertyHelper.resolveFlowingTexture(modid, name, still, hasCustomFlowing);
    }

    private void determineTemperature(@Nullable Material material) {
        boolean hasMaterial = material != null;
        boolean hasDust = hasMaterial && material.hasProperty(PropertyKey.DUST);
        BlastProperty property = hasMaterial ? material.getProperty(PropertyKey.BLAST) : null;
        boolean hasBaseFluid = hasMaterial && material.hasFluid() && material.getFluid() != null;
        int baseFluidTemp = hasBaseFluid ? material.getFluid().getTemperature() : 0;
        temperature = FluidPropertyHelper.inferTemperature(temperature, INFER_TEMPERATURE, state,
                hasMaterial, hasDust, property != null, property != null ? property.getBlastTemperature() : 0,
                hasBaseFluid, baseFluidTemp);
    }

    private void determineColor(@Nullable Material material) {
        color = FluidPropertyHelper.inferColor(color, INFER_COLOR, isColorEnabled,
                material != null, material != null ? material.getMaterialRGB() : 0);
    }

    private void determineDensity() {
        density = FluidPropertyHelper.inferDensity(density, INFER_DENSITY, state);
    }

    private void determineLuminosity(@Nullable Material material) {
        boolean hasMaterial = material != null;
        luminosity = FluidPropertyHelper.inferLuminosity(luminosity, INFER_LUMINOSITY, state,
                hasMaterial, hasMaterial && material.hasFlag(MaterialFlags.GLOWING),
                hasMaterial && material.hasProperty(PropertyKey.DUST));
    }

    private void determineViscosity(@Nullable Material material) {
        viscosity = FluidPropertyHelper.inferViscosity(viscosity, INFER_VISCOSITY, state,
                material != null && material.hasFlag(MaterialFlags.STICKY));
    }
}
