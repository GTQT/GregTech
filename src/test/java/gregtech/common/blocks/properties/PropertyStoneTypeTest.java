package gregtech.common.blocks.properties;

import gregtech.api.unification.ore.StoneType;

import com.google.common.base.Optional;
import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class PropertyStoneTypeTest {

    @Test
    void createOverloadsExposeAllowedValuesMetadataAndAbsentLookup() {
        StoneType stoneA = mock(StoneType.class);
        StoneType stoneB = mock(StoneType.class);

        PropertyStoneType fromCollection = PropertyStoneType.create("stone_type", Arrays.asList(stoneA, stoneB));
        PropertyStoneType fromArray = PropertyStoneType.create("stone_type", new StoneType[] { stoneA, stoneB });

        assertEquals("stone_type", fromCollection.getName());
        assertEquals(StoneType.class, fromCollection.getValueClass());
        assertEquals(ImmutableList.of(stoneA, stoneB), fromCollection.getAllowedValues());
        assertEquals(fromCollection.getAllowedValues(), fromArray.getAllowedValues());
        assertNull(fromCollection.getName(stoneA));
        assertEquals(Optional.absent(), fromCollection.parseValue("__nonexistent_stone_type__"));
    }

    @Test
    void equalsAndHashCodeCoverIdentityClassSuperNameAndAllowedValues() {
        StoneType stoneA = mock(StoneType.class);
        StoneType stoneB = mock(StoneType.class);

        PropertyStoneType p1 = PropertyStoneType.create("stone_type", Arrays.asList(stoneA, stoneB));
        PropertyStoneType p2 = PropertyStoneType.create("stone_type", new StoneType[] { stoneA, stoneB });
        PropertyStoneType diffName = PropertyStoneType.create("other_stone", Arrays.asList(stoneA, stoneB));
        PropertyStoneType diffValues = PropertyStoneType.create("stone_type", Collections.singletonList(stoneA));
        PropertyStoneType subclass = new PropertyStoneType("stone_type", Arrays.asList(stoneA, stoneB)) {};

        assertTrue(p1.equals(p1));
        assertEquals(p1, p2);
        assertEquals(p1.hashCode(), p2.hashCode());
        assertFalse(p1.equals(null));
        assertFalse(p1.equals("stone_type"));
        assertFalse(p1.equals(subclass));
        assertNotEquals(p1, diffName);
        assertNotEquals(p1, diffValues);
        assertNotEquals(p1.hashCode(), diffName.hashCode());
        assertNotEquals(p1.hashCode(), diffValues.hashCode());
    }
}
