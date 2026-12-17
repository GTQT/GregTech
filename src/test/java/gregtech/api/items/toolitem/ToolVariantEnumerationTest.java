package gregtech.api.items.toolitem;

import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.properties.ExtraToolProperty;
import gregtech.api.unification.material.properties.MaterialToolProperty;
import gregtech.api.unification.material.properties.PropertyKey;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolVariantEnumerationTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void regularToolIncludesToolPropertyAndMatchingExtraToolOverrideOnly() {
        Material iron = materialWith("gregtech:iron", true);
        Material wrenchOverride = materialWith("gregtech:custom_wrench", false, ToolClasses.WRENCH);
        Material malletOnly = materialWith("gregtech:wood", false, ToolClasses.SOFT_MALLET);
        Material plain = materialWith("gregtech:stone", false);

        TestGTTool wrench = new TestGTTool(ToolClasses.WRENCH, -1, null, false);
        List<ItemStack> variants = IGTTool.ToolSubItemCache.collectVariants(
                wrench, Arrays.asList(iron, wrenchOverride, malletOnly, plain));

        assertEquals(Arrays.asList("gregtech:iron", "gregtech:custom_wrench"), materialKeys(variants));
        assertFalse(wrench.isValidToolMaterial(malletOnly));
        assertFalse(wrench.isValidToolMaterial(plain));
        assertTrue(wrench.isValidToolMaterial(wrenchOverride));
    }

    @Test
    void softMalletAndPlungerEnumerateOnlyTheirLegalSoftMaterials() {
        Material iron = materialWith("gregtech:iron", true);
        Material wood = materialWith("gregtech:wood", false, ToolClasses.SOFT_MALLET);
        Material rubber = materialWith("gregtech:rubber", false, ToolClasses.SOFT_MALLET, ToolClasses.PLUNGER);
        Material pe = materialWith("gregtech:plastic", false, ToolClasses.SOFT_MALLET, ToolClasses.PLUNGER);
        Material ptfe = materialWith("gregtech:polytetrafluoroethylene", false,
                ToolClasses.SOFT_MALLET, ToolClasses.PLUNGER);
        Material pbi = materialWith("gregtech:polybenzimidazole", false,
                ToolClasses.SOFT_MALLET, ToolClasses.PLUNGER);
        List<Material> all = Arrays.asList(iron, wood, rubber, pe, ptfe, pbi);

        TestGTTool softMallet = new TestGTTool(ToolClasses.SOFT_MALLET, -1, null, true);
        TestGTTool plunger = new TestGTTool(ToolClasses.PLUNGER, -1, null, true);

        assertEquals(
                Arrays.asList("gregtech:wood", "gregtech:rubber", "gregtech:plastic",
                        "gregtech:polytetrafluoroethylene", "gregtech:polybenzimidazole"),
                materialKeys(IGTTool.ToolSubItemCache.collectVariants(softMallet, all)));
        assertEquals(
                Arrays.asList("gregtech:rubber", "gregtech:plastic",
                        "gregtech:polytetrafluoroethylene", "gregtech:polybenzimidazole"),
                materialKeys(IGTTool.ToolSubItemCache.collectVariants(plunger, all)));
    }

    @Test
    void electricToolPassesMaxChargeAndMarkerItemApiRemainsIntact() {
        Material steel = materialWith("gregtech:steel", true);
        TestGTTool electricDrill = new TestGTTool("drill_lv", 1, null, false);
        List<ItemStack> electricVariants = IGTTool.ToolSubItemCache.collectVariants(
                electricDrill, Collections.singletonList(steel));

        assertEquals(1, electricVariants.size());
        assertEquals(Long.MAX_VALUE, electricVariants.get(0).getTagCompound().getLong("RecordedCharge"));

        ItemStack marker = new ItemStack(Items.STICK);
        TestGTTool markerTool = new TestGTTool("custom_marker", -1, () -> marker, false);
        assertEquals(Collections.singletonList(marker),
                IGTTool.ToolSubItemCache.collectVariants(markerTool, Collections.singletonList(steel)));

        TestGTTool emptyMarkerTool = new TestGTTool("empty_marker", -1, () -> ItemStack.EMPTY, false);
        assertTrue(IGTTool.ToolSubItemCache.collectVariants(emptyMarkerTool, Collections.singletonList(steel))
                .isEmpty());
    }

    private static Material materialWith(String registryName, boolean hasTool, String... extraOverrides) {
        Material material = Mockito.mock(Material.class);
        Mockito.when(material.getRegistryName()).thenReturn(registryName);
        Mockito.when(material.hasProperty(PropertyKey.TOOL)).thenReturn(hasTool);
        if (hasTool) {
            Mockito.when(material.getProperty(PropertyKey.TOOL)).thenReturn(new MaterialToolProperty());
        }
        if (extraOverrides.length > 0) {
            ExtraToolProperty extra = new ExtraToolProperty();
            for (String toolId : extraOverrides) {
                extra.setOverrideProperty(toolId, ExtraToolProperty.Builder.of(4F, 1F, 128, 1).build());
            }
            Mockito.when(material.hasProperty(PropertyKey.EXTRATOOL)).thenReturn(true);
            Mockito.when(material.getProperty(PropertyKey.EXTRATOOL)).thenReturn(extra);
        }
        return material;
    }

    private static List<String> materialKeys(List<ItemStack> stacks) {
        return stacks.stream()
                .map(stack -> stack.getTagCompound().getCompoundTag(ToolHelper.TOOL_TAG_KEY)
                        .getString(ToolHelper.MATERIAL_KEY))
                .collect(Collectors.toList());
    }

    private static final class TestGTTool extends ItemGTTool {

        private TestGTTool(String id, int tier, Supplier<ItemStack> markerItem, boolean onlyExtraToolMaterials) {
            super("gregtech", id, tier, Mockito.mock(IGTToolDefinition.class), null, false,
                    Collections.singleton(id), null, Collections.emptyList(), markerItem, onlyExtraToolMaterials);
        }

        @Override
        public ItemStack get(Material material) {
            return tagged(material.getRegistryName(), -1L);
        }

        @Override
        public ItemStack get(Material material, long defaultMaxCharge) {
            return tagged(material.getRegistryName(), defaultMaxCharge);
        }

        private static ItemStack tagged(String materialKey, long charge) {
            ItemStack stack = new ItemStack(Items.IRON_PICKAXE);
            NBTTagCompound root = new NBTTagCompound();
            NBTTagCompound toolTag = new NBTTagCompound();
            toolTag.setString(ToolHelper.MATERIAL_KEY, materialKey);
            root.setTag(ToolHelper.TOOL_TAG_KEY, toolTag);
            if (charge >= 0L) {
                root.setLong("RecordedCharge", charge);
            }
            stack.setTagCompound(root);
            return stack;
        }
    }
}
