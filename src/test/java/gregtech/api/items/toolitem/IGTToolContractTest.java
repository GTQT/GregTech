package gregtech.api.items.toolitem;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.capability.impl.CombinedCapabilityProvider;
import gregtech.api.items.toolitem.aoe.AoESymmetrical;
import gregtech.api.items.toolitem.behavior.IToolBehavior;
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

import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.init.Enchantments;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.Constants;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class IGTToolContractTest {

    private static IModuleManager prevModule;
    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;
    private static IMaterialRegistryManager prevMaterialManager;
    private static Capability<IElectricItem> prevElectricCap;
    private static Material fullMat;
    private static ItemGTTool manualTool;
    private static ItemGTTool electricTool;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void setUp() {
        prevModule = RecipeUnitTestFixtures.initHeadless();
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) {
            Materials.Stone = MarkerMaterials.Empty;
        }
        PlungerTestFixtures.ensureToolHelperRemapper();
        prevMaterialManager = GregTechAPI.materialManager;
        IMaterialRegistryManager manager = Mockito.mock(IMaterialRegistryManager.class);
        fullMat = Mockito.mock(Material.class);
        MaterialToolProperty prop = MaterialToolProperty.Builder.of(4.0F, 2.0F, 100, 2)
                .unbreakable().magnetic().enchantment(Enchantments.EFFICIENCY, 2).build();
        when(fullMat.getRegistryName()).thenReturn("gregtech:contract_mat");
        when(fullMat.getProperty(PropertyKey.TOOL)).thenReturn(prop);
        when(fullMat.hasProperty(PropertyKey.EXTRATOOL)).thenReturn(false);
        when(manager.getMaterial("gregtech:contract_mat")).thenReturn(fullMat);
        GregTechAPI.materialManager = manager;
        prevElectricCap = GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM;
        if (GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM == null) {
            GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = Mockito.mock(Capability.class);
        }
        IToolBehavior markerBeh = new IToolBehavior() {
            @Override
            public void addBehaviorNBT(@NotNull ItemStack stack, @NotNull NBTTagCompound tag) {
                tag.setInteger("behFlag", 1);
            }
        };
        IGTToolDefinition def = new ToolDefinitionBuilder().baseDurability(50).durabilityMultiplier(2.0F)
                .aoe(2, 1, 3).behaviors(markerBeh).blockBreaking().canApplyEnchantment((s, e) -> true)
                .defaultEnchantment(Enchantments.FORTUNE, 3).build();
        manualTool = new ItemGTTool("gregtech", "contract_m", -1, def, null, false,
                Collections.singleton(ToolClasses.PICKAXE), null, Collections.emptyList(), null);
        electricTool = new ItemGTTool("gregtech", "contract_e", 2, def, null, false,
                Collections.singleton(ToolClasses.PICKAXE), null, Collections.emptyList(), null);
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
    void getWritesContainerFlagsUnbreakableMagneticEnchantmentsBehaviorAndAoE() {
        ItemStack stack = manualTool.get(fullMat);
        NBTTagCompound root = stack.getTagCompound();
        assertTrue(root.hasKey(ToolHelper.DISALLOW_CONTAINER_ITEM_KEY, Constants.NBT.TAG_BYTE));
        assertFalse(root.getBoolean(ToolHelper.DISALLOW_CONTAINER_ITEM_KEY));
        assertEquals(2, root.getInteger(ToolHelper.HIDE_FLAGS));
        assertTrue(root.getBoolean(ToolHelper.UNBREAKABLE_KEY));
        NBTTagCompound toolTag = ToolHelper.getToolTag(stack);
        assertTrue(toolTag.hasKey(ToolHelper.DURABILITY_KEY, Constants.NBT.TAG_INT));
        assertEquals(0, toolTag.getInteger(ToolHelper.DURABILITY_KEY));
        assertEquals(2, EnchantmentHelper.getEnchantmentLevel(Enchantments.EFFICIENCY, stack));
        assertEquals(3, EnchantmentHelper.getEnchantmentLevel(Enchantments.FORTUNE, stack));
        NBTTagCompound beh = ToolHelper.getBehaviorsTag(stack);
        assertEquals(1, beh.getInteger("behFlag"));
        assertTrue(beh.getBoolean(ToolHelper.RELOCATE_MINED_BLOCKS_KEY));
        AoESymmetrical max = manualTool.getMaxAoEDefinition(stack);
        assertEquals(2, max.column);
        assertEquals(1, max.row);
        assertEquals(3, max.layer);
        assertEquals(2, beh.getInteger(ToolHelper.AOE_COLUMN_KEY));
        assertEquals(1, beh.getInteger(ToolHelper.AOE_ROW_KEY));
        assertEquals(3, beh.getInteger(ToolHelper.AOE_LAYER_KEY));
    }

    @Test
    void definitionDamageDisplayAndTotalMaxDurabilityMatchContract() {
        ItemStack wildcard = new ItemStack(manualTool, 1, GTValues.W);
        assertEquals(GTValues.W, manualTool.definition$getDamage(wildcard));
        ItemStack raw = manualTool.getRaw();
        assertEquals(0, manualTool.definition$getDamage(raw));
        assertTrue(ToolHelper.getToolTag(raw).hasKey(ToolHelper.DURABILITY_KEY, Constants.NBT.TAG_INT));
        ToolHelper.getToolTag(raw).setInteger(ToolHelper.DURABILITY_KEY, 25);
        ToolHelper.getToolTag(raw).setInteger(ToolHelper.MAX_DURABILITY_KEY, 100);
        assertEquals(25, manualTool.definition$getDamage(raw));
        assertEquals(100, manualTool.definition$getMaxDamage(raw));
        assertEquals(0.25D, manualTool.definition$getDurabilityForDisplay(raw));
        assertEquals(1, manualTool.getBehaviors(raw).size());
        ToolHelper.getToolTag(raw).setString(ToolHelper.MATERIAL_KEY, "gregtech:contract_mat");
        ToolHelper.getToolTag(raw).removeTag(ToolHelper.MAX_DURABILITY_KEY);
        int computed = ToolStatMath.computeMaxDurability(100, 50, 2.0F);
        assertEquals(computed, manualTool.getTotalMaxDurability(raw));
        assertEquals(computed, ToolHelper.getToolTag(raw).getInteger(ToolHelper.MAX_DURABILITY_KEY));
    }

    @Test
    void initCapabilitiesSelectsNullSingleOrCombinedProvider() {
        assertNull(manualTool.definition$initCapabilities(manualTool.getRaw(), null));
        assertNotNull(electricTool.definition$initCapabilities(electricTool.getRaw(), null));
        ICapabilityProvider cap = Mockito.mock(ICapabilityProvider.class);
        IToolBehavior capBeh = new IToolBehavior() {
            @Nullable @Override public ICapabilityProvider createProvider(@NotNull ItemStack s, @Nullable NBTTagCompound n) { return cap; }
        };
        IGTToolDefinition capDef = new ToolDefinitionBuilder().behaviors(capBeh).build();
        ItemGTTool capManual = new ItemGTTool("gregtech", "cap_m", -1, capDef, null, false,
                Collections.singleton(ToolClasses.WRENCH), null, Collections.emptyList(), null);
        ItemGTTool capElectric = new ItemGTTool("gregtech", "cap_e", 2, capDef, null, false,
                Collections.singleton(ToolClasses.WRENCH), null, Collections.emptyList(), null);
        assertSame(cap, capManual.definition$initCapabilities(capManual.getRaw(), null));
        assertTrue(capElectric.definition$initCapabilities(capElectric.getRaw(), null) instanceof CombinedCapabilityProvider);
    }

    @Test
    void toolHelperFortuneDamageAndBreakThresholdsMatchExpectedBehavior() {
        ItemStack stack = manualTool.get(fullMat);
        stack.getTagCompound().removeTag(ToolHelper.UNBREAKABLE_KEY);
        assertEquals(3, ToolHelper.getFortuneOrLootingLevel(stack));
        assertEquals(0, ToolHelper.getFortuneOrLootingLevel(new ItemStack(Items.STICK)));
        ToolHelper.damageItem(stack, null, 5);
        assertEquals(5, stack.getItemDamage());
        assertFalse(stack.isEmpty());
        ToolHelper.damageItem(stack, null, stack.getMaxDamage());
        assertTrue(stack.isEmpty());
    }
}
