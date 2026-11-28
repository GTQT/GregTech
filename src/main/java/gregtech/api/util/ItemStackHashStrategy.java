package gregtech.api.util;

import net.minecraft.item.ItemStack;

import it.unimi.dsi.fastutil.Hash;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * A configurable generator of hashing strategies, allowing for consideration of select properties of ItemStacks when
 * considering equality.
 */
public interface ItemStackHashStrategy extends Hash.Strategy<ItemStack> {

    /**
     * @return a builder object for producing a custom ItemStackHashStrategy.
     */
    static Builder builder() {
        return new Builder();
    }

    /**
     * Generates an ItemStackHash configured to compare every aspect of ItemStacks.
     *
     * @return the ItemStackHashStrategy as described above.
     */
    static ItemStackHashStrategy comparingAll() {
        return Builder.ALL;
    }

    /**
     * Generates an ItemStackHash configured to compare every aspect of ItemStacks except the number
     * of items in the stack.
     *
     * @return the ItemStackHashStrategy as described above.
     */
    static ItemStackHashStrategy comparingAllButCount() {
        return Builder.ALL_BUT_COUNT;
    }

    static ItemStackHashStrategy comparingItemDamageCount() {
        return Builder.ITEM_DAMAGE_COUNT;
    }

    /**
     * Builder pattern class for generating customized ItemStackHashStrategy
     */
    class Builder {

        private static final ItemStackHashStrategy ALL = new Builder()
                .compareItem(true)
                .compareCount(true)
                .compareDamage(true)
                .compareTag(true)
                .build();

        private static final ItemStackHashStrategy ALL_BUT_COUNT = new Builder()
                .compareItem(true)
                .compareDamage(true)
                .compareTag(true)
                .build();

        private static final ItemStackHashStrategy ITEM_DAMAGE_COUNT = new Builder()
                .compareItem(true)
                .compareDamage(true)
                .compareCount(true)
                .build();

        private boolean item, count, damage, tag, meta;

        /**
         * Defines whether the Item type should be considered for equality.
         *
         * @param choice {@code true} to consider this property, {@code false} to ignore it.
         * @return {@code this}
         */
        public Builder compareItem(boolean choice) {
            item = choice;
            return this;
        }

        /**
         * Defines whether stack size should be considered for equality.
         *
         * @param choice {@code true} to consider this property, {@code false} to ignore it.
         * @return {@code this}
         */
        public Builder compareCount(boolean choice) {
            count = choice;
            return this;
        }

        /**
         * Defines whether damage values should be considered for equality.
         *
         * @param choice {@code true} to consider this property, {@code false} to ignore it.
         * @return {@code this}
         */
        public Builder compareDamage(boolean choice) {
            damage = choice;
            return this;
        }

        /**
         * Defines whether metadata values should be considered for equality.
         *
         * @param choice {@code true} to consider this property, {@code false} to ignore it.
         * @return {@code this}
         */
        public Builder compareMetadata(boolean choice) {
            meta = choice;
            return this;
        }

        /**
         * Defines whether NBT Tags should be considered for equality.
         *
         * @param choice {@code true} to consider this property, {@code false} to ignore it.
         * @return {@code this}
         */
        public Builder compareTag(boolean choice) {
            tag = choice;
            return this;
        }

        /**
         * @return the ItemStackHashStrategy as configured by "compare" methods.
         */
        public ItemStackHashStrategy build() {
            final boolean compareItem = this.item;
            final boolean compareCount = this.count;
            final boolean compareDamage = this.damage;
            final boolean compareTag = this.tag;
            final boolean compareMeta = this.meta;
            return new ItemStackHashStrategy() {

                @Override
                public int hashCode(@Nullable ItemStack o) {
                    if (o == null || o.isEmpty()) {
                        return 0;
                    }
                    int hash = 1;
                    if (compareItem) hash = 31 * hash + o.getItem().hashCode();
                    if (compareCount) hash = 31 * hash + o.getCount();
                    if (compareDamage) hash = 31 * hash + o.getItemDamage();
                    if (compareTag) hash = 31 * hash + Objects.hashCode(o.getTagCompound());
                    if (compareMeta) hash = 31 * hash + o.getMetadata();
                    return hash;
                }

                @Override
                public boolean equals(@Nullable ItemStack a, @Nullable ItemStack b) {
                    if (a == null || a.isEmpty()) return b == null || b.isEmpty();
                    if (b == null || b.isEmpty()) return false;
                    if (a == b) return true;

                    return (!compareItem || a.getItem() == b.getItem()) &&
                            (!compareCount || a.getCount() == b.getCount()) &&
                            (!compareDamage || a.getItemDamage() == b.getItemDamage()) &&
                            (!compareMeta || a.getMetadata() == b.getMetadata()) &&
                            (!compareTag || Objects.equals(a.getTagCompound(), b.getTagCompound()));
                }
            };
        }
    }
}
