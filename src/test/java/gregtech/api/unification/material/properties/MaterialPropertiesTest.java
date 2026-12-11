package gregtech.api.unification.material.properties;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MaterialPropertiesTest {

    @Test
    void placeholderIsReplacedByGemAndItsRequiredDustProperty() {
        MaterialProperties properties = new MaterialProperties();
        properties.ensureSet(PropertyKey.EMPTY);
        assertTrue(properties.hasProperty(PropertyKey.EMPTY));
        GemProperty gem = new GemProperty();
        properties.setProperty(PropertyKey.GEM, gem);
        properties.verify();
        assertFalse(properties.hasProperty(PropertyKey.EMPTY));
        assertTrue(properties.hasProperty(PropertyKey.DUST));
        assertSame(gem, properties.getProperty(PropertyKey.GEM));
    }

    @Test
    void incompatiblePropertiesFailAtRegistrationOrVerification() {
        MaterialProperties properties = new MaterialProperties();
        assertThrows(ClassCastException.class, () -> properties.setProperty(PropertyKey.GEM, new DustProperty()));
        assertTrue(properties.isEmpty());
        properties.ensureSet(PropertyKey.INGOT);
        properties.ensureSet(PropertyKey.GEM);
        assertThrows(IllegalStateException.class, properties::verify);
        properties.removeProperty(PropertyKey.INGOT);
        properties.verify();
        assertFalse(properties.hasProperty(PropertyKey.INGOT));
    }

    @Test
    void unusableDefaultCannotPoisonThePropertyMap() {
        PropertyKey<IMaterialProperty> key = new PropertyKey<>("abstract", IMaterialProperty.class);
        MaterialProperties properties = new MaterialProperties();
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> properties.ensureSet(key));
        assertTrue(error.getMessage().contains("abstract"));
        assertTrue(error.getCause() instanceof ReflectiveOperationException);
        assertTrue(properties.isEmpty());
        properties.setProperty(key, new DustProperty());
        assertThrows(IllegalArgumentException.class, properties::verify);
    }
}
