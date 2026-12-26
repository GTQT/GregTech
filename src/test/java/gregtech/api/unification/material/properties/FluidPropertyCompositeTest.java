package gregtech.api.unification.material.properties;

import gregtech.api.fluids.FluidBuilder;
import gregtech.api.fluids.store.FluidStorage;
import gregtech.api.fluids.store.FluidStorageKey;
import gregtech.api.fluids.store.FluidStorageKeys;

import net.minecraftforge.fluids.Fluid;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FluidPropertyCompositeTest {

    @Test
    void fluidPropertyTracksCompositePrimaryKeysAndOrderIndependentLookup() {
        FluidProperty property = new FluidProperty();
        assertNull(property.getPrimaryKey());
        assertTrue(property.getPrimaryKeys().isEmpty());
        assertThrows(IllegalStateException.class, () -> property.verifyProperty(new MaterialProperties()));

        FluidBuilder hotGasBuilder = new FluidBuilder();
        List<FluidStorageKey> canonicalGas = Arrays.asList(
                FluidStorageKeys.GAS, FluidStorageKeys.HIGH_TEMPERATURE, FluidStorageKeys.HIGH_PRESSURE);
        property.enqueueRegistration(
                Arrays.asList(FluidStorageKeys.HIGH_PRESSURE, FluidStorageKeys.GAS, FluidStorageKeys.HIGH_TEMPERATURE),
                hotGasBuilder);
        property.enqueueRegistration(
                Arrays.asList(FluidStorageKeys.LIQUID, FluidStorageKeys.LOW_TEMPERATURE), new FluidBuilder());

        assertEquals(canonicalGas, property.getPrimaryKeys());
        assertSame(FluidStorageKeys.GAS, property.getPrimaryKey());
        assertSame(hotGasBuilder, property.getQueuedBuilder(
                Arrays.asList(FluidStorageKeys.HIGH_TEMPERATURE, FluidStorageKeys.GAS, FluidStorageKeys.HIGH_PRESSURE)));

        property.setPrimaryKeys(Arrays.asList(FluidStorageKeys.LOW_TEMPERATURE, FluidStorageKeys.LIQUID));
        assertEquals(Arrays.asList(FluidStorageKeys.LIQUID, FluidStorageKeys.LOW_TEMPERATURE), property.getPrimaryKeys());
        assertSame(FluidStorageKeys.LIQUID, property.getPrimaryKey());

        Fluid stored = new Fluid("ut_fpc_prop_fluid", null, null);
        property.store(Arrays.asList(FluidStorageKeys.LOW_PRESSURE, FluidStorageKeys.GAS), stored);
        assertSame(stored, property.get(Arrays.asList(FluidStorageKeys.GAS, FluidStorageKeys.LOW_PRESSURE)));
        property.verifyProperty(new MaterialProperties());
    }

    @Test
    void fluidPropertyRejectsNullBuilderOrFluidWithoutSettingPrimaryKeys() {
        FluidProperty property = new FluidProperty();
        List<FluidStorageKey> keys = Arrays.asList(FluidStorageKeys.GAS, FluidStorageKeys.HIGH_TEMPERATURE);

        assertThrows(IllegalArgumentException.class, () -> property.enqueueRegistration(keys, null));
        assertNull(property.getPrimaryKey());
        assertTrue(property.getPrimaryKeys().isEmpty());

        assertThrows(IllegalArgumentException.class, () -> property.store(keys, null));
        assertNull(property.getPrimaryKey());
        assertTrue(property.getPrimaryKeys().isEmpty());
    }

    @Test
    void fluidStorageDefaultListMethodsDelegateSingleKeyAndRejectComposite() {
        SingleKeyOnlyStorage legacy = new SingleKeyOnlyStorage();
        FluidBuilder fb = new FluidBuilder();
        Fluid fluid = new Fluid("ut_fpc_legacy", null, null);

        legacy.enqueueRegistration(Arrays.asList(FluidStorageKeys.GAS, FluidStorageKeys.GAS), fb);
        assertSame(fb, legacy.getQueuedBuilder(Collections.singletonList(FluidStorageKeys.GAS)));
        legacy.store(Collections.singletonList(FluidStorageKeys.GAS), fluid);
        assertSame(fluid, legacy.get(Collections.singletonList(FluidStorageKeys.GAS)));

        List<FluidStorageKey> composite = Arrays.asList(FluidStorageKeys.GAS, FluidStorageKeys.HIGH_TEMPERATURE);
        assertThrows(UnsupportedOperationException.class, () -> legacy.enqueueRegistration(composite, fb));
        assertThrows(UnsupportedOperationException.class, () -> legacy.getQueuedBuilder(composite));
        assertThrows(UnsupportedOperationException.class, () -> legacy.store(composite, fluid));
        assertThrows(UnsupportedOperationException.class, () -> legacy.get(composite));
    }

    private static final class SingleKeyOnlyStorage implements FluidStorage {

        private final Map<FluidStorageKey, FluidBuilder> builders = new HashMap<>();
        private final Map<FluidStorageKey, Fluid> fluids = new HashMap<>();

        @Override
        public void enqueueRegistration(@NotNull FluidStorageKey key, @NotNull FluidBuilder builder) {
            builders.put(key, builder);
        }

        @Override
        public @Nullable FluidBuilder getQueuedBuilder(@NotNull FluidStorageKey key) {
            return builders.get(key);
        }

        @Override
        public @Nullable Fluid get(@NotNull FluidStorageKey key) {
            return fluids.get(key);
        }

        @Override
        public void store(@NotNull FluidStorageKey key, @NotNull Fluid fluid) {
            fluids.put(key, fluid);
        }
    }
}
