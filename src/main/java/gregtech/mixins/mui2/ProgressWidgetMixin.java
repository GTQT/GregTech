package gregtech.mixins.mui2;

import gregtech.api.mui.widget.ProgressBarSizing;

import com.cleanroommc.modularui.ModularUIConfig;
import com.cleanroommc.modularui.drawable.UITexture;
import com.cleanroommc.modularui.widget.Widget;
import com.cleanroommc.modularui.widgets.ProgressWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Fixes ModularUI 3.1.x {@link ProgressWidget} auto-sizing ({@code imageSize <= 0}):
 * <ol>
 * <li>{@code AbstractWidget#initialise} invokes {@link ProgressWidget#onResized()} before
 * {@code WidgetTree.resizeInternal} calculates {@code Area} dimensions, latching {@code imageSize}
 * from {@code -1} to {@code 0} and leaving it at {@code 0} forever.</li>
 * <li>With {@link ModularUIConfig#smoothProgressBar} defaulting to {@code false},
 * {@link ProgressWidget#getProgressUV(float)} then evaluates {@code floor(uv * 0) / 0 = NaN}
 * for all {@code 0 < progress < 1}, keeping bars empty until {@code progress >= 1} bypasses
 * {@code getProgressUV} and flashes the full texture on completion.</li>
 * <li>Vertical bars ({@code UP}/{@code DOWN}) should auto-size from {@code getArea().height},
 * not {@code getArea().width}.</li>
 * </ol>
 */
@Mixin(value = ProgressWidget.class, remap = false)
public abstract class ProgressWidgetMixin extends Widget<ProgressWidget> {

    @Shadow
    private int imageSize;

    @Shadow
    private ProgressWidget.Direction direction;

    @Unique
    private boolean gregtech$autoImageSize = true;

    @Inject(method = "texture(Lcom/cleanroommc/modularui/drawable/UITexture;Lcom/cleanroommc/modularui/drawable/UITexture;I)Lcom/cleanroommc/modularui/widgets/ProgressWidget;",
            at = @At("TAIL"))
    private void gregtech$trackAutoImageSize(UITexture emptyTexture, UITexture fullTexture, int imageSize,
                                             CallbackInfoReturnable<ProgressWidget> cir) {
        this.gregtech$autoImageSize = imageSize <= 0;
    }

    @Inject(method = "onResized", at = @At("TAIL"))
    private void gregtech$resolveAutoImageSize(CallbackInfo ci) {
        if (this.gregtech$autoImageSize) {
            this.imageSize = ProgressBarSizing.resolveAutoImageSize(
                    this.direction, getArea().width, getArea().height);
        }
    }

    @Inject(method = "getProgressUV", at = @At("HEAD"), cancellable = true)
    private void gregtech$safeProgressUV(float uv, CallbackInfoReturnable<Float> cir) {
        int effectiveSize = ProgressBarSizing.resolveEffectiveImageSize(
                this.imageSize, this.direction, getArea().width, getArea().height);
        cir.setReturnValue(ProgressBarSizing.computeProgressUV(
                uv, effectiveSize, ModularUIConfig.smoothProgressBar));
    }
}
