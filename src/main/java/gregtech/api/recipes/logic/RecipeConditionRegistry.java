package gregtech.api.recipes.logic;

import gregtech.api.capability.IMultiblockController;
import gregtech.api.capability.impl.AbstractRecipeLogic;
import gregtech.api.metatileentity.multiblock.ICleanroomReceiver;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Registry of default {@link IRecipeCondition} factories attached to an
 * {@link AbstractRecipeLogic} on construction, keeping recipe logics decoupled
 * from concrete condition implementations.
 */
public final class RecipeConditionRegistry {

    private static final List<Function<AbstractRecipeLogic, IRecipeCondition>> DEFAULT_FACTORIES =
            new ArrayList<>();

    static {
        registerDefault(logic -> logic == null ? null
                : createDefaultCleanroomCondition(logic.getMetaTileEntity(), logic::setWhyFailed));
    }

    private RecipeConditionRegistry() {}

    @Nullable
    static IRecipeCondition createDefaultCleanroomCondition(@Nullable Object host,
                                                            @NotNull Consumer<String> failureReasonSink) {
        if (!(host instanceof ICleanroomReceiver receiver)) {
            return null;
        }
        return new CleanroomRecipeCondition(() -> receiver, host instanceof IMultiblockController, failureReasonSink);
    }

    public static void registerDefault(@NotNull Function<AbstractRecipeLogic, IRecipeCondition> factory) {
        DEFAULT_FACTORIES.add(factory);
    }

    public static boolean unregisterDefault(@NotNull Function<AbstractRecipeLogic, IRecipeCondition> factory) {
        return DEFAULT_FACTORIES.remove(factory);
    }

    public static void attachDefaults(@NotNull AbstractRecipeLogic logic) {
        attachDefaults(logic, logic::addRecipeCondition);
    }

    static void attachDefaults(@Nullable AbstractRecipeLogic logic,
                               @NotNull Consumer<IRecipeCondition> sink) {
        for (Function<AbstractRecipeLogic, IRecipeCondition> factory : DEFAULT_FACTORIES) {
            IRecipeCondition condition = factory.apply(logic);
            if (condition != null) {
                sink.accept(condition);
            }
        }
    }
}
