package gregtech.api.fluids.store;

import gregtech.api.GregTechAPI;
import gregtech.api.fluids.FluidBuilder;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.material.registry.MaterialRegistry;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FluidStorageCompositeTest {

    private IMaterialRegistryManager prevManager;

    @BeforeEach
    void setUp() {
        prevManager = GregTechAPI.materialManager;
        IMaterialRegistryManager manager = Mockito.mock(IMaterialRegistryManager.class);
        MaterialRegistry registry = Mockito.mock(MaterialRegistry.class);
        Mockito.when(manager.canModifyMaterials()).thenReturn(true);
        Mockito.when(manager.getRegistry(Mockito.anyString())).thenReturn(registry);
        GregTechAPI.materialManager = manager;
    }

    @AfterEach
    void tearDown() {
        GregTechAPI.materialManager = prevManager;
    }

    @Test
    void fluidStorageImplSupportsOrderIndependentLookupAndDuplicateFailFast() {
        FluidStorageImpl storage = new FluidStorageImpl();
        FluidBuilder builder = new FluidBuilder();
        List<FluidStorageKey> canonical = Arrays.asList(
                FluidStorageKeys.GAS, FluidStorageKeys.HIGH_TEMPERATURE, FluidStorageKeys.HIGH_PRESSURE);
        List<FluidStorageKey> shuffled = Arrays.asList(
                FluidStorageKeys.HIGH_PRESSURE, FluidStorageKeys.GAS, FluidStorageKeys.HIGH_TEMPERATURE);

        storage.enqueueRegistration(canonical, builder);
        assertSame(builder, storage.getQueuedBuilder(shuffled));
        assertThrows(IllegalArgumentException.class, () -> storage.enqueueRegistration(shuffled, new FluidBuilder()));

        Fluid stored = new Fluid("ut_fsc_stored", null, null);
        storage.store(Arrays.asList(FluidStorageKeys.LIQUID, FluidStorageKeys.LOW_TEMPERATURE), stored);
        assertSame(stored, storage.get(Arrays.asList(FluidStorageKeys.LOW_TEMPERATURE, FluidStorageKeys.LIQUID)));

        assertThrows(IllegalArgumentException.class, () -> storage.enqueueRegistration((FluidStorageKey) null, builder));
        assertThrows(IllegalArgumentException.class, () -> storage.enqueueRegistration(canonical, null));
        assertThrows(IllegalArgumentException.class, () -> storage.getQueuedBuilder((FluidStorageKey) null));
        assertThrows(IllegalArgumentException.class, () -> storage.get((FluidStorageKey) null));
        assertThrows(IllegalArgumentException.class, () -> storage.store((FluidStorageKey) null, stored));
        assertThrows(IllegalArgumentException.class, () -> storage.store(canonical, null));
    }

    @Test
    void fluidStorageImplDispatchesSingleVsMultiKeyAndOrdersPlasmaAfterBase() {
        FluidStorageImpl storage = new FluidStorageImpl();
        List<String> order = new ArrayList<>();
        RecordingFluidBuilder plasmaSingle = new RecordingFluidBuilder("plasma", order);
        RecordingFluidBuilder plasmaHot = new RecordingFluidBuilder("plasma_hot", order);
        RecordingFluidBuilder gasSingle = new RecordingFluidBuilder("gas", order);
        RecordingFluidBuilder gasHotHp = new RecordingFluidBuilder("gas_hot_hp", order);
        List<FluidStorageKey> hotHpGasKeys = Arrays.asList(
                FluidStorageKeys.HIGH_PRESSURE, FluidStorageKeys.GAS, FluidStorageKeys.HIGH_TEMPERATURE);

        storage.enqueueRegistration(FluidStorageKeys.PLASMA, plasmaSingle);
        storage.enqueueRegistration(Arrays.asList(FluidStorageKeys.HIGH_TEMPERATURE, FluidStorageKeys.PLASMA), plasmaHot);
        storage.enqueueRegistration(FluidStorageKeys.GAS, gasSingle);
        storage.enqueueRegistration(hotHpGasKeys, gasHotHp);
        storage.registerFluids(Material.builder(1, new ResourceLocation("test", "fsc_dispatch")).build());

        assertFalse(gasSingle.usedBuildWithKeys);
        assertFalse(plasmaSingle.usedBuildWithKeys);
        assertTrue(gasHotHp.usedBuildWithKeys);
        assertTrue(plasmaHot.usedBuildWithKeys);
        assertEquals(Arrays.asList(
                FluidStorageKeys.GAS, FluidStorageKeys.HIGH_TEMPERATURE, FluidStorageKeys.HIGH_PRESSURE),
                gasHotHp.recordedKeys);
        assertTrue(order.indexOf("gas") < order.indexOf("plasma"));
        assertTrue(order.indexOf("gas_hot_hp") < order.indexOf("plasma_hot"));
        assertSame(gasHotHp.result, storage.get(hotHpGasKeys));
    }

    @Test
    void fluidStorageImplPreservesPreStoredFluidAndEnforcesPostRegistrationGuards() {
        FluidStorageImpl storage = new FluidStorageImpl();
        List<String> order = new ArrayList<>();
        RecordingFluidBuilder liqLowP = new RecordingFluidBuilder("liq_low_p", order);
        List<FluidStorageKey> keys = Arrays.asList(FluidStorageKeys.LIQUID, FluidStorageKeys.LOW_PRESSURE);
        Fluid preStored = new Fluid("ut_fsc_prestored", null, null);

        storage.enqueueRegistration(keys, liqLowP);
        storage.store(Arrays.asList(FluidStorageKeys.LOW_PRESSURE, FluidStorageKeys.LIQUID), preStored);

        Material mat = Material.builder(2, new ResourceLocation("test", "fsc_guards")).build();
        storage.registerFluids(mat);

        assertTrue(liqLowP.usedBuildWithKeys);
        assertSame(preStored, storage.get(keys));
        assertThrows(IllegalStateException.class,
                () -> storage.enqueueRegistration(Collections.singletonList(FluidStorageKeys.MOLTEN), new FluidBuilder()));
        assertThrows(IllegalArgumentException.class,
                () -> storage.getQueuedBuilder(Collections.singletonList(FluidStorageKeys.LIQUID)));
        assertThrows(IllegalStateException.class, () -> storage.registerFluids(mat));
    }

    private static final class RecordingFluidBuilder extends FluidBuilder {

        private final String label;
        private final List<String> order;
        private final Fluid result;
        private boolean usedBuildWithKeys;
        private List<FluidStorageKey> recordedKeys;

        private RecordingFluidBuilder(String label, List<String> order) {
            this.label = label;
            this.order = order;
            this.result = new Fluid("ut_fsc_" + label, null, null);
        }

        @Override
        public @NotNull Fluid build(@NotNull String modid, @Nullable Material material, @Nullable FluidStorageKey key) {
            this.usedBuildWithKeys = false;
            this.recordedKeys = Collections.singletonList(key);
            this.order.add(label);
            return result;
        }

        @Override
        public @NotNull Fluid buildWithKeys(@NotNull String modid, @Nullable Material material,
                                            @Nullable List<@NotNull FluidStorageKey> keys) {
            this.usedBuildWithKeys = true;
            this.recordedKeys = keys;
            this.order.add(label);
            return result;
        }
    }
}
