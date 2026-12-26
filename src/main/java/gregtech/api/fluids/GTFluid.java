package gregtech.api.fluids;

import gregtech.api.fluids.attribute.AttributedFluid;
import gregtech.api.fluids.attribute.FluidAttribute;
import gregtech.api.unification.material.Material;

import net.minecraft.client.resources.I18n;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.cleanroommc.modularui.api.drawable.IKey;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

public class GTFluid extends Fluid implements AttributedFluid {

    private final Collection<FluidAttribute> attributes = new ObjectLinkedOpenHashSet<>();
    private final FluidState state;

    public GTFluid(@NotNull String fluidName, ResourceLocation still, ResourceLocation flowing,
                   @NotNull FluidState state) {
        super(fluidName, still, flowing);
        setGaseous(state != FluidState.LIQUID);
        this.state = state;
    }

    @Override
    public @NotNull FluidState getState() {
        return state;
    }

    @Override
    public @NotNull @Unmodifiable Collection<FluidAttribute> getAttributes() {
        return attributes;
    }

    @Override
    public void addAttribute(@NotNull FluidAttribute attribute) {
        attributes.add(attribute);
    }

    public static class GTMaterialFluid extends GTFluid {

        private final Material material;
        private final @Nullable String translationKey;
        private final List<String> additionalTranslationKeys;

        public GTMaterialFluid(@NotNull String fluidName, ResourceLocation still, ResourceLocation flowing,
                               @NotNull FluidState state, @Nullable String translationKey, @NotNull Material material) {
            super(fluidName, still, flowing, state);
            this.material = material;
            this.translationKey = translationKey;
            this.additionalTranslationKeys = Collections.emptyList();
        }

        public GTMaterialFluid(@NotNull String fluidName, ResourceLocation still, ResourceLocation flowing,
                               @NotNull FluidState state, @NotNull Material material,
                               @NotNull List<String> translationKeys) {
            super(fluidName, still, flowing, state);
            if (translationKeys == null || translationKeys.isEmpty()) {
                throw new IllegalArgumentException("Translation keys list cannot be null or empty");
            }
            for (String key : translationKeys) {
                if (key == null) {
                    throw new IllegalArgumentException("Translation keys list cannot contain null elements");
                }
            }
            this.material = material;
            this.translationKey = translationKeys.get(0);
            this.additionalTranslationKeys = translationKeys.size() > 1 ?
                    Collections.unmodifiableList(new ArrayList<>(translationKeys.subList(1, translationKeys.size()))) :
                    Collections.emptyList();
        }

        public @NotNull Material getMaterial() {
            return this.material;
        }

        @Deprecated
        public @NotNull TextComponentTranslation toTextComponentTranslation() {
            String customMaterialTranslation = "fluid." + material.getUnlocalizedName();
            String resolvedKey = FluidPropertyHelper.resolveMaterialFluidTranslationKey(
                    material.getUnlocalizedName(),
                    net.minecraft.util.text.translation.I18n.canTranslate(customMaterialTranslation));
            TextComponentTranslation localizedName = new TextComponentTranslation(resolvedKey);

            if (translationKey != null) {
                localizedName = new TextComponentTranslation(translationKey, localizedName);
            }
            for (int i = additionalTranslationKeys.size() - 1; i >= 0; i--) {
                localizedName = new TextComponentTranslation(additionalTranslationKeys.get(i), localizedName);
            }
            return localizedName;
        }

        @Override
        @SideOnly(Side.CLIENT)
        public String getLocalizedName(FluidStack stack) {
            String customMaterialTranslation = "fluid." + material.getUnlocalizedName();
            String resolvedKey = FluidPropertyHelper.resolveMaterialFluidTranslationKey(
                    material.getUnlocalizedName(), I18n.hasKey(customMaterialTranslation));
            String localizedName = I18n.format(resolvedKey);

            if (translationKey != null) {
                localizedName = I18n.format(translationKey, localizedName);
            }
            for (int i = additionalTranslationKeys.size() - 1; i >= 0; i--) {
                localizedName = I18n.format(additionalTranslationKeys.get(i), localizedName);
            }
            return localizedName;
        }

        public @NotNull IKey getLocalizedKey() {
            String customMaterialTranslation = "fluid." + material.getUnlocalizedName();
            String resolvedKey = FluidPropertyHelper.resolveMaterialFluidTranslationKey(
                    material.getUnlocalizedName(),
                    net.minecraft.util.text.translation.I18n.canTranslate(customMaterialTranslation));
            IKey localizedName = IKey.lang(resolvedKey);

            if (translationKey != null) {
                localizedName = IKey.lang(translationKey, localizedName);
            }
            for (int i = additionalTranslationKeys.size() - 1; i >= 0; i--) {
                localizedName = IKey.lang(additionalTranslationKeys.get(i), localizedName);
            }

            return localizedName;
        }
    }
}
