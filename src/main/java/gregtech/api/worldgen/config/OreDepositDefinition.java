package gregtech.api.worldgen.config;

import gregtech.api.unification.ore.StoneType;
import gregtech.api.util.WorldBlockPredicate;
import gregtech.api.worldgen.filler.BlockFiller;
import gregtech.api.worldgen.populator.IVeinPopulator;
import gregtech.api.worldgen.shape.ShapeGenerator;

import net.minecraft.world.WorldProvider;
import net.minecraft.world.biome.Biome;

import java.util.Arrays;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;

public class OreDepositDefinition implements IWorldgenDefinition {

    public static final Function<Biome, Integer> NO_BIOME_INFLUENCE = biome -> 0;
    public static final Predicate<WorldProvider> PREDICATE_SURFACE_WORLD = WorldProvider::isSurfaceWorld;
    public static final WorldBlockPredicate PREDICATE_STONE_TYPE = (state, world, pos) -> StoneType
            .computeStoneType(state, world, pos) != null;

    private final String depositName;

    private int weight;
    private int priority;
    private float density;
    private String assignedName;
    private String description;
    private final int[] heightLimit = new int[] { Integer.MIN_VALUE, Integer.MAX_VALUE };
    /** Height range used in worlds with an extended vertical span (see {@link #getHeightLimit(boolean)}). */
    private final int[] deepHeightLimit = new int[] { Integer.MIN_VALUE, Integer.MAX_VALUE };
    private boolean countAsVein = true;

    private Function<Biome, Integer> biomeWeightModifier = NO_BIOME_INFLUENCE;
    private Predicate<WorldProvider> dimensionFilter = PREDICATE_SURFACE_WORLD;
    private WorldBlockPredicate generationPredicate = PREDICATE_STONE_TYPE;
    private IVeinPopulator veinPopulator;

    private BlockFiller blockFiller;
    private ShapeGenerator shapeGenerator;

    public OreDepositDefinition(String depositName) {
        this.depositName = depositName;
    }

    @Override
    public String getDepositName() {
        return depositName;
    }

    public String getAssignedName() {
        return assignedName;
    }

    public String getDescription() {
        return description;
    }

    public int getWeight() {
        return weight;
    }

    public float getDensity() {
        return density;
    }

    public int getPriority() {
        return priority;
    }

    public boolean isVein() {
        return countAsVein;
    }

    public boolean checkInHeightLimit(int yLevel) {
        return yLevel >= heightLimit[0] && yLevel <= heightLimit[1];
    }

    /**
     * @param extended {@code true} for worlds with an extended vertical span (Y=-64..319)
     * @return the height range that applies to the given world kind
     */
    public int[] getHeightLimit(boolean extended) {
        return extended ? deepHeightLimit : heightLimit;
    }

    /**
     * @return the height range used in extended height worlds (Farmer's Future Delight's Caves &amp; Cliffs)
     */
    public int[] getDeepHeightLimit() {
        return deepHeightLimit;
    }

    public int[] getHeightLimit() {
        return heightLimit;
    }

    public int getMinimumHeight() {
        return heightLimit[0];
    }

    public int getMaximumHeight() {
        return heightLimit[1];
    }

    public Function<Biome, Integer> getBiomeWeightModifier() {
        return biomeWeightModifier;
    }

    public Predicate<WorldProvider> getDimensionFilter() {
        return dimensionFilter;
    }

    public WorldBlockPredicate getGenerationPredicate() {
        return generationPredicate;
    }

    public IVeinPopulator getVeinPopulator() {
        return veinPopulator;
    }

    public BlockFiller getBlockFiller() {
        return blockFiller;
    }

    public ShapeGenerator getShapeGenerator() {
        return shapeGenerator;
    }

    // === Package-private setters, used by DepositBuilder ===

    void setWeight(int weight) {
        this.weight = weight;
    }

    void setPriority(int priority) {
        this.priority = priority;
    }

    void setDensity(float density) {
        this.density = density;
    }

    void setAssignedName(String assignedName) {
        this.assignedName = assignedName;
    }

    void setDescription(String description) {
        this.description = description;
    }

    void setHeightLimit(int minHeight, int maxHeight) {
        this.heightLimit[0] = minHeight;
        this.heightLimit[1] = maxHeight;
    }

    void setDeepHeightLimit(int minHeight, int maxHeight) {
        this.deepHeightLimit[0] = minHeight;
        this.deepHeightLimit[1] = maxHeight;
    }

    void setCountAsVein(boolean countAsVein) {
        this.countAsVein = countAsVein;
    }

    void setBiomeWeightModifier(Function<Biome, Integer> biomeWeightModifier) {
        this.biomeWeightModifier = biomeWeightModifier;
    }

    void setDimensionFilter(Predicate<WorldProvider> dimensionFilter) {
        this.dimensionFilter = dimensionFilter;
    }

    void setGenerationPredicate(WorldBlockPredicate generationPredicate) {
        this.generationPredicate = generationPredicate;
    }

    void setVeinPopulator(IVeinPopulator veinPopulator) {
        this.veinPopulator = veinPopulator;
    }

    void setBlockFiller(BlockFiller blockFiller) {
        this.blockFiller = blockFiller;
    }

    void setShapeGenerator(ShapeGenerator shapeGenerator) {
        this.shapeGenerator = shapeGenerator;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj)
            return true;
        if (obj == null || getClass() != obj.getClass())
            return false;

        OreDepositDefinition objDeposit = (OreDepositDefinition) obj;
        if (!Objects.equals(this.depositName, objDeposit.depositName))
            return false;
        if (this.weight != objDeposit.weight)
            return false;
        if (Float.compare(this.density, objDeposit.density) != 0)
            return false;
        if (this.priority != objDeposit.priority)
            return false;
        if (this.countAsVein != objDeposit.countAsVein)
            return false;
        if (!Arrays.equals(this.heightLimit, objDeposit.heightLimit))
            return false;
        if (!Arrays.equals(this.deepHeightLimit, objDeposit.deepHeightLimit))
            return false;
        if (!Objects.equals(this.assignedName, objDeposit.assignedName))
            return false;
        if (!Objects.equals(this.description, objDeposit.description))
            return false;
        if (!Objects.equals(this.biomeWeightModifier, objDeposit.biomeWeightModifier))
            return false;
        if (!Objects.equals(this.dimensionFilter, objDeposit.dimensionFilter))
            return false;
        if (!Objects.equals(this.generationPredicate, objDeposit.generationPredicate))
            return false;
        return Objects.equals(this.veinPopulator, objDeposit.veinPopulator);
    }

    @Override
    public int hashCode() {
        int hash = Objects.hashCode(this.depositName);
        hash = 31 * hash + this.weight;
        hash = 31 * hash + Float.hashCode(this.density);
        hash = 31 * hash + this.priority;
        hash = 31 * hash + (this.countAsVein ? 1 : 0);
        hash = 31 * hash + Arrays.hashCode(this.heightLimit);
        hash = 31 * hash + Arrays.hashCode(this.deepHeightLimit);
        hash = 31 * hash + Objects.hashCode(this.assignedName);
        hash = 31 * hash + Objects.hashCode(this.description);
        hash = 31 * hash + Objects.hashCode(this.biomeWeightModifier);
        hash = 31 * hash + Objects.hashCode(this.dimensionFilter);
        hash = 31 * hash + Objects.hashCode(this.generationPredicate);
        hash = 31 * hash + Objects.hashCode(this.veinPopulator);
        return hash;
    }
}
