package gregtech.api.recipes.map;

import gregtech.api.recipes.Recipe;

import it.unimi.dsi.fastutil.Hash;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenCustomHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

public class Branch {

    public static final class SpecialNode {

        private final AbstractMapIngredient key;
        private Either<Recipe, Branch> value;

        public SpecialNode(@NotNull AbstractMapIngredient key, @NotNull Either<Recipe, Branch> value) {
            this.key = key;
            this.value = value;
        }

        @NotNull
        public AbstractMapIngredient getKey() {
            return key;
        }

        @NotNull
        public Either<Recipe, Branch> getValue() {
            return value;
        }

        void setValue(@NotNull Either<Recipe, Branch> value) {
            this.value = value;
        }
    }

    private static final Hash.Strategy<AbstractMapIngredient> SPECIAL_BUCKET_STRATEGY = new Hash.Strategy<>() {

        @Override
        public int hashCode(AbstractMapIngredient o) {
            return o == null ? 0 : o.specialBucketHashCode();
        }

        @Override
        public boolean equals(AbstractMapIngredient a, AbstractMapIngredient b) {
            if (a == b) return true;
            if (a == null || b == null || a.objClass != b.objClass) return false;
            return a.sameSpecialBucket(b);
        }
    };

    // Exact symmetric keys (ItemStack without NBTMatcher, OreDict without NBTMatcher, Fluid).
    private Map<AbstractMapIngredient, Either<Recipe, Branch>> nodes;
    // Predicate-matched special keys bucketed O(1) by canonical key (e.g. (Item, meta) or oreId).
    private Map<AbstractMapIngredient, List<SpecialNode>> specialNodes;

    public Stream<Recipe> getRecipes(boolean filterHidden) {
        Stream<Recipe> stream = null;
        if (nodes != null) {
            stream = nodes.values().stream()
                    .flatMap(either -> either.map(Stream::of, right -> right.getRecipes(filterHidden)));
        }
        if (specialNodes != null) {
            Stream<Recipe> specialStream = specialNodes.values().stream()
                    .flatMap(List::stream)
                    .map(SpecialNode::getValue)
                    .flatMap(either -> either.map(Stream::of, right -> right.getRecipes(filterHidden)));
            stream = stream == null ? specialStream : Stream.concat(stream, specialStream);
        }
        if (stream == null) {
            return Stream.empty();
        }
        if (filterHidden) {
            stream = stream.filter(t -> !t.isHidden());
        }
        return stream;
    }

    public boolean isEmptyBranch() {
        return (nodes == null || nodes.isEmpty()) && (specialNodes == null || specialNodes.isEmpty());
    }

    public void clear() {
        if (nodes != null) {
            nodes.clear();
        }
        if (specialNodes != null) {
            specialNodes.clear();
        }
    }

    @NotNull
    public Map<AbstractMapIngredient, Either<Recipe, Branch>> getNodes() {
        if (nodes == null) {
            nodes = new Object2ObjectOpenHashMap<>(2);
        }
        return nodes;
    }

    @NotNull
    public Map<AbstractMapIngredient, List<SpecialNode>> getSpecialNodes() {
        if (specialNodes == null) {
            specialNodes = new Object2ObjectOpenCustomHashMap<>(2, SPECIAL_BUCKET_STRATEGY);
        }
        return specialNodes;
    }

    @Nullable
    public Either<Recipe, Branch> getNode(@NotNull AbstractMapIngredient key) {
        return nodes == null ? null : nodes.get(key);
    }

    @Nullable
    public List<SpecialNode> getSpecialBucket(@NotNull AbstractMapIngredient key) {
        return specialNodes == null ? null : specialNodes.get(key);
    }

    @Nullable
    public Either<Recipe, Branch> getExactSpecialNode(@NotNull AbstractMapIngredient rule) {
        List<SpecialNode> bucket = getSpecialBucket(rule);
        if (bucket == null) return null;
        for (int i = 0; i < bucket.size(); i++) {
            SpecialNode node = bucket.get(i);
            if (node.key.equals(rule)) {
                return node.value;
            }
        }
        return null;
    }

    @Nullable
    public Either<Recipe, Branch> computeSpecialNode(@NotNull AbstractMapIngredient rule,
                                                     @NotNull UnaryOperator<@Nullable Either<Recipe, Branch>> remapping) {
        Map<AbstractMapIngredient, List<SpecialNode>> map = getSpecialNodes();
        List<SpecialNode> bucket = map.get(rule);
        if (bucket != null) {
            for (int i = 0; i < bucket.size(); i++) {
                SpecialNode node = bucket.get(i);
                if (node.key.equals(rule)) {
                    Either<Recipe, Branch> next = remapping.apply(node.value);
                    if (next == null) {
                        bucket.remove(i);
                        if (bucket.isEmpty()) {
                            map.remove(rule);
                        }
                    } else {
                        node.setValue(next);
                    }
                    return next;
                }
            }
        }
        Either<Recipe, Branch> created = remapping.apply(null);
        if (created != null) {
            if (bucket == null) {
                bucket = new ObjectArrayList<>(2);
                map.put(rule, bucket);
            }
            bucket.add(new SpecialNode(rule, created));
        }
        return created;
    }

    public void removeExactSpecialNode(@NotNull AbstractMapIngredient rule) {
        if (specialNodes == null) return;
        List<SpecialNode> bucket = specialNodes.get(rule);
        if (bucket == null) return;
        for (int i = 0; i < bucket.size(); i++) {
            if (bucket.get(i).key.equals(rule)) {
                bucket.remove(i);
                if (bucket.isEmpty()) {
                    specialNodes.remove(rule);
                }
                return;
            }
        }
    }
}
