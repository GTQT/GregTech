package gregtech.api.worldgen.config;

import gregtech.api.unification.material.Material;

import net.minecraft.world.WorldProvider;

import java.util.Objects;
import java.util.function.Predicate;

/**
 * An independent small-ore definition. Small ores are generated once per chunk independently of ore veins.
 */
public final class SmallOreDefinition implements IWorldgenDefinition {

    private final String depositName;
    private final Material material;
    private final int minY;
    private final int maxY;
    private final int amount;
    private final Predicate<WorldProvider> dimensionFilter;

    SmallOreDefinition(String depositName, Material material, int minY, int maxY, int amount,
                       Predicate<WorldProvider> dimensionFilter) {
        this.depositName = Objects.requireNonNull(depositName, "Small ore name must not be null");
        this.material = Objects.requireNonNull(material, "Small ore material must not be null");
        this.minY = minY;
        this.maxY = maxY;
        this.amount = amount;
        this.dimensionFilter = Objects.requireNonNull(dimensionFilter, "Small ore dimension filter must not be null");
    }

    @Override
    public String getDepositName() {
        return depositName;
    }

    public Material getMaterial() {
        return material;
    }

    public int getMinY() {
        return minY;
    }

    public int getMaxY() {
        return maxY;
    }

    public int getAmount() {
        return amount;
    }

    public Predicate<WorldProvider> getDimensionFilter() {
        return dimensionFilter;
    }
}
