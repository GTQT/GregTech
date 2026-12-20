package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;

import net.minecraft.util.math.BlockPos;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Immutable contribution emitted by one matched structure piece.
 */
public final class StructureContribution {

    public enum RequirementScope {
        PIECE,
        STRUCTURE
    }

    public static final class Requirement {

        @Nullable
        private final MultiblockAbility<?> ability;
        private final int min;
        private final int max;
        @NotNull
        private final RequirementScope scope;
        @Nullable
        private final Supplier<PatternError> minErrorFactory;
        @Nullable
        private final Supplier<PatternError> maxErrorFactory;

        Requirement(@NotNull StructureMatchCollector.CountRequirement source,
                    @NotNull RequirementScope scope) {
            this(source.getAbility(), source.getMin(), source.getMax(), scope,
                    source.getMinErrorFactory(), source.getMaxErrorFactory());
        }

        public Requirement(@Nullable MultiblockAbility<?> ability,
                           int min,
                           int max,
                           @NotNull RequirementScope scope,
                           @Nullable Supplier<PatternError> minErrorFactory,
                           @Nullable Supplier<PatternError> maxErrorFactory) {
            this.ability = ability;
            this.min = Math.max(0, min);
            this.max = max;
            this.scope = scope;
            this.minErrorFactory = minErrorFactory;
            this.maxErrorFactory = maxErrorFactory;
        }

        @Nullable
        public MultiblockAbility<?> getAbility() {
            return ability;
        }

        public int getMin() {
            return min;
        }

        public int getMax() {
            return max;
        }

        @NotNull
        public RequirementScope getScope() {
            return scope;
        }

