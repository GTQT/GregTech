package gregtech.api.worldgen.config;

import gregtech.api.unification.material.Material;

import net.minecraft.world.WorldProvider;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;

import java.util.Objects;
import java.util.function.Predicate;

/**
 * Builder for independent small ores. Definitions are registered from Java code, matching the vein definitions.
 */
public final class SmallOreBuilder {

    private final String depositName;
    private Material material;
    private int minY;
    private int maxY;
    private int amount;
    private Predicate<WorldProvider> dimensionFilter = provider -> false;

    private SmallOreBuilder(String depositName) {
        this.depositName = Objects.requireNonNull(depositName, "Small ore name must not be null");
    }

    public static SmallOreBuilder definitionBuilder(String depositName) {
        return new SmallOreBuilder(depositName);
    }

    public SmallOreBuilder material(Material material) {
        this.material = material;
        return this;
    }

    public SmallOreBuilder heightRange(int minY, int maxY) {
        this.minY = minY;
        this.maxY = maxY;
        return this;
    }

    public SmallOreBuilder amount(int amount) {
        this.amount = amount;
        return this;
    }

    /**
     * Enables this small ore in any of the given dimension IDs. Multiple calls are combined with OR.
     */
    public SmallOreBuilder enableInDim(int... dimensionIds) {
        IntSet ids = new IntOpenHashSet();
        for (int dimensionId : dimensionIds) {
            ids.add(dimensionId);
        }
        return enableInDim(provider -> ids.contains(provider.getDimension()));
    }

    /**
     * Enables this small ore in any of the given dimension type names. Multiple calls are combined with OR.
     */
    public SmallOreBuilder enableInDim(String... dimensionNames) {
        Predicate<WorldProvider> filter = provider -> false;
        for (String dimensionName : dimensionNames) {
            filter = filter.or(WorldConfigUtils.predicateDimensionName(dimensionName));
        }
        return enableInDim(filter);
    }

    public SmallOreBuilder dimensionFilter(Predicate<WorldProvider> filter) {
        this.dimensionFilter = filter;
        return this;
    }

    private SmallOreBuilder enableInDim(Predicate<WorldProvider> filter) {
        this.dimensionFilter = this.dimensionFilter.or(filter);
        return this;
    }

    public SmallOreDefinition build() {
        if (material == null) {
            throw new IllegalStateException("Small ore " + depositName + " doesn't have a material!");
        }
        return new SmallOreDefinition(
                depositName,
                material,
                minY,
                Math.max(minY + 1, maxY),
                Math.max(1, amount),
                dimensionFilter);
    }

    public void buildAndRegister(WorldGenRegistry registry) {
        registry.addSmallOreDefinition(build());
    }
}
