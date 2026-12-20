package gregtech.api.pattern;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * Typed reducer key for piece-local structure contributions.
 *
 * @param <E> emitted value type
 * @param <A> folded aggregate type
 */
public final class StructureContributionKey<E, A> {

    public static final class Validation {

        private static final Validation SUCCESS = new Validation(true, null);

        private final boolean success;
        @Nullable
        private final String errorMessage;

        private Validation(boolean success, @Nullable String errorMessage) {
            this.success = success;
            this.errorMessage = errorMessage;
        }

        @NotNull
        public static Validation success() {
            return SUCCESS;
        }

        @NotNull
        public static Validation failure(@NotNull String errorMessage) {
            return new Validation(false, errorMessage);
        }

        public boolean isSuccess() {
            return success;
        }

        @Nullable
        public String getErrorMessage() {
            return errorMessage;
        }
    }

    static final class ReductionException extends RuntimeException {

        private ReductionException(@NotNull String message) {
            super(message);
        }
    }

    @NotNull
    private final String id;
    @NotNull
    private final Object schemaToken;
    @NotNull
    private final Supplier<A> identity;
    @NotNull
    private final BiFunction<A, E, A> reducer;
    @NotNull
    private final Function<A, Validation> validator;
    @NotNull
    private final UnaryOperator<E> emissionCopier;
    @NotNull
    private final UnaryOperator<A> aggregateCopier;

    @NotNull
    public static <E, A> StructureContributionKey<E, A> create(
            @NotNull String id,
            @NotNull Supplier<A> identity,
            @NotNull BiFunction<A, E, A> reducer) {
        return new StructureContributionKey<>(
                id, new Object(), identity, reducer, ignored -> Validation.success(),
                UnaryOperator.identity(), UnaryOperator.identity());
    }

    @NotNull
    public static <E, A> StructureContributionKey<E, A> create(
            @NotNull String id,
            @NotNull String schemaId,
            @NotNull Supplier<A> identity,
            @NotNull BiFunction<A, E, A> reducer,
            @NotNull Function<A, Validation> validator,
            @NotNull UnaryOperator<E> emissionCopier,
            @NotNull UnaryOperator<A> aggregateCopier) {
        return new StructureContributionKey<>(
                id, schemaId, identity, reducer, validator,
                emissionCopier, aggregateCopier);
    }

    private StructureContributionKey(@NotNull String id,
                                     @NotNull Object schemaToken,
                                     @NotNull Supplier<A> identity,
                                     @NotNull BiFunction<A, E, A> reducer,
                                     @NotNull Function<A, Validation> validator,
                                     @NotNull UnaryOperator<E> emissionCopier,
                                     @NotNull UnaryOperator<A> aggregateCopier) {
        Objects.requireNonNull(id, "id");
        if (id.isEmpty() || id.indexOf(':') <= 0 || id.endsWith(":")) {
            throw new IllegalArgumentException("Contribution key id must be namespaced: " + id);
        }
        this.id = id;
        this.schemaToken = Objects.requireNonNull(schemaToken, "schemaToken");
        this.identity = Objects.requireNonNull(identity, "identity");
        this.reducer = Objects.requireNonNull(reducer, "reducer");
        this.validator = Objects.requireNonNull(validator, "validator");
        this.emissionCopier = Objects.requireNonNull(emissionCopier, "emissionCopier");
        this.aggregateCopier = Objects.requireNonNull(aggregateCopier, "aggregateCopier");
    }

    @NotNull
    public static StructureContributionKey<Integer, Integer> sum(@NotNull String id) {
        return create(id, "sum", () -> 0,
                (current, emitted) -> {
                    int acc = current == null ? 0 : current;
                    return emitted == null ? acc : acc + emitted;
                },
                ignored -> Validation.success(),
                UnaryOperator.identity(), UnaryOperator.identity());
    }

