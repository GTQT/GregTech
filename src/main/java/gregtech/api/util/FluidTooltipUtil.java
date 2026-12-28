package gregtech.api.util;

import gregtech.api.GTValues;
import gregtech.api.fluids.FluidState;
import gregtech.api.fluids.GTFluid;
import gregtech.api.unification.material.Material;
import gregtech.client.utils.TooltipHelper;

import net.minecraft.client.resources.I18n;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.screen.RichTooltip;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

import static gregtech.api.fluids.FluidConstants.CRYOGENIC_FLUID_THRESHOLD;

public class FluidTooltipUtil {

    /**
     * Registry Mapping of <Fluid, Tooltip>
     */
    private static final Map<Fluid, List<Supplier<List<String>>>> tooltips = new HashMap<>();

    /**
     * Used to register a tooltip to a Fluid.
     *
     * @param fluid   The fluid to register a tooltip for.
     * @param tooltip The tooltip.
     */
    public static void registerTooltip(@NotNull Fluid fluid, @NotNull Supplier<List<String>> tooltip) {
        List<Supplier<List<String>>> list = tooltips.computeIfAbsent(fluid, $ -> new ArrayList<>(1));
        list.add(tooltip);
    }

    /**
     * Used to get a Fluid's tooltip.
     *
     * @param fluid The Fluid to get the tooltip of.
     * @return The tooltip.
     */
    public static @NotNull List<String> getFluidTooltip(@Nullable Fluid fluid) {
        if (fluid == null) {
            return Collections.emptyList();
        }

        var list = tooltips.get(fluid);
        if (list == null) return Collections.emptyList();
        List<String> tooltip = new ArrayList<>();
        for (var supplier : list) {
            tooltip.addAll(supplier.get());
        }
        return tooltip;
    }

    public static void handleFluidTooltip(@NotNull RichTooltip tooltip, @Nullable Fluid fluid) {
        if (fluid == null) return;

        var tooltipList = tooltips.get(fluid);
        if (tooltipList == null) return;

        for (var subList : tooltipList) {
            for (String tooltipStr : subList.get()) {
                tooltip.addLine(IKey.str(tooltipStr));
            }
        }
    }

    /**
     * Used to get a Fluid's tooltip.
     *
     * @param stack A FluidStack, containing the Fluid to get the tooltip of.
     * @return The tooltip.
     */
    public static @NotNull List<String> getFluidTooltip(@Nullable FluidStack stack) {
        if (stack == null) {
            return Collections.emptyList();
        }

        return getFluidTooltip(stack.getFluid());
    }

    public static void handleFluidTooltip(@NotNull RichTooltip tooltip, @Nullable FluidStack stack) {
        if (stack == null) return;
        handleFluidTooltip(tooltip, stack.getFluid());
    }

    /**
     * Used to get a Fluid's tooltip.
     *
     * @param fluidName A String representing a Fluid to get the tooltip of.
     * @return The tooltip.
     */
    public static @NotNull List<String> getFluidTooltip(@Nullable String fluidName) {
        if (fluidName == null || fluidName.isEmpty()) {
            return Collections.emptyList();
        }

        return getFluidTooltip(FluidRegistry.getFluid(fluidName));
    }

    public static Supplier<List<String>> createFluidTooltip(@Nullable Material material, @NotNull Fluid fluid,String tooltips,
                                                            @NotNull FluidState fluidState) {
        return () -> {
            List<String> tooltip = new ArrayList<>();
            if (material != null && !material.getChemicalFormula().isEmpty()) {
                tooltip.add(TextFormatting.YELLOW + material.getChemicalFormula());
            }

            tooltip.add(I18n.format("gregtech.fluid.temperature", fluid.getTemperature()));
            tooltip.add(I18n.format(fluidState.getTranslationKey()));
            if (fluid instanceof GTFluid gtFluid) {
                gtFluid.getAttributes().forEach(a -> a.appendFluidTooltips(tooltip));
            }

            if (fluid.getTemperature() < CRYOGENIC_FLUID_THRESHOLD) {
                tooltip.add(I18n.format("gregtech.fluid.temperature.cryogenic"));
            }

            if (TooltipFormattingHelper.hasCustomFluidTooltip(tooltips)) {
                tooltip.add(I18n.format(tooltips));
            }

            return tooltip;
        };
    }

    public static void fluidInfo(@Nullable FluidStack stack, @NotNull RichTooltip tooltip, boolean showAmount,
                                 boolean showTooltip, boolean showMolAmount) {
        if (stack == null) return;

        if (showAmount) {
            tooltip.addLine(IKey.str("%,d L", stack.amount));
        }

        if (showTooltip) {
            handleFluidTooltip(tooltip, stack);
        }

        if (showMolAmount) {
            addIngotMolFluidTooltip(tooltip, stack);
        }
    }

    public static void fluidInfo(@Nullable FluidStack stack, @NotNull RichTooltip tooltip) {
        fluidInfo(stack, tooltip, true, true, true);
    }

    public static void addIngotMolFluidTooltip(@NotNull RichTooltip tooltip, @NotNull FluidStack fluidStack) {
        String amount = ingotMolAmount(fluidStack, Locale.ROOT);
        if (amount != null) {
            tooltip.addLine(KeyUtil.lang(TextFormatting.GRAY, "gregtech.gui.amount_raw", amount));
        }
    }

    public static void addIngotMolFluidTooltip(@NotNull FluidStack fluidStack, @NotNull List<String> tooltip) {
        String amount = ingotMolAmount(fluidStack, Locale.getDefault(Locale.Category.FORMAT));
        if (amount != null) {
            tooltip.add(String.format(Locale.ROOT, "%s%s", TextFormatting.GRAY,
                    LocalizationUtils.format("gregtech.gui.amount_raw", amount)));
        }
    }

    private static @Nullable String ingotMolAmount(FluidStack stack, Locale locale) {
        if (!GTValues.isClientSide()) return null;
        return TooltipFormattingHelper.ingotMolTooltip(stack.amount, TooltipHelper.isShiftDown(), locale);
    }

    public static @NotNull IKey getFluidModNameKey(@NotNull FluidStack fluidStack) {
        return IKey.str(getFluidModName(fluidStack.getFluid()));
    }

    public static @NotNull String getFluidModName(@NotNull FluidStack fluidStack) {
        return getFluidModName(fluidStack.getFluid());
    }

    public static @NotNull String getFluidModName(@NotNull Fluid fluid) {
        ModContainer modContainer = Loader.instance().getIndexedModList().get(getFluidModID(fluid));
        if (modContainer == null) throw new IllegalStateException(
                "Tried to get the mod name of a fluid that isn't registered to the Forge FluidRegistry");
        return "§9§o" + modContainer.getName() + "§r";
    }

    public static @NotNull String getFluidModID(@NotNull Fluid fluid) {
        return TooltipFormattingHelper.extractModIdFromFluidName(FluidRegistry.getDefaultFluidName(fluid));
    }
}
