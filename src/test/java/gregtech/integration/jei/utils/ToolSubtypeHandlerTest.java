package gregtech.integration.jei.utils;

import gregtech.api.GregTechAPI;
import gregtech.api.items.toolitem.ToolHelper;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import mezz.jei.api.ISubtypeRegistry.ISubtypeInterpreter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ToolSubtypeHandlerTest {

    private final ToolSubtypeHandler handler = new ToolSubtypeHandler();

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void missingOrEmptyMaterialReturnsNoneWithoutMutatingNbt() {
        ItemStack noTag = new ItemStack(Items.IRON_PICKAXE);
        assertEquals(ISubtypeInterpreter.NONE, handler.apply(noTag));
        assertNull(noTag.getTagCompound());

        ItemStack emptyTag = new ItemStack(Items.IRON_PICKAXE);
        emptyTag.setTagCompound(new NBTTagCompound());
        NBTTagCompound emptyBefore = emptyTag.getTagCompound().copy();
        assertEquals(ISubtypeInterpreter.NONE, handler.apply(emptyTag));
        assertEquals(emptyBefore, emptyTag.getTagCompound());

        ItemStack blankMaterial = toolStack("");
        NBTTagCompound blankBefore = blankMaterial.getTagCompound().copy();
        assertEquals(ISubtypeInterpreter.NONE, handler.apply(blankMaterial));
        assertEquals(blankBefore, blankMaterial.getTagCompound());
        assertEquals(ISubtypeInterpreter.NONE, handler.apply(ItemStack.EMPTY));

        ItemStack missingMaterialKey = new ItemStack(Items.IRON_PICKAXE);
        NBTTagCompound rootWithEmptyTool = new NBTTagCompound();
        rootWithEmptyTool.setTag(ToolHelper.TOOL_TAG_KEY, new NBTTagCompound());
        missingMaterialKey.setTagCompound(rootWithEmptyTool);
        assertEquals(ISubtypeInterpreter.NONE, handler.apply(missingMaterialKey));
        assertEquals(ISubtypeInterpreter.NONE, ToolSubtypeHandler.normalizeMaterialKey(null));
    }

    @Test
    void differentiatesMaterialsWhileIgnoringDurabilityChargeEnchantsAndLastCraftingUse() {
        ItemStack freshIron = toolStack("gregtech:iron");
        ItemStack wornIron = toolStack("gregtech:iron");
        wornIron.setItemDamage(42);
        NBTTagCompound wornRoot = wornIron.getTagCompound();
        wornRoot.setLong(ToolHelper.CHARGE_KEY, 12345L);
        wornRoot.setLong(ToolHelper.MAX_CHARGE_KEY, 100000L);
        wornRoot.setTag("ench", new NBTTagList());
        NBTTagCompound wornTool = wornRoot.getCompoundTag(ToolHelper.TOOL_TAG_KEY);
        wornTool.setInteger(ToolHelper.DURABILITY_KEY, 99);
        wornTool.setInteger(ToolHelper.MAX_DURABILITY_KEY, 255);
        wornTool.setLong(ToolHelper.LAST_CRAFTING_USE_KEY, 987654321L);

        ItemStack steel = toolStack("gregtech:steel");
        ItemStack addonAlloy = toolStack("gtqtcore:tritanium");

        assertEquals("gregtech:iron", handler.apply(freshIron));
        assertEquals(handler.apply(freshIron), handler.apply(wornIron));
        assertNotEquals(handler.apply(freshIron), handler.apply(steel));
        assertEquals("gtqtcore:tritanium", handler.apply(addonAlloy));
    }

    @Test
    void normalizesLegacyUnnamespacedAndColonPrefixedMaterialIds() {
        ItemStack legacy = toolStack("iron");
        ItemStack leadingColon = toolStack(":iron");
        ItemStack canonical = toolStack("gregtech:iron");
        NBTTagCompound legacyBefore = legacy.getTagCompound().copy();

        assertEquals("gregtech:iron", handler.apply(legacy));
        assertEquals("gregtech:iron", handler.apply(leadingColon));
        assertEquals(handler.apply(canonical), handler.apply(legacy));
        assertEquals(legacyBefore, legacy.getTagCompound());

        assertEquals(ISubtypeInterpreter.NONE, handler.apply(toolStack(":")));
        assertEquals(ISubtypeInterpreter.NONE, handler.apply(toolStack("gregtech:")));
    }

    @Test
    void resolvesCanonicalRegistryNameWhenMaterialManagerRecognizesLegacyKey() {
        IMaterialRegistryManager previous = GregTechAPI.materialManager;
        try {
            IMaterialRegistryManager manager = Mockito.mock(IMaterialRegistryManager.class);
            Material polyethylene = Mockito.mock(Material.class);
            Mockito.when(polyethylene.getRegistryName()).thenReturn("gregtech:plastic");
            Mockito.when(manager.getMaterial("plastic")).thenReturn(polyethylene);
            Mockito.when(manager.getMaterial("unknown_mod:plastic")).thenReturn(polyethylene);
            GregTechAPI.materialManager = manager;

            ItemStack legacy = toolStack("plastic");
            ItemStack alias = toolStack("unknown_mod:plastic");
            NBTTagCompound aliasBefore = alias.getTagCompound().copy();

            assertEquals("gregtech:plastic", handler.apply(legacy));
            assertEquals("gregtech:plastic", handler.apply(alias));
            assertEquals("gregtech:unregistered", handler.apply(toolStack("unregistered")));
            assertEquals(aliasBefore, alias.getTagCompound());
        } finally {
            GregTechAPI.materialManager = previous;
        }
    }

    private static ItemStack toolStack(String materialId) {
        ItemStack stack = new ItemStack(Items.IRON_PICKAXE);
        NBTTagCompound root = new NBTTagCompound();
        NBTTagCompound toolTag = new NBTTagCompound();
        toolTag.setString(ToolHelper.MATERIAL_KEY, materialId);
        root.setTag(ToolHelper.TOOL_TAG_KEY, toolTag);
        stack.setTagCompound(root);
        return stack;
    }
}
