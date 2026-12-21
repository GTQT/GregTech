package gregtech.integration.groovy;

import gregtech.api.GregTechAPI;
import gregtech.api.fluids.FluidBuilder;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.info.MaterialIconSet;
import gregtech.api.unification.material.properties.BlastProperty;
import gregtech.api.unification.material.properties.DustProperty;
import gregtech.api.unification.material.properties.MaterialToolProperty;
import gregtech.api.unification.material.properties.OreProperty;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.material.registry.MaterialRegistry;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.event.ClickEvent;
import net.minecraft.util.text.event.HoverEvent;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class GroovyExpansionsAndCommandTest {

    private static IModuleManager prevModules;
    private IMaterialRegistryManager prevManager;

    @BeforeAll
    static void boot() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void shutdown() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @BeforeEach
    void setUp() {
        prevManager = GregTechAPI.materialManager;
        IMaterialRegistryManager mockManager = Mockito.mock(IMaterialRegistryManager.class);
        MaterialRegistry mockRegistry = Mockito.mock(MaterialRegistry.class);
        Mockito.when(mockManager.canModifyMaterials()).thenReturn(true);
        Mockito.when(mockManager.getRegistry(Mockito.anyString())).thenReturn(mockRegistry);
        GregTechAPI.materialManager = mockManager;
    }

    @AfterEach
    void tearDown() {
        GregTechAPI.materialManager = prevManager;
    }

    private static Material testMaterial(int id, String name) {
        return new Material.Builder(id, new ResourceLocation("gregtech", name)).build();
    }

    @Test
    void addBlastPropertyPreservesDurationAndEutArgumentOrderOnCreateAndUpdate() {
        Material created = testMaterial(31001, "grs_blast_create");
        MaterialPropertyExpansion.addBlastProperty(created, 2400, "MID", 400, 480, 120, 120);

        BlastProperty bp = created.getProperty(PropertyKey.BLAST);
        assertNotNull(bp);
        assertEquals(2400, bp.getBlastTemperature());
        assertSame(BlastProperty.GasTier.MID, bp.getGasTier());
        assertEquals(400, bp.getDurationOverride());
        assertEquals(480, bp.getEUtOverride());
        assertEquals(120, bp.getVacuumDurationOverride());
        assertEquals(120, bp.getVacuumEUtOverride());

        MaterialPropertyExpansion.addBlastProperty(created, 3000, "HIGH", 600, 1920, 200, 480);
        assertEquals(3000, bp.getBlastTemperature());
        assertSame(BlastProperty.GasTier.HIGH, bp.getGasTier());
        assertEquals(600, bp.getDurationOverride());
        assertEquals(1920, bp.getEUtOverride());
    }

    @Test
    void materialAndPropertyExpansionsApplyDefaultsAndRejectUnknownIconSet() {
        Material mat = testMaterial(31002, "grs_props");
        MaterialIconSet originalIcon = mat.getMaterialIconSet();

        MaterialExpansion.setIconSet(mat, "nonexistent_icon_set_xyz");
        assertSame(originalIcon, mat.getMaterialIconSet());

        MaterialPropertyExpansion.addDust(mat);
        DustProperty dust = mat.getProperty(PropertyKey.DUST);
        assertEquals(2, dust.getHarvestLevel());

        MaterialPropertyExpansion.addOre(mat);
        OreProperty ore = mat.getProperty(PropertyKey.ORE);
        assertEquals(1, ore.getOreMultiplier());
        assertEquals(1, ore.getByProductMultiplier());

        MaterialPropertyExpansion.addTools(mat, 6.0f, 3.0f, -2.0f, 512, 3, 0, 0);
        MaterialToolProperty tool = mat.getProperty(PropertyKey.TOOL);
        assertEquals(10, tool.getToolEnchantability());
        assertEquals(1, tool.getDurabilityMultiplier());
        MaterialExpansion.setToolStats(mat, 8.0f, 4.0f, 1024, 0, 0, true);
        assertEquals(2, tool.getToolHarvestLevel());
        assertEquals(10, tool.getToolEnchantability());
    }

    @Test
    void handCommandCopyStyleAndFluidAttributeExpansionsWorkHeadless() {
        Style copied = GroovyHandCommand.getCopyStyle("metaitem('x')", true);
        Style clickable = GroovyHandCommand.getCopyStyle("metaitem('x')", false);

        assertEquals(ClickEvent.Action.RUN_COMMAND, copied.getClickEvent().getAction());
        assertEquals("/gt copy metaitem('x')", copied.getClickEvent().getValue());
        assertEquals(HoverEvent.Action.SHOW_TEXT, copied.getHoverEvent().getAction());
        assertEquals("/gt copy metaitem('x')", clickable.getClickEvent().getValue());
        assertEquals(HoverEvent.Action.SHOW_TEXT, clickable.getHoverEvent().getAction());

        FluidBuilder fb = GroovyExpansions.fluidBuilder(null);
        assertSame(fb, GroovyExpansions.acidic(fb));
        assertSame(fb, GroovyExpansions.basic(fb));
        assertNotNull(GroovyExpansions.toolBuilder(null).build());
        assertNotNull(GroovyExpansions.overrideToolBuilder(null).build());
        assertArrayEquals(new String[] { "a", "item" }, GroovyScriptModule.splitObjectName("a:item"));
    }
}
