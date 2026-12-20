package gregtech.api.fluids;

import gregtech.api.util.GTUtilityMath;

import net.minecraft.util.ResourceLocation;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import static gregtech.api.fluids.FluidConstants.BASE_PLASMA_TEMPERATURE;
import static gregtech.api.fluids.FluidConstants.DEFAULT_GAS_DENSITY;
import static gregtech.api.fluids.FluidConstants.DEFAULT_GAS_VISCOSITY;
import static gregtech.api.fluids.FluidConstants.DEFAULT_LIQUID_DENSITY;
import static gregtech.api.fluids.FluidConstants.DEFAULT_LIQUID_VISCOSITY;
import static gregtech.api.fluids.FluidConstants.DEFAULT_PLASMA_DENSITY;
import static gregtech.api.fluids.FluidConstants.DEFAULT_PLASMA_VISCOSITY;
import static gregtech.api.fluids.FluidConstants.GAS_TEMPERATURE_OFFSET;
import static gregtech.api.fluids.FluidConstants.LIQUID_TEMPERATURE_OFFSET;
import static gregtech.api.fluids.FluidConstants.ROOM_TEMPERATURE;
import static gregtech.api.fluids.FluidConstants.SOLID_LIQUID_TEMPERATURE;
import static gregtech.api.fluids.FluidConstants.STICKY_LIQUID_VISCOSITY;

/**
 * Pure fluid property conversion, inference, translation-key, and priority-comparison helpers
 * extracted from {@link FluidBuilder}, {@link GTFluid}, and
 * {@link gregtech.api.fluids.store.FluidStorageImpl}.
 */
public final class FluidPropertyHelper {

    private FluidPropertyHelper() {}

    public static int convertToMCDensity(double density) {
        if (!Double.isFinite(density) || density <= 0.0) {
            throw new IllegalArgumentException("density must be finite and > 0: " + density);
        }
        if (density > 0.001225) {
            return (int) (1000 * density);
        } else if (density < 0.001225) {
            return (int) (-0.1 / density);
        }
        return 0;
    }

    public static int convertViscosity(double viscosity) {
        if (!Double.isFinite(viscosity) || viscosity < 0.0) {
            throw new IllegalArgumentException("viscosity must be finite and >= 0: " + viscosity);
        }
        return (int) (viscosity * 10000);
    }

    public static @NotNull FluidState resolveState(@Nullable FluidState explicitState,
                                                   @Nullable FluidState keyDefaultState) {
        if (explicitState != null) {
            return explicitState;
        }
        return keyDefaultState != null ? keyDefaultState : FluidState.LIQUID;
    }

    public static @NotNull ResourceLocation resolveStillTexture(@NotNull String modid, @NotNull String name,
                                                                boolean hasCustomStill,
                                                                @Nullable ResourceLocation keyIconTexture) {
        if (!hasCustomStill && keyIconTexture != null) {
            return keyIconTexture;
        }
        return new ResourceLocation(modid, "blocks/fluids/fluid." + name);
    }

    public static @NotNull ResourceLocation resolveFlowingTexture(@NotNull String modid, @NotNull String name,
                                                                  @NotNull ResourceLocation still,
                                                                  boolean hasCustomFlowing) {
        if (hasCustomFlowing) {
            return new ResourceLocation(modid, "blocks/fluids/fluid." + name + "_flow");
        }
        return still;
    }

    public static int inferTemperature(int currentTemperature, int inferSentinel, @NotNull FluidState state,
                                       boolean hasMaterial, boolean hasDust, boolean hasBlast, int blastTemperature,
                                       boolean hasBaseFluid, int baseFluidTemperature) {
        if (currentTemperature != inferSentinel) {
            return currentTemperature;
        }
        if (!hasMaterial) {
            return ROOM_TEMPERATURE;
        }
        if (!hasBlast) {
            if (state == FluidState.LIQUID) {
                return hasDust ? SOLID_LIQUID_TEMPERATURE : ROOM_TEMPERATURE;
            }
            if (state == FluidState.GAS) {
                return ROOM_TEMPERATURE;
            }
            return hasBaseFluid ? BASE_PLASMA_TEMPERATURE + baseFluidTemperature : BASE_PLASMA_TEMPERATURE;
        }
        if (state == FluidState.LIQUID) {
            return blastTemperature + LIQUID_TEMPERATURE_OFFSET;
        }
        if (state == FluidState.GAS) {
            return blastTemperature + GAS_TEMPERATURE_OFFSET;
        }
        return blastTemperature + BASE_PLASMA_TEMPERATURE;
    }

    public static int inferColor(int currentColor, int inferColorSentinel, boolean isColorEnabled,
                                 boolean hasMaterial, int materialRgb) {
        if (currentColor != inferColorSentinel) {
            return currentColor;
        }
        if (isColorEnabled && hasMaterial) {
            return GTUtilityMath.convertRGBtoARGB(materialRgb);
        }
        return currentColor;
    }

    public static int inferDensity(int currentDensity, int inferSentinel, @NotNull FluidState state) {
        if (currentDensity != inferSentinel) {
            return currentDensity;
        }
        if (state == FluidState.LIQUID) {
            return DEFAULT_LIQUID_DENSITY;
        }
        if (state == FluidState.GAS) {
            return DEFAULT_GAS_DENSITY;
        }
        return DEFAULT_PLASMA_DENSITY;
    }

    public static int inferLuminosity(int currentLuminosity, int inferSentinel, @NotNull FluidState state,
                                      boolean hasMaterial, boolean glowing, boolean hasDust) {
        if (currentLuminosity != inferSentinel) {
            return currentLuminosity;
        }
        if (state == FluidState.PLASMA) {
            return 15;
        }
        if (hasMaterial) {
            if (glowing) {
                return 15;
            }
            if (state == FluidState.LIQUID && hasDust) {
                return 10;
            }
        }
        return 0;
    }

    public static int inferViscosity(int currentViscosity, int inferSentinel, @NotNull FluidState state,
                                     boolean sticky) {
        if (currentViscosity != inferSentinel) {
            return currentViscosity;
        }
        if (state == FluidState.LIQUID) {
            return sticky ? STICKY_LIQUID_VISCOSITY : DEFAULT_LIQUID_VISCOSITY;
        }
        if (state == FluidState.GAS) {
            return DEFAULT_GAS_VISCOSITY;
        }
        return DEFAULT_PLASMA_VISCOSITY;
    }

    public static @NotNull String resolveMaterialFluidTranslationKey(@NotNull String materialUnlocalizedName,
                                                                     boolean hasCustomFluidKey) {
        return hasCustomFluidKey ? "fluid." + materialUnlocalizedName : materialUnlocalizedName;
    }

    public static int compareRegistrationPriorityDescending(int p1, int p2) {
        return Integer.compare(p2, p1);
    }
}
