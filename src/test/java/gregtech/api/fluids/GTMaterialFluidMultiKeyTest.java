package gregtech.api.fluids;

import gregtech.api.GregTechAPI;
import gregtech.api.fluids.store.FluidStorageKey;
import gregtech.api.fluids.store.FluidStorageKeys;
import gregtech.api.unification.Elements;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.material.registry.MaterialRegistry;

import net.minecraft.init.Bootstrap;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextComponentTranslation;

import com.cleanroommc.modularui.drawable.text.LangKey;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GTMaterialFluidMultiKeyTest {

    private static final ResourceLocation TEX = new ResourceLocation("gregtech", "blocks/fluids/fluid.still");
    private IMaterialRegistryManager prevManager;

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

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
    @SuppressWarnings("deprecation")
    void multiKeyConstructorNestsTranslationComponentTempOuterPressureMiddleBaseInner() {
        Material oxygen = Material.builder(1, new ResourceLocation("test", "gtmf_oxygen"))
                .element(Elements.O).gas().build();
        List<String> translationKeys = FluidStorageKey.getTranslationKeysFor(
                Arrays.asList(FluidStorageKeys.HIGH_PRESSURE, FluidStorageKeys.GAS, FluidStorageKeys.HIGH_TEMPERATURE),
                oxygen);
        GTFluid.GTMaterialFluid fluid = new GTFluid.GTMaterialFluid(
                "high_temperature.high_pressure.gtmf_oxygen", TEX, TEX, FluidState.GAS, oxygen, translationKeys);

        TextComponentTranslation outer = fluid.toTextComponentTranslation();
        assertEquals("gregtech.fluid.high_temperature", outer.getKey());
        assertEquals(1, outer.getFormatArgs().length);
        TextComponentTranslation middle = assertInstanceOf(TextComponentTranslation.class, outer.getFormatArgs()[0]);
        assertEquals("gregtech.fluid.high_pressure", middle.getKey());
        TextComponentTranslation base = assertInstanceOf(TextComponentTranslation.class, middle.getFormatArgs()[0]);
        assertEquals("gregtech.fluid.gas_generic", base.getKey());
        TextComponentTranslation material = assertInstanceOf(TextComponentTranslation.class, base.getFormatArgs()[0]);
        assertEquals(oxygen.getUnlocalizedName(), material.getKey());
    }

    @Test
    void multiKeyConstructorNestsLocalizedKeyTempOuterPressureMiddleBaseInner() {
        Material oxygen = Material.builder(2, new ResourceLocation("test", "gtmf_oxygen_key"))
                .element(Elements.O).gas().build();
        List<String> translationKeys = FluidStorageKey.getTranslationKeysFor(
                Arrays.asList(FluidStorageKeys.GAS, FluidStorageKeys.HIGH_TEMPERATURE, FluidStorageKeys.HIGH_PRESSURE),
                oxygen);
        GTFluid.GTMaterialFluid fluid = new GTFluid.GTMaterialFluid(
                "high_temperature.high_pressure.gtmf_oxygen_key", TEX, TEX, FluidState.GAS, oxygen, translationKeys);

        LangKey outer = assertInstanceOf(LangKey.class, fluid.getLocalizedKey());
        assertEquals("gregtech.fluid.high_temperature", outer.getKeySupplier().get());
        LangKey middle = assertInstanceOf(LangKey.class, outer.getArgsSupplier().get()[0]);
        assertEquals("gregtech.fluid.high_pressure", middle.getKeySupplier().get());
        LangKey base = assertInstanceOf(LangKey.class, middle.getArgsSupplier().get()[0]);
        assertEquals("gregtech.fluid.gas_generic", base.getKeySupplier().get());
        LangKey material = assertInstanceOf(LangKey.class, base.getArgsSupplier().get()[0]);
        assertEquals(oxygen.getUnlocalizedName(), material.getKeySupplier().get());
    }

    @Test
    @SuppressWarnings("deprecation")
    void multiKeyConstructorDefensivelyCopiesAndValidatesTranslationKeys() {
        Material mat = Material.builder(3, new ResourceLocation("test", "gtmf_copy")).gas().build();
        List<String> mutable = new ArrayList<>(Arrays.asList("gregtech.fluid.gas_generic", "gregtech.fluid.low_temperature"));
        GTFluid.GTMaterialFluid fluid = new GTFluid.GTMaterialFluid(
                "low_temperature.gtmf_copy", TEX, TEX, FluidState.GAS, mat, mutable);
        mutable.clear();
        mutable.add("mutated.key");

        TextComponentTranslation outer = fluid.toTextComponentTranslation();
        assertEquals("gregtech.fluid.low_temperature", outer.getKey());
        TextComponentTranslation base = assertInstanceOf(TextComponentTranslation.class, outer.getFormatArgs()[0]);
        assertEquals("gregtech.fluid.gas_generic", base.getKey());

        GTFluid.GTMaterialFluid single = new GTFluid.GTMaterialFluid(
                "gtmf_single", TEX, TEX, FluidState.LIQUID, mat, Collections.singletonList("gregtech.fluid.generic"));
        TextComponentTranslation singleComp = single.toTextComponentTranslation();
        assertEquals("gregtech.fluid.generic", singleComp.getKey());

        assertThrows(IllegalArgumentException.class,
                () -> new GTFluid.GTMaterialFluid("n", TEX, TEX, FluidState.GAS, mat, (List<String>) null));
        assertThrows(IllegalArgumentException.class,
                () -> new GTFluid.GTMaterialFluid("e", TEX, TEX, FluidState.GAS, mat, Collections.emptyList()));
        assertThrows(IllegalArgumentException.class,
                () -> new GTFluid.GTMaterialFluid("x", TEX, TEX, FluidState.GAS, mat,
                        Arrays.asList("gregtech.fluid.generic", null)));
    }

    @Test
    @SuppressWarnings("deprecation")
    void legacySixArgConstructorAndBuildWithKeysValidationRemainIntact() {
        Material mat = Material.builder(4, new ResourceLocation("test", "gtmf_legacy")).gas().build();
        GTFluid.GTMaterialFluid withKey = new GTFluid.GTMaterialFluid(
                "gtmf_legacy", TEX, TEX, FluidState.GAS, "gregtech.fluid.gas_generic", mat);
        assertSame(mat, withKey.getMaterial());
        TextComponentTranslation comp = withKey.toTextComponentTranslation();
        assertEquals("gregtech.fluid.gas_generic", comp.getKey());
        TextComponentTranslation inner = assertInstanceOf(TextComponentTranslation.class, comp.getFormatArgs()[0]);
        assertEquals(mat.getUnlocalizedName(), inner.getKey());

        GTFluid.GTMaterialFluid withoutKey = new GTFluid.GTMaterialFluid(
                "gtmf_legacy_null", TEX, TEX, FluidState.LIQUID, (String) null, mat);
        assertEquals(mat.getUnlocalizedName(), withoutKey.toTextComponentTranslation().getKey());
        LangKey localized = assertInstanceOf(LangKey.class, withoutKey.getLocalizedKey());
        assertEquals(mat.getUnlocalizedName(), localized.getKeySupplier().get());

        assertThrows(IllegalArgumentException.class, () -> new FluidBuilder().buildWithKeys("test", null, null));
        assertThrows(IllegalArgumentException.class,
                () -> new FluidBuilder().buildWithKeys("test", mat, Collections.emptyList()));
        assertThrows(IllegalArgumentException.class,
                () -> new FluidBuilder().name("ut_gtmf_missing_key").buildWithKeys("test", mat, null));
    }
}
