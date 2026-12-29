package gregtech.mixins.bogosorter;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

@Pseudo
@Mixin(targets = "com.cleanroommc.bogosorter.compat.DefaultCompat", remap = false)
public abstract class DefaultCompatMixin {

    // BogoSorter registers a removed container here. ModularUI handles sorting for current panels.
    @WrapOperation(method = "init(Lcom/cleanroommc/bogosorter/api/IBogoSortAPI;)V",
                   at = @At(value = "INVOKE", target = "Lcom/cleanroommc/bogosorter/BogoSorter$Mods;isLoaded()Z"),
                   remap = false, require = 1)
    private static boolean gregtech$skipLegacyContainer(@Coerce Object mod, Operation<Boolean> original) {
        if (mod instanceof Enum<?> entry && ("GTCEu".equals(entry.name()) || "GTCE".equals(entry.name()))) {
            return false;
        }
        return original.call(mod);
    }
}
