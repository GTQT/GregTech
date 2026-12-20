package gregtech.api.unification.material.properties;

import gregtech.api.fluids.store.FluidStorageKeys;
import gregtech.api.unification.material.Material;

import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NuclearAndHazardPropertiesTest {

    @Test
    @SuppressWarnings("deprecation")
    void hazardSubclassesAcceptFiniteNonNegativeAndRejectNaNNegativeAndInfinity() {
        ColdProperty cold = new ColdProperty(0.0f);
        RadioactiveProperty rad = new RadioactiveProperty(2.5f);
        ToxicProperty tox = new ToxicProperty(1.5f);
        assertEquals(0.0f, cold.getColdDamage());
        assertEquals(1.25f, new ColdProperty(1.25f).getColdDamage());
        assertEquals(2.5f, rad.getRadioactivity());
        assertEquals(1.5f, tox.getToxicity());
        MaterialProperties mp = new MaterialProperties();
        rad.verifyProperty(mp);
        assertFalse(mp.hasProperty(PropertyKey.DUST));
        assertThrows(IllegalArgumentException.class, () -> new ColdProperty(-0.1f));
        assertThrows(IllegalArgumentException.class, () -> new RadioactiveProperty(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> new ToxicProperty(Float.POSITIVE_INFINITY));
    }

    @Test
    void fissionFuelPropertyBuilderExposesNumericStatsAndMultipliers() {
        FissionFuelProperty f = FissionFuelProperty.builder("u235", 1500, 3600, 1.5)
                .slowNeutronCaptureCrossSection(0.2).fastNeutronCaptureCrossSection(0.1)
                .slowNeutronFissionCrossSection(0.8).fastNeutronFissionCrossSection(0.4)
                .releasedNeutrons(3.0).requiredNeutrons(2.0).releasedHeatEnergy(200.0)
                .decayRate(0.05).build();
        assertEquals("u235", f.getId());
        assertEquals(1500, f.getMaxTemperature());
        assertEquals(3600, f.getDuration());
        assertEquals(1.5, f.getNeutronGenerationTime());
        assertEquals(0.2, f.getSlowNeutronCaptureCrossSection());
        assertEquals(0.1, f.getFastNeutronCaptureCrossSection());
        assertEquals(0.8, f.getSlowNeutronFissionCrossSection());
        assertEquals(0.4, f.getFastNeutronFissionCrossSection());
        assertEquals(3.0, f.getReleasedNeutrons());
        assertEquals(2.0, f.getRequiredNeutrons());
        assertEquals(200.0, f.getReleasedHeatEnergy());
        assertEquals(0.05, f.getDecayRate());
        assertEquals(0.6, f.getFastFissionMultiplier(), 1e-9);
        assertEquals(1.2, f.getSlowFissionMultiplier(), 1e-9);
    }

    @Test
    void fissionFuelPropertyManagesDepletedSuppliersAndRequiresDust() {
        Function<Double, ItemStack> dep = ratio -> ItemStack.EMPTY;
        Supplier<List<ItemStack>> all = Collections::emptyList;
        FissionFuelProperty f = FissionFuelProperty.builder()
                .depletedFuelSupplier(dep).allDepletedFuels(all).build();
        assertSame(dep, f.getDepletedFuelSupplier());
        assertSame(ItemStack.EMPTY, f.getDepletedFuel(0.5));
        assertTrue(f.getDepletedFuels().isEmpty());
        f.setDepletedFuelSupplier(r -> ItemStack.EMPTY);
        f.setAllDepletedFuels(all);
        MaterialProperties mp = new MaterialProperties();
        f.verifyProperty(mp);
        assertTrue(mp.hasProperty(PropertyKey.DUST));
    }

    @Test
    void fissionFuelStabilityBracketsMatchExactThresholds() {
        assertEquals(0, FissionFuelProperty.builder().neutronGenerationTime(2.01).build().getNeutronGenerationTimeCategory());
        assertEquals(1, FissionFuelProperty.builder().neutronGenerationTime(2.0).build().getNeutronGenerationTimeCategory());
        assertEquals(1, FissionFuelProperty.builder().neutronGenerationTime(1.26).build().getNeutronGenerationTimeCategory());
        assertEquals(2, FissionFuelProperty.builder().neutronGenerationTime(1.25).build().getNeutronGenerationTimeCategory());
        assertEquals(2, FissionFuelProperty.builder().neutronGenerationTime(0.91).build().getNeutronGenerationTimeCategory());
        assertEquals(3, FissionFuelProperty.builder().neutronGenerationTime(0.9).build().getNeutronGenerationTimeCategory());
    }

    @Test
    void coolantAndModeratorPropertiesExposeFieldsAndVerifyBaseTypes() {
        Fluid hotFluid = new Fluid("ut_hot_coolant", null, null);
        Material coldMat = new Material(new ResourceLocation("test", "cold_c")) {};
        Material hotMat = new Material(new ResourceLocation("test", "hot_c")) {};
        hotMat.getProperties().setProperty(PropertyKey.FLUID, new FluidProperty());
        hotMat.getProperties().getProperty(PropertyKey.FLUID).store(FluidStorageKeys.LIQUID, hotFluid);
        CoolantProperty c = new CoolantProperty(coldMat, hotMat, FluidStorageKeys.LIQUID, 0.5, 1.2, 373, 2260, 4184);
        c.setAccumulatesHydrogen(true).setFastAbsorptionFactor(0.1).setSlowAbsorptionFactor(0.2);
        assertTrue(c.accumulatesHydrogen());
        assertEquals(0.1, c.getFastAbsorptionFactor());
        assertEquals(0.2, c.getSlowAbsorptionFactor());
        assertSame(FluidStorageKeys.LIQUID, c.getCoolantKey());
        assertSame(hotFluid, c.getHotCoolant());
        assertEquals(coldMat.getMass(), c.getMass());
        MaterialProperties mp = new MaterialProperties();
        assertThrows(IllegalStateException.class, () -> c.verifyProperty(mp));
        mp.setProperty(PropertyKey.FLUID, new FluidProperty(FluidStorageKeys.LIQUID, new gregtech.api.fluids.FluidBuilder()));
        c.verifyProperty(mp);
        assertTrue(mp.hasProperty(PropertyKey.FLUID));

        ModeratorProperty mod = ModeratorProperty.builder()
                .maxTemperature(1200).moderationFactor(0.9).absorptionFactor(0.05).build();
        assertEquals(1200, mod.getMaxTemperature());
        assertEquals(0.9, mod.getModerationFactor());
        assertEquals(0.05, mod.getAbsorptionFactor());
        MaterialProperties modMp = new MaterialProperties();
        mod.verifyProperty(modMp);
        assertTrue(modMp.hasProperty(PropertyKey.DUST));
    }
}
