package gregtech.api.items.toolitem;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.items.toolitem.aoe.AoESymmetrical;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.MaterialToolProperty;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.testutil.PlungerTestFixtures;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.capabilities.Capability;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class IGTToolNbtAndDurabilityTest {

    private static IModuleManager prevModule;
    private static Capability<IElectricItem> prevElectricCap;
    private static IMaterialRegistryManager prevMaterialManager;
    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;
    private static ItemGTTool electricTool;
    private static ItemGTTool manualTool;
    private static IMaterialRegistryManager testManager;
    private static Material testMaterial;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void setUp() {
        prevModule = RecipeUnitTestFixtures.initHeadless();
        PlungerTestFixtures.ensureToolHelperRemapper();
        prevMaterialManager = GregTechAPI.materialManager;
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) {
            Materials.Stone = MarkerMaterials.Empty;
        }
        testManager = Mockito.mock(IMaterialRegistryManager.class);
        testMaterial = Mockito.mock(Material.class);
        MaterialToolProperty prop = new MaterialToolProperty(4.0F, 2.0F, 100, 2);
        when(testMaterial.getRegistryName()).thenReturn("gregtech:test_iron");
        when(testMaterial.getProperty(PropertyKey.TOOL)).thenReturn(prop);
        when(testMaterial.hasProperty(PropertyKey.EXTRATOOL)).thenReturn(false);
        when(testManager.getMaterial("gregtech:test_iron")).thenReturn(testMaterial);
        GregTechAPI.materialManager = testManager;
        prevElectricCap = GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM;
        if (GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM == null) {
            GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = Mockito.mock(Capability.class);
        }
        IGTToolDefinition def = new ToolDefinitionBuilder().baseDurability(50).durabilityMultiplier(2.0F)
                .aoe(2, 1, 0).blockBreaking().build();
        electricTool = new ItemGTTool("gregtech", "test_e_tool", 2, def, null, false,
                Collections.singleton(ToolClasses.PICKAXE), null, Collections.emptyList(), null);
        manualTool = new ItemGTTool("gregtech", "test_m_tool", -1, def, null, false,
                Collections.singleton(ToolClasses.WRENCH), null, Collections.emptyList(), null);
    }

    @AfterAll
    static void tearDown() {
        GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = prevElectricCap;
        GregTechAPI.materialManager = prevMaterialManager;
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
        RecipeUnitTestFixtures.restoreModuleManager(prevModule);
    }

    @Test
    void getAoEDefinitionReadsBehaviorsTagInsteadOfToolTag() {
        ItemStack stack = manualTool.getRaw();
        NBTTagCompound beh = ToolHelper.getBehaviorsTag(stack);
        beh.setInteger(ToolHelper.MAX_AOE_COLUMN_KEY, 2);
        beh.setInteger(ToolHelper.MAX_AOE_ROW_KEY, 1);
        beh.setInteger(ToolHelper.AOE_COLUMN_KEY, 1);
        beh.setInteger(ToolHelper.AOE_ROW_KEY, 1);
        ToolHelper.getToolTag(stack).setInteger(ToolHelper.AOE_COLUMN_KEY, 2);
        AoESymmetrical aoe = manualTool.getAoEDefinition(stack);
        assertEquals(1, aoe.column);
        assertEquals(1, aoe.row);
        assertEquals(0, aoe.layer);
    }

    @Test
    void chargeAndMaxChargeHonorInfiniteFlagAndClampNegatives() {
        ItemStack stack = electricTool.getRaw();
        assertEquals(-1L, electricTool.getMaxCharge(stack));
        assertEquals(-1L, electricTool.getCharge(stack));
        NBTTagCompound tag = stack.getTagCompound();
        tag.setLong(ToolHelper.MAX_CHARGE_KEY, 5000L);
        tag.setLong(ToolHelper.CHARGE_KEY, -50L);
        assertEquals(5000L, electricTool.getMaxCharge(stack));
        assertEquals(0L, electricTool.getCharge(stack));
        tag.setLong(ToolHelper.CHARGE_KEY, 9000L);
        assertEquals(5000L, electricTool.getCharge(stack));
        tag.setBoolean("Infinite", true);
        tag.setLong(ToolHelper.CHARGE_KEY, 0L);
        assertEquals(5000L, electricTool.getCharge(stack));
        assertEquals(-1L, manualTool.getCharge(manualTool.getRaw()));
    }

    @Test
    void durabilityRatioReequipAnimationAndSoundCooldownAreSafe() {
        ItemStack a = manualTool.getRaw();
        ToolHelper.getToolTag(a).setInteger(ToolHelper.MAX_DURABILITY_KEY, 0);
        ToolHelper.getToolTag(a).setInteger(ToolHelper.DURABILITY_KEY, 5);
        assertEquals(0.0D, manualTool.definition$getDurabilityForDisplay(a));
        ItemStack b = a.copy();
        assertFalse(manualTool.definition$shouldCauseReequipAnimation(a, b, false));
        ToolHelper.getToolTag(b).setString("Diff", "yes");
        assertTrue(manualTool.definition$shouldCauseReequipAnimation(a, b, false));
        ToolHelper.getToolTag(a).setInteger(ToolHelper.LAST_CRAFTING_USE_KEY,
                (int) System.currentTimeMillis() - Integer.MIN_VALUE);
        assertTrue(manualTool.canPlaySound(a));
        manualTool.setLastCraftingSoundTime(a);
        assertFalse(manualTool.canPlaySound(a));
    }

    @Test
    void getAndTotalMaxDurabilityAlignWithToolStatMath() {
        ItemStack built = manualTool.get(testMaterial);
        int expected = ToolStatMath.computeMaxDurability(100, 50, 2.0F);
        assertEquals(expected, ToolHelper.getToolTag(built).getInteger(ToolHelper.MAX_DURABILITY_KEY));
        ToolHelper.getToolTag(built).removeTag(ToolHelper.MAX_DURABILITY_KEY);
        assertEquals(expected, manualTool.getTotalMaxDurability(built));
    }
}