        boolean isCompatibleWith(@NotNull Requirement other) {
            return Objects.equals(ability, other.ability)
                    && min == other.min
                    && max == other.max
                    && scope == other.scope;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof Requirement)) {
                return false;
            }
            return isCompatibleWith((Requirement) obj);
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(ability);
            result = 31 * result + min;
            result = 31 * result + max;
            result = 31 * result + scope.hashCode();
            return result;
        }

        @NotNull
        StructureMatchCollector.CountRequirement toCollectorRequirement() {
            return new StructureMatchCollector.CountRequirement(
                    ability, min, max, minErrorFactory, maxErrorFactory);
        }
    }

    private static final StructureContribution EMPTY = new Builder().build();

    @NotNull
    private final Map<Object, Requirement> requirements;
    @NotNull
    private final Map<Object, Integer> counts;
    @NotNull
    private final Set<IMultiblockPart> parts;
    @NotNull
    private final Map<MultiblockAbility<?>, Integer> abilityCounts;
    @NotNull
    private final Map<MultiblockAbility<?>, Set<IMultiblockPart>> abilityParts;
    @NotNull
    private final Map<Object, Set<IMultiblockPart>> countedAbilityParts;
    @NotNull
    private final List<BlockPos> variantActiveBlocks;
    @NotNull
    private final Map<StructureContributionKey<?, ?>, List<?>> typedEmissions;

    private StructureContribution(@NotNull Builder builder) {
        this.requirements = immutableMap(builder.requirements);
        this.counts = immutableMap(builder.counts);
        this.parts = immutableSet(builder.parts);
        this.abilityCounts = immutableMap(builder.abilityCounts);

        if (builder.abilityParts.isEmpty()) {
            this.abilityParts = Collections.emptyMap();
        } else {
            Map<MultiblockAbility<?>, Set<IMultiblockPart>> copiedAbilityParts =
                    new LinkedHashMap<>(builder.abilityParts.size());
            for (Map.Entry<MultiblockAbility<?>, Set<IMultiblockPart>> entry : builder.abilityParts.entrySet()) {
                copiedAbilityParts.put(entry.getKey(), immutableSet(entry.getValue()));
            }
            this.abilityParts = Collections.unmodifiableMap(copiedAbilityParts);
        }
        if (builder.countedAbilityParts.isEmpty()) {
            this.countedAbilityParts = Collections.emptyMap();
        } else {
            Map<Object, Set<IMultiblockPart>> copiedCountedParts =
                    new LinkedHashMap<>(builder.countedAbilityParts.size());
            for (Map.Entry<Object, Set<IMultiblockPart>> entry : builder.countedAbilityParts.entrySet()) {
                copiedCountedParts.put(entry.getKey(), immutableSet(entry.getValue()));
            }
            this.countedAbilityParts = Collections.unmodifiableMap(copiedCountedParts);
        }
        this.variantActiveBlocks = builder.variantActiveBlocks.isEmpty()
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(builder.variantActiveBlocks));

        if (builder.typedEmissions.isEmpty()) {
            this.typedEmissions = Collections.emptyMap();
        } else {
            Map<StructureContributionKey<?, ?>, List<?>> copiedEmissions =
                    new LinkedHashMap<>(builder.typedEmissions.size());
            for (Map.Entry<StructureContributionKey<?, ?>, List<Object>> entry :
                    builder.typedEmissions.entrySet()) {
                copiedEmissions.put(entry.getKey(), immutableList(entry.getValue()));
            }
            this.typedEmissions = Collections.unmodifiableMap(copiedEmissions);
        }
    }

    @NotNull
    private static <K, V> Map<K, V> immutableMap(@NotNull Map<K, V> source) {
        return source.isEmpty() ? Collections.emptyMap() : Collections.unmodifiableMap(new LinkedHashMap<>(source));
    }

    @NotNull
    private static <T> Set<T> immutableSet(@NotNull Set<T> source) {
        return source.isEmpty() ? Collections.emptySet() : Collections.unmodifiableSet(new LinkedHashSet<>(source));
    }

    @NotNull
    private static <T> List<T> immutableList(@NotNull List<T> source) {
        return source.isEmpty() ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(source));
    }

    boolean semanticEquals(@NotNull StructureContribution other) {
        if (this == other) {
            return true;
        }
        return requirements.equals(other.requirements)
                && counts.equals(other.counts)
                && parts.equals(other.parts)
                && abilityCounts.equals(other.abilityCounts)
                && abilityParts.equals(other.abilityParts)
                && countedAbilityParts.equals(other.countedAbilityParts)
                && variantActiveBlocks.equals(other.variantActiveBlocks)
                && typedEmissions.equals(other.typedEmissions);
    }

    @NotNull
    public static StructureContribution empty() {
        return EMPTY;
    }

    @NotNull
    public static Builder builder() {
        return new Builder();
    }

    @NotNull
    public Map<Object, Requirement> getRequirements() {
        return requirements;
    }

    @NotNull
    public Map<Object, Integer> getCounts() {
        return counts;
    }

    @NotNull
    public Set<IMultiblockPart> getParts() {
        return parts;
    }

    @NotNull
    public Map<MultiblockAbility<?>, Integer> getAbilityCounts() {
        return abilityCounts;
    }

    @NotNull
    public Map<MultiblockAbility<?>, Set<IMultiblockPart>> getAbilityParts() {
        return abilityParts;
    }

    @NotNull
    public Map<Object, Set<IMultiblockPart>> getCountedAbilityParts() {
        return countedAbilityParts;
    }

    @NotNull
    public List<BlockPos> getVariantActiveBlocks() {
        return variantActiveBlocks;
    }

    @NotNull
    public Map<StructureContributionKey<?, ?>, List<?>> getTypedEmissions() {
        return typedEmissions;
    }

    public void collectChannelValues(@NotNull Map<String, Integer> channelValues) {
        for (Map.Entry<String, Object> entry : aggregateValues().entrySet()) {
            StructureMatchCollector.extractChannelValue(entry.getKey(), entry.getValue(), channelValues);
        }
    }

    @NotNull
    public Map<String, Object> aggregateValues() {
        Map<String, Object> values = new LinkedHashMap<>();
        Map<String, StructureContributionKey<?, ?>> seenKeys = new LinkedHashMap<>();
        for (Map.Entry<StructureContributionKey<?, ?>, List<?>> entry : typedEmissions.entrySet()) {
            StructureContributionKey<?, ?> key = entry.getKey();
            StructureContributionKey<?, ?> existing = seenKeys.putIfAbsent(key.getId(), key);
            if (existing != null && !existing.isCompatibleWith(key)) {
                throw new IllegalStateException(
                        "Contribution key id '" + key.getId() + "' has conflicting schemas");
            }
            AggregateAccumulator accumulator = new AggregateAccumulator(key);
            for (Object emission : entry.getValue()) {
                accumulator.reduce(emission);
            }
            if (accumulator.validate().isSuccess()) {
                values.put(accumulator.key.getId(), accumulator.copyValue());
            }
        }
        return Collections.unmodifiableMap(values);
    }

    @NotNull
    @SuppressWarnings("unchecked")
    public <E> List<E> getEmissions(@NotNull StructureContributionKey<E, ?> key) {
        List<?> values = typedEmissions.get(key);
        return values == null ? Collections.emptyList() : (List<E>) values;
    }

    public boolean isEmpty() {
        return requirements.isEmpty()
                && counts.isEmpty()
                && parts.isEmpty()
                && abilityCounts.isEmpty()
                && variantActiveBlocks.isEmpty()
                && typedEmissions.isEmpty();
    }

    private static final class AggregateAccumulator {

        @NotNull
        private final StructureContributionKey key;
        @Nullable
        private Object value;

        private AggregateAccumulator(@NotNull StructureContributionKey<?, ?> key) {
            this.key = key;
            this.value = key.identity();
        }

        @SuppressWarnings("unchecked")
        private void reduce(@Nullable Object emission) {
            value = key.reduce(value, emission);
        }

        @NotNull
        @SuppressWarnings("unchecked")
        private StructureContributionKey.Validation validate() {
            return key.validate(value);
        }

        @Nullable
        @SuppressWarnings("unchecked")
        private Object copyValue() {
            return key.copyAggregate(value);
        }
    }

    public static final class Builder {

        private final Map<Object, Requirement> requirements = new LinkedHashMap<>();
        private final Map<Object, Integer> counts = new LinkedHashMap<>();
        private final Set<IMultiblockPart> parts = new LinkedHashSet<>();
        private final Map<MultiblockAbility<?>, Integer> abilityCounts = new LinkedHashMap<>();
        private final Map<MultiblockAbility<?>, Set<IMultiblockPart>> abilityParts = new LinkedHashMap<>();
        private final Map<Object, Set<IMultiblockPart>> countedAbilityParts = new LinkedHashMap<>();
        private final Set<BlockPos> variantActiveBlocks = new LinkedHashSet<>();
        private final Map<StructureContributionKey<?, ?>, List<Object>> typedEmissions =
                new LinkedHashMap<>();

        public Builder() {}

        private Builder(@NotNull Builder source) {
            requirements.putAll(source.requirements);
            counts.putAll(source.counts);
            parts.addAll(source.parts);
            abilityCounts.putAll(source.abilityCounts);
            for (Map.Entry<MultiblockAbility<?>, Set<IMultiblockPart>> entry :
                    source.abilityParts.entrySet()) {
                abilityParts.put(entry.getKey(), new LinkedHashSet<>(entry.getValue()));
            }
            for (Map.Entry<Object, Set<IMultiblockPart>> entry :
                    source.countedAbilityParts.entrySet()) {
                countedAbilityParts.put(entry.getKey(), new LinkedHashSet<>(entry.getValue()));
            }
            variantActiveBlocks.addAll(source.variantActiveBlocks);
            for (Map.Entry<StructureContributionKey<?, ?>, List<Object>> entry :
                    source.typedEmissions.entrySet()) {
                typedEmissions.put(entry.getKey(), new ArrayList<>(entry.getValue()));
            }
        }

        @NotNull
        Builder copy() {
            return new Builder(this);
        }

        void replaceWith(@NotNull Builder source) {
            if (this == source) {
                return;
            }
            requirements.clear();
            counts.clear();
            parts.clear();
            abilityCounts.clear();
            abilityParts.clear();
            countedAbilityParts.clear();
            variantActiveBlocks.clear();
            typedEmissions.clear();

            Builder copy = new Builder(source);
            requirements.putAll(copy.requirements);
            counts.putAll(copy.counts);
            parts.addAll(copy.parts);
            abilityCounts.putAll(copy.abilityCounts);
            abilityParts.putAll(copy.abilityParts);
            countedAbilityParts.putAll(copy.countedAbilityParts);
            variantActiveBlocks.addAll(copy.variantActiveBlocks);
            typedEmissions.putAll(copy.typedEmissions);
        }

        void declare(@NotNull Object key,
                     @NotNull StructureMatchCollector.CountRequirement requirement) {
            declare(key, new Requirement(requirement, RequirementScope.STRUCTURE));
        }

        public void declare(@NotNull Object key,
                            @NotNull Requirement requirement) {
            Requirement existing = requirements.putIfAbsent(key, requirement);
            if (existing != null && !existing.isCompatibleWith(requirement)) {
                throw new IllegalArgumentException(
                        "Conflicting requirement declaration for key " + key);
            }
        }

        public void increment(@NotNull Object key) {
            counts.merge(key, 1, Integer::sum);
        }

        public void addPart(@NotNull IMultiblockPart part) {
            parts.add(part);
        }

        public void addAbility(@NotNull Object key,
                               @NotNull MultiblockAbility<?> ability,
                               @NotNull IMultiblockPart part) {
            boolean newForRequirement = countedAbilityParts
                    .computeIfAbsent(key, ignored -> new LinkedHashSet<>())
                    .add(part);
            if (newForRequirement) {
                abilityParts.computeIfAbsent(ability, ignored -> new LinkedHashSet<>()).add(part);
                abilityCounts.put(ability, abilityParts.get(ability).size());
            }
        }

        public void addVariantActiveBlock(@NotNull BlockPos pos) {
            variantActiveBlocks.add(pos.toImmutable());
        }

        public <E, A> void emit(@NotNull StructureContributionKey<E, A> key,
                                @Nullable E value) {
            typedEmissions.computeIfAbsent(key, ignored -> new ArrayList<>())
                    .add(key.copyEmission(value));
        }

        @NotNull
        public StructureContribution build() {
            return new StructureContribution(this);
        }
    }
}
