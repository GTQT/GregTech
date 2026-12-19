package gregtech.common.metatileentities.electric;

import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

class DisposableBatteryTypeTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void tearDown() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @ParameterizedTest
    @CsvSource({
            "ZINC_MANGANESE, 1, 20000000, 1",
            "LITHIUM_MANGANESE, 2, 80000000, 1",
            "NICKEL_CADMIUM, 3, 320000000, 2",
            "LEAD_ACID, 4, 1200000000, 2",
            "VANADIUM_FLOW, 5, 5000000000, 2",
            "LFP, 6, 20000000000, 2",
            "LCO, 7, 80000000000, 2",
            "NMC, 8, 320000000000, 2"
    })
    void batteryTypeExposesExactTierCapacityAndFreshByproducts(DisposableBatteryType type, int expectedTier,
                                                               long expectedEu, int expectedByproducts) {
        Material previousAcid = Materials.DilutedSulfuricAcid;
        try {
            Fluid fluid = RecipeUnitTestFixtures.testFluid("test_diluted_sulfuric_acid_battery");
            Material acidMock = Mockito.mock(Material.class);
            Mockito.when(acidMock.getFluid()).thenReturn(fluid);
            Materials.DilutedSulfuricAcid = acidMock;
            assertEquals(expectedTier, type.getTier());
            assertEquals(expectedEu, type.getMaxStoredEU());
            ItemStack[] first = type.createByproducts();
            ItemStack[] second = type.createByproducts();
            assertEquals(expectedByproducts, first.length);
            assertEquals(expectedByproducts, second.length);
            assertNotSame(first, second);
        } finally {
            Materials.DilutedSulfuricAcid = previousAcid;
        }
    }

    @Test
    void batteryTypeCountMatchesFullASeries() {
        DisposableBatteryType[] values = DisposableBatteryType.values();
        assertEquals(8, values.length);
        assertEquals(DisposableBatteryType.ZINC_MANGANESE, values[0]);
        assertEquals(DisposableBatteryType.NMC, values[values.length - 1]);
    }
}
