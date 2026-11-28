package gregtech.api.recipes.map;

import org.jetbrains.annotations.NotNull;

public abstract class AbstractMapIngredient {

    protected final Class<? extends AbstractMapIngredient> objClass;

    private int hash;
    private boolean hashed = false;

    protected AbstractMapIngredient() {
        this.objClass = getClass();
    }

    protected abstract int hash();

    @Override
    public final int hashCode() {
        if (!hashed) {
            hash = hash();
            hashed = true;
        }
        return hash;
    }

    protected final void invalidate() {
        this.hashed = false;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj instanceof AbstractMapIngredient) {
            return this.objClass == ((AbstractMapIngredient) obj).objClass;
        }
        return false;
    }

    public boolean isSpecialIngredient() {
        return false;
    }

    /**
     * Canonical bucket hash used by {@link Branch} for O(1) lookup of special predicate ingredients.
     * Both a stored recipe rule and any lookup ingredient that could match it must share the same bucket.
     */
    public int specialBucketHashCode() {
        return hashCode();
    }

    /**
     * Symmetric canonical bucket equivalence paired with {@link #specialBucketHashCode()}.
     * Callers ensure {@code this.objClass == other.objClass}.
     */
    public boolean sameSpecialBucket(@NotNull AbstractMapIngredient other) {
        return equals(other);
    }

    /**
     * Evaluates whether this stored recipe ingredient matches a runtime lookup ingredient.
     */
    public boolean matchesLookup(@NotNull AbstractMapIngredient lookup) {
        return equals(lookup);
    }
}
