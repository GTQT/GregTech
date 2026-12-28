package gregtech.api.capability;

import gregtech.api.capability.impl.CircuitRecipeInput;

import org.jetbrains.annotations.Nullable;

public interface ICircuitRecipeInput {

    /** Null for machines without a digital input slot and for output hatches. */
    @Nullable
    CircuitRecipeInput getCircuitInput();

    default @Nullable CircuitInputSnapshot inspect() {
        CircuitRecipeInput target = getCircuitInput();
        return target == null ? null : target.inspect();
    }

    default CircuitQuote simulate(CircuitOrder order) {
        CircuitRecipeInput target = getCircuitInput();
        return target == null ? CircuitQuote.UNAVAILABLE : target.simulate(order);
    }

    default CircuitCommitResult tryCommit(CircuitOrder order) {
        CircuitRecipeInput target = getCircuitInput();
        return target == null ? CircuitCommitResult.REJECTED : target.tryCommit(order);
    }
}
