package gregtech.common.blocks.properties;

import gregtech.api.GregTechAPI;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;

import net.minecraft.util.ResourceLocation;

import com.google.common.base.Optional;
import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PropertyMaterialTest {

    private static MarkerMaterialRegistry previousMarkerRegistry;

    @BeforeAll
    static void initMarkerRegistry() {
        previousMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
    }

    @AfterAll
    static void restoreMarkerRegistry() {
        GregTechAPI.markerMaterialRegistry = previousMarkerRegistry;
    }

    private static Material stubMaterial(String modid, String name) {
        return new Material(new ResourceLocation(modid, name)) {};
    }

    @Test
    void createOverloadsExposeAllowedValuesAndDoubleUnderscoreNames() {
        Material iron = stubMaterial("gregtech", "iron");
        Material steel = stubMaterial("gtqtcore", "dark_steel");

        PropertyMaterial fromCollection = PropertyMaterial.create("variant", Arrays.asList(iron, steel));
        PropertyMaterial fromArray = PropertyMaterial.create("variant", new Material[] { iron, steel });

        assertEquals("variant", fromCollection.getName());
        assertEquals(Material.class, fromCollection.getValueClass());
        assertEquals(ImmutableList.of(iron, steel), fromCollection.getAllowedValues());
        assertEquals(fromCollection.getAllowedValues(), fromArray.getAllowedValues());
        assertEquals("gregtech__iron", fromCollection.getName(iron));
        assertEquals("gtqtcore__dark_steel", fromCollection.getName(steel));
    }

    @Test
    void parseValueResolvesAllowedMaterialsAndFallsBackToNullMaterial() {
        Material iron = stubMaterial("gregtech", "iron");
        Material copper = stubMaterial("gregtech", "copper");
        PropertyMaterial property = PropertyMaterial.create("variant", Collections.singletonList(iron));

        IMaterialRegistryManager prevManager = GregTechAPI.materialManager;
        IMaterialRegistryManager manager = mock(IMaterialRegistryManager.class);
        when(manager.getMaterial("gregtech:iron")).thenReturn(iron);
        when(manager.getMaterial("iron")).thenReturn(iron);
        when(manager.getMaterial("gregtech:copper")).thenReturn(copper);
        when(manager.getMaterial("gregtech:unknown")).thenReturn(null);
        try {
            GregTechAPI.materialManager = manager;
            assertEquals(Optional.of(iron), property.parseValue("gregtech__iron"));
            assertEquals(Optional.of(iron), property.parseValue("iron"));
            assertSame(Materials.NULL, property.parseValue("gregtech__copper").get());
            assertSame(Materials.NULL, property.parseValue("gregtech__unknown").get());
        } finally {
            GregTechAPI.materialManager = prevManager;
        }
    }

    @Test
    void equalsAndHashCodeCoverIdentityClassSuperNameAndAllowedValues() {
        Material iron = stubMaterial("gregtech", "iron");
        Material copper = stubMaterial("gregtech", "copper");

        PropertyMaterial p1 = PropertyMaterial.create("variant", Arrays.asList(iron, copper));
        PropertyMaterial p2 = PropertyMaterial.create("variant", new Material[] { iron, copper });
        PropertyMaterial diffName = PropertyMaterial.create("other", Arrays.asList(iron, copper));
        PropertyMaterial diffValues = PropertyMaterial.create("variant", Collections.singletonList(iron));
        PropertyMaterial subclass = new PropertyMaterial("variant", Arrays.asList(iron, copper)) {};

        assertTrue(p1.equals(p1));
        assertEquals(p1, p2);
        assertEquals(p1.hashCode(), p2.hashCode());
        assertFalse(p1.equals(null));
        assertFalse(p1.equals("variant"));
        assertFalse(p1.equals(subclass));
        assertNotEquals(p1, diffName);
        assertNotEquals(p1, diffValues);
        assertNotEquals(p1.hashCode(), diffName.hashCode());
        assertNotEquals(p1.hashCode(), diffValues.hashCode());
    }
}
