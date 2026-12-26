package gregtech.integration.tconstruct.materials;

import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.properties.PropertyKey;

/**
 * Broad material family used to select a family-specific trait pool.
 *
 * <p>
 * A material belongs to exactly one family so that a gemstone never receives metal-pool traits (and vice versa).
 * Polymer/rubber is checked first because a rubber tool should use the rubber pool even if it also carries an ingot
 * property. Alloy means an ingot material composed of at least two components; remaining ingot materials are simple
 * metals.
 */
public enum MaterialFamily {

    POLYMER,
    GEM,
    ALLOY,
    METAL,
    OTHER;

    public static MaterialFamily of(Material material) {
        if (material.hasProperty(PropertyKey.POLYMER)) return POLYMER;
        if (material.hasProperty(PropertyKey.GEM)) return GEM;
        if (material.hasProperty(PropertyKey.INGOT)) {
            return material.getMaterialComponents().size() >= 2 ? ALLOY : METAL;
        }
        return OTHER;
    }
}
