package gregtech.api.block;

import gregtech.api.GTValues;
import gregtech.api.items.toolitem.ToolClasses;
import gregtech.api.metatileentity.multiblock.CleanroomType;
import gregtech.api.unification.material.Material;

import net.minecraft.util.ResourceLocation;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlockApiInterfacesAndPropertiesTest {

    @Test
    void blockApiInterfacesExposeExpectedDefaultValues() {
        ICleanroomFilter filter = new ICleanroomFilter() {

            @Override
            public @Nullable CleanroomType getCleanroomType() {
                return CleanroomType.CLEANROOM;
            }

            @Override
            public int getTier() {
                return 2;
            }
        };
        IGlassTier glass = () -> 4;
        IStateHarvestLevel harvest = state -> 3;

        assertEquals(GTValues.LV, filter.getMinTier());
        assertEquals(CleanroomType.CLEANROOM, filter.getCleanroomType());
        assertEquals(2, filter.getTier());
        assertEquals(4, glass.getGlassTier());
        assertFalse(glass.isOpticalGlass());
        assertEquals(3, harvest.getHarvestLevel(null));
        assertEquals(ToolClasses.PICKAXE, harvest.getHarvestTool(null));
    }

    @Test
    void heatingCoilBlockStatsDefaultMethodsHandleNullAndNonNullMaterial() {
        Material material = new Material(new ResourceLocation("gregtech", "test_coil_mat")) {};
        material.setMaterialRGB(0x336699);

        IHeatingCoilBlockStats withoutMaterial = new TestCoilStats("empty", null);
        IHeatingCoilBlockStats withMaterial = new TestCoilStats("colored", material);

        assertEquals(0xFFFFFFFF, withoutMaterial.getColor());
        assertEquals(0x336699, withMaterial.getColor());
        assertNull(withoutMaterial.createModel(() -> true));
        assertNull(withMaterial.createModel(() -> false));
        assertEquals("empty", withoutMaterial.getName());
    }

    @Test
    void unlistedBooleanPropertyExposesNameTypeValidityAndFormatting() {
        UnlistedBooleanProperty property = new UnlistedBooleanProperty("active");

        assertEquals("active", property.getName());
        assertSame(Boolean.class, property.getType());
        assertTrue(property.isValid(Boolean.TRUE));
        assertTrue(property.isValid(Boolean.FALSE));
        assertTrue(property.isValid(null));
        assertEquals("true", property.valueToString(Boolean.TRUE));
        assertEquals("false", property.valueToString(Boolean.FALSE));
    }

    @Test
    void unlistedIntegerPropertyExposesNameTypeValidityAndFormatting() {
        UnlistedIntegerProperty property = new UnlistedIntegerProperty("harvest_level");

        assertEquals("harvest_level", property.getName());
        assertSame(Integer.class, property.getType());
        assertTrue(property.isValid(-1));
        assertTrue(property.isValid(0));
        assertTrue(property.isValid(42));
        assertTrue(property.isValid(null));
        assertEquals("-7", property.valueToString(-7));
        assertEquals("0", property.valueToString(0));
        assertEquals("15", property.valueToString(15));
    }

    @Test
    void unlistedStringPropertyExposesNameTypeValidityAndFormatting() {
        UnlistedStringProperty property = new UnlistedStringProperty("harvest_tool");

        assertEquals("harvest_tool", property.getName());
        assertSame(String.class, property.getType());
        assertTrue(property.isValid("wrench"));
        assertTrue(property.isValid(""));
        assertTrue(property.isValid(null));
        assertEquals("wrench", property.valueToString("wrench"));
        assertEquals("", property.valueToString(""));
        assertNull(property.valueToString(null));
    }

    private static final class TestCoilStats implements IHeatingCoilBlockStats {

        private final String name;
        private final Material material;

        private TestCoilStats(String name, @Nullable Material material) {
            this.name = name;
            this.material = material;
        }

        @Override
        public @NotNull String getName() {
            return name;
        }

        @Override
        public int getCoilTemperature() {
            return 1800;
        }

        @Override
        public int getLevel() {
            return 1;
        }

        @Override
        public int getEnergyDiscount() {
            return 1;
        }

        @Override
        public int getTier() {
            return 0;
        }

        @Override
        public @Nullable Material getMaterial() {
            return material;
        }
    }
}
