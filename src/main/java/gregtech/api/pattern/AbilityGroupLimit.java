package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.MultiblockAbility;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Structure-wide count limit for a group of interchangeable multiblock abilities.
 *
 * <p>The display ability is intentionally separate from the matched abilities so
 * different domains (energy, items, fluids, etc.) can report distinct missing
 * requirement names even when each domain supports multiple concrete hatch types.
 */
public final class AbilityGroupLimit {

    private final MultiblockAbility<?> displayAbility;
    private final List<MultiblockAbility<?>> abilities;
    private final List<MultiblockAbility<?>> excludedCombination;
    private final int min;
    private final int max;

    public AbilityGroupLimit(@NotNull MultiblockAbility<?> displayAbility,
                             int min,
                             int max,
                             @NotNull List<MultiblockAbility<?>> abilities) {
        this(displayAbility, min, max, abilities, Collections.emptyList());
    }

    public AbilityGroupLimit(@NotNull MultiblockAbility<?> displayAbility,
                             int min,
                             int max,
                             @NotNull List<MultiblockAbility<?>> abilities,
                             @NotNull List<MultiblockAbility<?>> excludedCombination) {
        if (min < 0 || (max >= 0 && max < min)) {
            throw new IllegalArgumentException("Invalid ability group range [" + min + ", " + max + "]");
        }
        if (abilities.isEmpty()) {
            throw new IllegalArgumentException("Ability group must contain at least one ability");
        }
        this.displayAbility = displayAbility;
        this.min = min;
        this.max = max;
        this.abilities = Collections.unmodifiableList(new ArrayList<>(abilities));
        this.excludedCombination = excludedCombination.isEmpty() ? Collections.emptyList() :
                Collections.unmodifiableList(new ArrayList<>(excludedCombination));
    }

    @NotNull
    public MultiblockAbility<?> getDisplayAbility() {
        return displayAbility;
    }

    @NotNull
    public List<MultiblockAbility<?>> getAbilities() {
        return abilities;
    }

    public int getMin() {
        return min;
    }

    public int getMax() {
        return max;
    }

    boolean hasExclusion() {
        return !excludedCombination.isEmpty();
    }

    boolean excludes(@NotNull List<MultiblockAbility<?>> partAbilities) {
        return hasExclusion() && partAbilities.size() == excludedCombination.size()
                && partAbilities.containsAll(excludedCombination);
    }

    AbilityGroupLimit withMax(int max) {
        return this.max == max ? this : new AbilityGroupLimit(displayAbility, min, max, abilities, excludedCombination);
    }

    public boolean matchesAny(@NotNull List<MultiblockAbility<?>> partAbilities) {
        if (excludes(partAbilities)) return false;
        for (MultiblockAbility<?> ability : abilities) {
            if (partAbilities.contains(ability)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof AbilityGroupLimit)) {
            return false;
        }
        AbilityGroupLimit other = (AbilityGroupLimit) obj;
        return min == other.min
                && max == other.max
                && displayAbility.equals(other.displayAbility)
                && abilities.equals(other.abilities)
                && excludedCombination.equals(other.excludedCombination);
    }

    @Override
    public int hashCode() {
        int result = displayAbility.hashCode();
        result = 31 * result + abilities.hashCode();
        result = 31 * result + excludedCombination.hashCode();
        result = 31 * result + min;
        result = 31 * result + max;
        return result;
    }
}
