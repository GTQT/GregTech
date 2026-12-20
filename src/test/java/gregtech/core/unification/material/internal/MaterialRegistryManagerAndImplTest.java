package gregtech.core.unification.material.internal;

import gregtech.api.GTValues;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.material.registry.MaterialRegistry;

import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MaterialRegistryManagerAndImplTest {

    private static Material mat(String modid, String name) {
        return new Material(new ResourceLocation(modid, name)) {};
    }

    @Test
    void splitMaterialKeyHandlesNullEmptyDefaultModidAndExplicitNamespace() {
        assertNull(MaterialRegistryHelper.splitMaterialKey(null, GTValues.MODID));
        assertNull(MaterialRegistryHelper.splitMaterialKey("", GTValues.MODID));
        assertArrayEquals(new String[] { "gregtech", "iron" },
                MaterialRegistryHelper.splitMaterialKey("iron", "gregtech"));
        assertArrayEquals(new String[] { "addon", "custom:x" },
                MaterialRegistryHelper.splitMaterialKey("addon:custom:x", "gregtech"));
        assertArrayEquals(new String[] { "", "iron" },
                MaterialRegistryHelper.splitMaterialKey(":iron", "gregtech"));
    }

    @Test
    void findDuplicateMaterialNamesAndFormatSampleWorkInInsertionOrder() {
        Material a1 = mat("mod_a", "iron_dust");
        Material a2 = mat("mod_b", "iron_dust");
        Material unique = mat("mod_a", "copper");
        List<String> dups = MaterialRegistryHelper.findDuplicateMaterialNames(Arrays.asList(a1, unique, a2));
        assertEquals(1, dups.size());
        assertTrue(dups.get(0).startsWith("IronDust="));
        assertEquals(dups.get(0), MaterialRegistryHelper.formatDuplicateSample(dups, 12));
        assertEquals("", MaterialRegistryHelper.formatDuplicateSample(dups, 0));
    }

    @Test
    void registryImplRegistersSkipsAfterCloseAndHandlesFallback() {
        MaterialRegistryImpl impl = new MaterialRegistryImpl("ut_impl");
        MaterialRegistryImpl next = new MaterialRegistryImpl("ut_impl_next");
        assertEquals(impl.getNetworkId() + 1, next.getNetworkId());
        Material fallback = mat("ut_impl", "fallback");
        Material m1 = mat("ut_impl", "alpha");
        Material m2 = mat("ut_impl", "beta");
        assertEquals("ut_impl", impl.getModid());
        assertTrue(impl.getNetworkId() >= 0);
        impl.setFallbackMaterial(fallback);
        assertSame(fallback, impl.getFallbackMaterial());
        impl.register(m1);
        Collection<Material> all = impl.getAllMaterials();
        assertEquals(1, all.size());
        assertThrows(UnsupportedOperationException.class, () -> all.add(m2));
        impl.closeRegistry();
        impl.register(m2);
        assertEquals(1, impl.getAllMaterials().size());
    }

    @Test
    void managerValidatesPhaseGuardsAndRegistersInternalNetworkId() {
        MaterialRegistryManager mgr = new MaterialRegistryManager();
        assertEquals(IMaterialRegistryManager.Phase.PRE, mgr.getPhase());
        assertThrows(IllegalStateException.class, mgr::getRegistries);
        assertThrows(IllegalStateException.class, mgr::getRegisteredMaterials);

        MaterialRegistry internal = mgr.getDefaultRegistry();
        assertSame(internal, mgr.getRegistry(internal.getNetworkId()));
        assertSame(internal, mgr.getRegistry("unknown_mod"));
        assertSame(internal, mgr.getRegistry(-999));

        MaterialRegistry addon = mgr.createRegistry("ut_addon");
        assertSame(addon, mgr.getRegistry("ut_addon"));
        assertSame(addon, mgr.getRegistry(addon.getNetworkId()));
        assertThrows(IllegalArgumentException.class, () -> mgr.createRegistry("ut_addon"));
    }

    @Test
    void managerTransitionsPhasesResolvesMaterialsAndLogsDuplicates() {
        MaterialRegistryManager mgr = new MaterialRegistryManager();
        MaterialRegistry internal = mgr.getDefaultRegistry();
        MaterialRegistry addon = mgr.createRegistry("ut_addon");
        Material dup1 = mat("gregtech", "dup_sample");
        Material dup2 = mat("ut_addon", "dup_sample");
        internal.register(dup1);
        addon.register(dup2);
        mgr.unfreezeRegistries();
        assertEquals(IMaterialRegistryManager.Phase.OPEN, mgr.getPhase());
        assertThrows(IllegalStateException.class, () -> mgr.createRegistry("late_mod"));
        assertThrows(IllegalStateException.class, mgr::getRegisteredMaterials);
        assertEquals(2, mgr.getRegistries().size());

        mgr.closeRegistries();
        addon.register(mat("ut_addon", "after_close"));
        assertEquals(IMaterialRegistryManager.Phase.CLOSED, mgr.getPhase());
        assertEquals(1, addon.getAllMaterials().size());
        assertEquals(2, mgr.getRegisteredMaterials().size());
        assertSame(dup1, mgr.getMaterial("dup_sample"));
        assertSame(dup2, mgr.getMaterial("ut_addon:dup_sample"));
        assertNull(mgr.getMaterial(null));
        assertNull(mgr.getMaterial(""));
        internal.setFallbackMaterial(dup1);
        assertSame(dup1, mgr.getDefaultFallback());
        assertNotNull(MaterialRegistryManager.getInstance());
        assertSame(MaterialRegistryManager.getInstance(), MaterialRegistryManager.getInstance());
    }
}