    @NotNull
    public static <T extends Comparable<T>> StructureContributionKey<T, T> min(@NotNull String id) {
        return create(id, "min", () -> null,
                (current, emitted) -> {
                    if (emitted == null) {
                        return current;
                    }
                    return current == null || emitted.compareTo(current) < 0 ? emitted : current;
                },
                ignored -> Validation.success(),
                UnaryOperator.identity(), UnaryOperator.identity());
    }

    @NotNull
    public static <T extends Comparable<T>> StructureContributionKey<T, T> max(@NotNull String id) {
        return create(id, "max", () -> null,
                (current, emitted) -> {
                    if (emitted == null) {
                        return current;
                    }
                    return current == null || emitted.compareTo(current) > 0 ? emitted : current;
                },
                ignored -> Validation.success(),
                UnaryOperator.identity(), UnaryOperator.identity());
    }

    @NotNull
    public static <T> StructureContributionKey<T, T> uniform(@NotNull String id) {
        return create(id, "uniform", () -> null, (current, emitted) -> {
            if (emitted == null) {
                return current;
            }
            if (current == null || Objects.equals(current, emitted)) {
                return emitted;
            }
            throw new ReductionException(
                    "Contribution key '" + id + "' requires a uniform value");
        }, ignored -> Validation.success(),
                UnaryOperator.identity(), UnaryOperator.identity());
    }

    @NotNull
    public static <T> StructureContributionKey<T, Set<T>> setUnion(@NotNull String id) {
        return create(id, "set-union", LinkedHashSet::new, (current, emitted) -> {
            Set<T> result = current == null ? new LinkedHashSet<>() : current;
            result.add(emitted);
            return result;
        }, ignored -> Validation.success(),
                UnaryOperator.identity(), value -> Collections.unmodifiableSet(new LinkedHashSet<>(value)));
    }

    @NotNull
    public static <T> StructureContributionKey<T, List<T>> orderedList(@NotNull String id) {
        return create(id, "ordered-list", ArrayList::new, (current, emitted) -> {
            List<T> result = current == null ? new ArrayList<>() : current;
            result.add(emitted);
            return result;
        }, ignored -> Validation.success(),
                UnaryOperator.identity(), value -> Collections.unmodifiableList(new ArrayList<>(value)));
    }

    @NotNull
    public static <T> StructureContributionKey<T, T> firstNonNull(@NotNull String id) {
        return create(id, "first-non-null", () -> null,
                (current, emitted) -> current == null ? emitted : current,
                ignored -> Validation.success(),
                UnaryOperator.identity(), UnaryOperator.identity());
    }

    @NotNull
    public static <T> StructureContributionKey<T, T> lastNonNull(@NotNull String id) {
        return create(id, "last-non-null", () -> null,
                (current, emitted) -> emitted == null ? current : emitted,
                ignored -> Validation.success(),
                UnaryOperator.identity(), UnaryOperator.identity());
    }

    @NotNull
    public String getId() {
        return id;
    }

    boolean isCompatibleWith(@NotNull StructureContributionKey<?, ?> other) {
        return this == other || id.equals(other.id) && schemaToken.equals(other.schemaToken);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof StructureContributionKey)) {
            return false;
        }
        StructureContributionKey<?, ?> other = (StructureContributionKey<?, ?>) obj;
        return id.equals(other.id) && schemaToken.equals(other.schemaToken);
    }

    @Override
    public int hashCode() {
        return 31 * id.hashCode() + schemaToken.hashCode();
    }

    @Nullable
    A identity() {
        return identity.get();
    }

    @Nullable
    A reduce(@Nullable A aggregate, @Nullable E emission) {
        return reducer.apply(aggregate, copyEmission(emission));
    }

    @Nullable
    E copyEmission(@Nullable E emission) {
        return emission == null ? null : emissionCopier.apply(emission);
    }

    @NotNull
    Validation validate(@Nullable A aggregate) {
        return validator.apply(aggregate);
    }

    @Nullable
    A copyAggregate(@Nullable A aggregate) {
        return aggregate == null ? null : aggregateCopier.apply(aggregate);
    }

    @Override
    public String toString() {
        return id;
    }
}
