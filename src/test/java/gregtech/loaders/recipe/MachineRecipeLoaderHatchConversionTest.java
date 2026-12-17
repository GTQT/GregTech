package gregtech.loaders.recipe;

import gregtech.api.GTValues;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityMultiblockPart;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

@ExtendWith(HeadlessMteTestExtension.class)
class MachineRecipeLoaderHatchConversionTest {

    @Test
    void multiFluidHatchesRoundTripAcrossAllTiersWithoutCrossMixingNonupleAndSixteen() {
        int tiers = GTValues.OpV + 1;
        StubHatch[] quadIn = createSeries("quad_in", tiers, 100);
        StubHatch[] quadOut = createSeries("quad_out", tiers, 200);
        StubHatch[] nonIn = createSeries("non_in", tiers, 300);
        StubHatch[] nonOut = createSeries("non_out", tiers, 400);
        StubHatch[] sixIn = createSeries("six_in", tiers, 500);
        StubHatch[] sixOut = createSeries("six_out", tiers, 600);

        Map<String, Conversion> recipes = new HashMap<>();
        MachineRecipeLoader.registerMultiFluidHatchConversions(
                quadIn, quadOut, nonIn, nonOut, sixIn, sixOut,
                (name, out, in) -> assertNull(recipes.put(name, new Conversion(out.getMetadata(), in.getMetadata())),
                        "Duplicate key: " + name));

        for (int tier = GTValues.EV; tier <= GTValues.OpV; tier++) {
            assertRoundTrip(recipes, "quadruple_fluid_hatch", tier, 100 + tier, 200 + tier);
            assertRoundTrip(recipes, "nonuple_fluid_hatch", tier, 300 + tier, 400 + tier);
            assertRoundTrip(recipes, "sixteen_fluid_hatch", tier, 500 + tier, 600 + tier);
        }
    }

    private static void assertRoundTrip(Map<String, Conversion> recipes, String prefix, int tier,
                                        int importId, int exportId) {
        Conversion outToIn = recipes.get(prefix + "_output_to_input_" + tier);
        Conversion inToOut = recipes.get(prefix + "_input_to_output_" + tier);
        assertNotNull(outToIn, prefix + " missing output_to_input for tier " + tier);
        assertNotNull(inToOut, prefix + " missing input_to_output for tier " + tier);

        assertEquals(exportId, outToIn.inputId);
        assertEquals(importId, outToIn.outputId);
        assertEquals(importId, inToOut.inputId);
        assertEquals(exportId, inToOut.outputId);
    }

    private static StubHatch[] createSeries(String name, int tiers, int idBase) {
        StubHatch[] result = new StubHatch[tiers];
        for (int tier = GTValues.EV; tier < tiers; tier++) {
            result[tier] = new StubHatch(name + "_" + tier, tier, idBase + tier);
        }
        return result;
    }

    private static final class Conversion {

        final int outputId;
        final int inputId;

        Conversion(int outputId, int inputId) {
            this.outputId = outputId;
            this.inputId = inputId;
        }
    }

    private static final class StubHatch extends MetaTileEntityMultiblockPart {

        private final int markerId;

        StubHatch(String name, int tier, int markerId) {
            super(new ResourceLocation("gregtech", "unit_test_" + name), tier);
            this.markerId = markerId;
        }

        @Override
        public ItemStack getStackForm(int amount) {
            return new ItemStack(Items.IRON_INGOT, amount, markerId);
        }

        @Override
        public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
            return this;
        }
    }
}
