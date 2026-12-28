package gregtech.api.capability;

import gregtech.api.capability.impl.GhostCircuitItemStackHandler;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.api.recipes.ingredients.IntCircuitIngredient;

public final class CircuitIntent {

    public static final CircuitIntent UNMANAGED = new CircuitIntent(Integer.MIN_VALUE);
    public static final CircuitIntent CLEAR = new CircuitIntent(GhostCircuitItemStackHandler.NO_CONFIG);
    private static final CircuitIntent[] VALUES = new CircuitIntent[IntCircuitIngredient.CIRCUIT_MAX + 1];

    static {
        for (int i = IntCircuitIngredient.CIRCUIT_MIN; i < VALUES.length; i++) VALUES[i] = new CircuitIntent(i);
    }

    private final int configuration;

    private CircuitIntent(int configuration) {
        this.configuration = configuration;
    }

    public static CircuitIntent set(int configuration) {
        if (configuration < IntCircuitIngredient.CIRCUIT_MIN || configuration > IntCircuitIngredient.CIRCUIT_MAX) {
            throw new IllegalArgumentException("Invalid digital circuit " + configuration);
        }
        return VALUES[configuration];
    }

    public int getConfiguration() {
        if (this == UNMANAGED) throw new IllegalStateException("No requested circuit configuration");
        return configuration;
    }

    public boolean matches(Recipe recipe) {
        if (this == UNMANAGED) return true;
        boolean found = false;
        for (GTRecipeInput ingredient : recipe.getInputs()) {
            if (!(ingredient instanceof IntCircuitIngredient)) continue;
            if (this == CLEAR || !ingredient.equalIgnoreAmount(IntCircuitIngredient.circuitInput(configuration))) {
                return false;
            }
            found = true;
        }
        return found == (this != CLEAR);
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof CircuitIntent other && configuration == other.configuration;
    }

    @Override
    public int hashCode() {
        return configuration;
    }
}
