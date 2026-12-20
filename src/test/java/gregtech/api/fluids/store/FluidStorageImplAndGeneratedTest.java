package gregtech.api.fluids.store;

import gregtech.api.GregTechAPI;
import gregtech.api.fluids.FluidBuilder;
import gregtech.api.fluids.GeneratedFluidHandler;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.info.MaterialFlags;
import gregtech.api.unification.material.info.MaterialIconType;
import gregtech.api.unification.material.properties.AlloyBlastProperty;
import gregtech.api.unification.material.properties.BlastProperty;
import gregtech.api.unification.material.properties.FluidProperty;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.stack.MaterialStack;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FluidStorageImplAndGeneratedTest {

    private static final AtomicInteger SEQ = new AtomicInteger();

    @Test
    void fluidStorageImplSortsByPriorityIncludingIntegerMinAndGuardsPostRegistration() {
        FluidStorageImpl storage = new FluidStorageImpl();
        FluidStorageKey low = new FluidStorageKey(new ResourceLocation("gt", "low_" + SEQ.incrementAndGet()),
                MaterialIconType.liquid, m -> "l", m -> "l", null, Integer.MIN_VALUE);
        FluidStorageKey high = new FluidStorageKey(new ResourceLocation("gt", "high_" + SEQ.incrementAndGet()),
                MaterialIconType.liquid, m -> "h", m -> "h", null, Integer.MAX_VALUE);
        List<FluidStorageKey> order = new ArrayList<>();
        Fluid fLow = mock(Fluid.class);
        Fluid fHigh = mock(Fluid.class);
        FluidBuilder bLow = mock(FluidBuilder.class);
        FluidBuilder bHigh = mock(FluidBuilder.class);
        when(bLow.build(any(), any(), eq(low))).thenAnswer(inv -> { order.add(low); return fLow; });
        when(bHigh.build(any(), any(), eq(high))).thenAnswer(inv -> { order.add(high); return fHigh; });
        storage.enqueueRegistration(low, bLow);
        assertThrows(IllegalArgumentException.class, () -> storage.enqueueRegistration(low, bLow));
        storage.enqueueRegistration(high, bHigh);
        assertSame(bLow, storage.getQueuedBuilder(low));
        storage.store(low, mock(Fluid.class));
        Material mat = mock(Material.class);
        when(mat.getModid()).thenReturn("gt");
        storage.registerFluids(mat);
        assertEquals(Arrays.asList(high, low), order);
        assertSame(fHigh, storage.get(high));
        assertThrows(IllegalStateException.class, () -> storage.enqueueRegistration(low, bLow));
        assertThrows(IllegalArgumentException.class, () -> storage.getQueuedBuilder(low));
        assertThrows(IllegalStateException.class, () -> storage.registerFluids(mat));
    }

    private static Material alloyCandidate(boolean disabled, int components, boolean blast, boolean alloy) {
        Material m = mock(Material.class);
        when(m.hasFlag(MaterialFlags.DISABLE_ALLOY_PROPERTY)).thenReturn(disabled);
        ImmutableList<MaterialStack> stacks = components == 1 ?
                ImmutableList.of(mock(MaterialStack.class)) :
                ImmutableList.of(mock(MaterialStack.class), mock(MaterialStack.class));
        when(m.getMaterialComponents()).thenReturn(stacks);
        if (blast) when(m.getProperty(PropertyKey.BLAST)).thenReturn(mock(BlastProperty.class));
        if (alloy) {
            AlloyBlastProperty a = mock(AlloyBlastProperty.class);
            when(a.shouldGenerateMolten(m)).thenReturn(true);
            when(a.getTemperature()).thenReturn(1500);
            when(m.getProperty(PropertyKey.ALLOY_BLAST)).thenReturn(a);
        }
        return m;
    }

    private static Material attachFluid(Material m, List<FluidProperty> out) {
        FluidProperty rfp = new FluidProperty();
        when(m.getProperty(PropertyKey.FLUID)).thenReturn(rfp);
        out.add(rfp);
        return m;
    }

    @Test
    void generatedFluidHandlerEvaluatesEveryMoltenGuardBranch() {
        Material full = alloyCandidate(false, 2, true, true);
        FluidProperty fp = new FluidProperty();
        when(full.getProperty(PropertyKey.FLUID)).thenReturn(fp);
        List<FluidProperty> rejProps = new ArrayList<>();
        List<Material> materials = Arrays.asList(
                attachFluid(alloyCandidate(true, 2, true, true), rejProps),
                attachFluid(alloyCandidate(false, 1, true, true), rejProps),
                attachFluid(alloyCandidate(false, 2, false, true), rejProps),
                attachFluid(alloyCandidate(false, 2, true, false), rejProps),
                alloyCandidate(false, 2, true, true),
                attachFluid(alloyCandidate(false, 2, true, false), rejProps), full);
        when(materials.get(5).getProperty(PropertyKey.ALLOY_BLAST)).thenReturn(mock(AlloyBlastProperty.class));
        IMaterialRegistryManager prev = GregTechAPI.materialManager;
        IMaterialRegistryManager fake = mock(IMaterialRegistryManager.class);
        when(fake.getRegisteredMaterials()).thenReturn(materials);
        try {
            GregTechAPI.materialManager = fake;
            GeneratedFluidHandler.init();
            assertNotNull(fp.getQueuedBuilder(FluidStorageKeys.MOLTEN));
            for (FluidProperty rfp : rejProps) assertNull(rfp.getQueuedBuilder(FluidStorageKeys.MOLTEN));
        } finally {
            GregTechAPI.materialManager = prev;
        }
    }
}
