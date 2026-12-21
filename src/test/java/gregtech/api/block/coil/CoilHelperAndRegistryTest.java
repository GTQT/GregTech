package gregtech.api.block.coil;

import gregtech.api.GTValues;

import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.ResourceLocation;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoilHelperAndRegistryTest {

    @Test
    void registryMapHelpersCreateLookupFallbackAndRejectDuplicatesOrMissing() {
        Object2ObjectMap<String, CoilRegistry> byMod = new Object2ObjectOpenHashMap<>();
        Int2ObjectMap<CoilRegistry> byNet = new Int2ObjectOpenHashMap<>();

        CoilRegistry gt = CoilHelper.createRegistry(byMod, byNet, "gregtech", 1);
        CoilRegistry addon = CoilHelper.createRegistry(byMod, byNet, "addon", 2);

        assertSame(gt, CoilHelper.getRegistry(byMod, "gregtech"));
        assertSame(addon, CoilHelper.getRegistry(byMod, "addon"));
        assertSame(addon, CoilHelper.getRegistryByNetworkId(byNet, 2, gt));
        assertSame(gt, CoilHelper.getRegistryByNetworkId(byNet, 99, gt));
        assertThrows(IllegalArgumentException.class, () -> CoilHelper.getRegistry(byMod, "unknown"));
        assertThrows(IllegalArgumentException.class,
                () -> CoilHelper.createRegistry(byMod, byNet, "addon", 3));
        assertFalse(byNet.containsKey(3));
    }

    @Test
    void namespaceValidationAndCoilRegistryEnforceModOwnership() {
        assertTrue(CoilHelper.canRegisterNamespace("addon", new ResourceLocation("addon", "coil_a")));
        assertFalse(CoilHelper.canRegisterNamespace("addon", new ResourceLocation("other", "coil_a")));
        CoilHelper.validateRegistryNamespace("addon", new ResourceLocation("addon", "coil_a"));
        assertThrows(IllegalArgumentException.class,
                () -> CoilHelper.validateRegistryNamespace("addon", new ResourceLocation("other", "coil_a")));

        CoilRegistry registry = new CoilRegistry("addon", 4);
        assertNotNull(registry.makeBuilder(0, "coil_a"));
        assertThrows(IllegalArgumentException.class,
                () -> registry.register(0, new ResourceLocation("other", "coil_a"), null));
    }

    @Test
    void coilBlockBuilderEnforcesMetaLimitAndNonEmptyVariants() {
        CoilHelper.validateCanAddCoilType(CoilBlockBuilder.ACTIVE_META_LIMIT - 1);
        assertThrows(IllegalStateException.class,
                () -> CoilHelper.validateCanAddCoilType(CoilBlockBuilder.ACTIVE_META_LIMIT));
        assertThrows(IllegalArgumentException.class,
                () -> CoilHelper.validateNonEmptyVariants(Collections.emptyList()));
        CoilHelper.validateNonEmptyVariants(Collections.singletonList(new CoilStatBuilder("addon").build()));

        CoilBlockBuilder emptyBuilder = new CoilBlockBuilder("addon", block -> {});
        assertThrows(IllegalArgumentException.class, emptyBuilder::build);

        CoilBlockBuilder fullBuilder = new CoilBlockBuilder("addon", block -> {});
        for (int i = 0; i < CoilBlockBuilder.ACTIVE_META_LIMIT; i++) {
            final int tier = i;
            assertSame(fullBuilder, fullBuilder.addCoilType(b -> b.material(null, "c" + tier).tier(tier)));
        }
        assertThrows(IllegalStateException.class,
                () -> fullBuilder.addCoilType(b -> b.material(null, "overflow")));
    }

    @Test
    void renderLayerSmelterParallelAndPyrolyseSpeedFormulasAreExact() {
        assertEquals(BlockRenderLayer.CUTOUT, CoilHelper.resolveRenderLayer(true));
        assertEquals(BlockRenderLayer.SOLID, CoilHelper.resolveRenderLayer(false));

        assertEquals(0, CoilHelper.computeMultiSmelterParallel(0));
        assertEquals(32, CoilHelper.computeMultiSmelterParallel(1));
        assertEquals(256, CoilHelper.computeMultiSmelterParallel(8));

        assertEquals(0, CoilHelper.computePyrolyseSpeedPercent(-1));
        assertEquals(75, CoilHelper.computePyrolyseSpeedPercent(GTValues.ULV));
        assertEquals(100, CoilHelper.computePyrolyseSpeedPercent(GTValues.LV));
        assertEquals(150, CoilHelper.computePyrolyseSpeedPercent(GTValues.MV));
        assertEquals(200, CoilHelper.computePyrolyseSpeedPercent(GTValues.HV));
    }

    @Test
    void coilManagerSingletonExposesDefaultGregtechRegistryReadOnly() {
        CoilManager first = CoilManager.getInstance();
        CoilManager second = CoilManager.getInstance();

        assertSame(first, second);
        BuilderFactory gtRegistry = first.getRegistry(GTValues.MODID);
        assertNotNull(gtRegistry);
        assertSame(gtRegistry, first.getRegistry(1));
        assertSame(gtRegistry, first.getRegistry(-999));
        assertTrue(first.getRegistries().contains(gtRegistry));
        assertThrows(IllegalArgumentException.class, () -> first.getRegistry("nonexistent_test_mod"));
        assertThrows(IllegalArgumentException.class, () -> first.createRegistry(GTValues.MODID));
        assertNotNull(new CoilManager.CoilRegistryEvent());
    }
}
