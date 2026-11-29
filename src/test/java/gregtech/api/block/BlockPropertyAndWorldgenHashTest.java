package gregtech.api.block;

import gregtech.api.modules.IModuleManager;
import gregtech.api.util.virtualregistry.VirtualChest;
import gregtech.api.util.virtualregistry.entries.VirtualTank;
import gregtech.api.worldgen.config.BedrockFluidDepositDefinition;
import gregtech.api.worldgen.config.OreDepositDefinition;
import gregtech.common.blocks.properties.PropertyMaterial;
import gregtech.common.blocks.properties.PropertyStoneType;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.util.IStringSerializable;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class BlockPropertyAndWorldgenHashTest {

    private enum TestVariant implements IStringSerializable {
        ALPHA("alpha"),
        BETA("beta");

        private final String name;

        TestVariant(String name) {
            this.name = name;
        }

        @Override
        public @NotNull String getName() {
            return name;
        }
    }

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void propertyIntMapUsesArrayContentEqualsAndHashCode() {
        VariantBlock.PropertyIntMap<TestVariant> p1 = new VariantBlock.PropertyIntMap<>(
                "variant", Arrays.asList(TestVariant.ALPHA, TestVariant.BETA));
        VariantBlock.PropertyIntMap<TestVariant> p2 = new VariantBlock.PropertyIntMap<>(
                "variant", Arrays.asList(TestVariant.ALPHA, TestVariant.BETA));
        VariantBlock.PropertyIntMap<TestVariant> diffName = new VariantBlock.PropertyIntMap<>(
                "other", Arrays.asList(TestVariant.ALPHA, TestVariant.BETA));
        VariantBlock.PropertyIntMap<TestVariant> diffValues = new VariantBlock.PropertyIntMap<>(
                "variant", Collections.singletonList(TestVariant.ALPHA));

        assertEquals(p1, p2);
        assertEquals(p1.hashCode(), p2.hashCode());
        assertNotEquals(p1, diffName);
        assertNotEquals(p1, diffValues);
    }

    @Test
    void propertyMaterialAndStoneTypeRespectSuperNameInEquals() {
        PropertyMaterial matA1 = PropertyMaterial.create("mat_a", Collections.emptyList());
        PropertyMaterial matA2 = PropertyMaterial.create("mat_a", Collections.emptyList());
        PropertyMaterial matB = PropertyMaterial.create("mat_b", Collections.emptyList());
        assertEquals(matA1, matA2);
        assertEquals(matA1.hashCode(), matA2.hashCode());
        assertNotEquals(matA1, matB);

        PropertyStoneType stoneA1 = PropertyStoneType.create("stone_a", Collections.emptyList());
        PropertyStoneType stoneA2 = PropertyStoneType.create("stone_a", Collections.emptyList());
        PropertyStoneType stoneB = PropertyStoneType.create("stone_b", Collections.emptyList());
        assertEquals(stoneA1, stoneA2);
        assertEquals(stoneA1.hashCode(), stoneA2.hashCode());
        assertNotEquals(stoneA1, stoneB);
    }

    @Test
    void depositDefinitionsMatchHashCodeAndWorkAsMapKeys() {
        OreDepositDefinition ore1 = new OreDepositDefinition("overworld/test_iron");
        OreDepositDefinition ore2 = new OreDepositDefinition("overworld/test_iron");
        OreDepositDefinition oreOther = new OreDepositDefinition("overworld/test_copper");
        assertEquals(ore1, ore2);
        assertEquals(ore1.hashCode(), ore2.hashCode());
        assertNotEquals(ore1, oreOther);

        Map<OreDepositDefinition, String> oreMap = new HashMap<>();
        oreMap.put(ore1, "iron");
        assertEquals("iron", oreMap.get(ore2));

        BedrockFluidDepositDefinition fluid1 = new BedrockFluidDepositDefinition("overworld/test_oil");
        BedrockFluidDepositDefinition fluid2 = new BedrockFluidDepositDefinition("overworld/test_oil");
        BedrockFluidDepositDefinition fluidOther = new BedrockFluidDepositDefinition("overworld/test_gas");
        assertEquals(fluid1, fluid2);
        assertEquals(fluid1.hashCode(), fluid2.hashCode());
        assertNotEquals(fluid1, fluidOther);

        Map<BedrockFluidDepositDefinition, Integer> fluidMap = new HashMap<>();
        fluidMap.put(fluid1, 42);
        assertEquals(Integer.valueOf(42), fluidMap.get(fluid2));
    }

    @Test
    void virtualEntryAndVirtualTankMaintainSymmetryAndHashCode() {
        Fluid testFluid = RecipeUnitTestFixtures.testFluid("wave5_virtual_tank_fluid");
        VirtualTank tank1 = new VirtualTank();
        VirtualTank tank2 = new VirtualTank();
        VirtualChest chest = new VirtualChest();

        assertFalse(tank1.equals(chest));
        assertFalse(chest.equals(tank1));
        assertEquals(tank1, tank2);
        assertEquals(tank1.hashCode(), tank2.hashCode());

        tank1.setFluid(new FluidStack(testFluid, 1000));
        tank2.setFluid(new FluidStack(testFluid, 1000));
        assertEquals(tank1, tank2);
        assertEquals(tank1.hashCode(), tank2.hashCode());

        tank2.setFluid(new FluidStack(testFluid, 500));
        assertNotEquals(tank1, tank2);
    }
}
