package gregtech.api.items.toolitem;

import gregtech.api.GregTechAPI;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.testutil.ItemHandlerTestSupport;
import gregtech.testutil.PlungerTestFixtures;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemGTToolbeltHandlerEdgeTest {

    private static IModuleManager prevModule;
    private static Capability<IItemHandler> prevItemCap;
    private static IMaterialRegistryManager prevMaterialManager;
    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;
    private static ItemGTToolbelt toolbelt;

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
        if (GregTechAPI.materialManager == null) {
            GregTechAPI.materialManager = Mockito.mock(IMaterialRegistryManager.class);
        }
        prevItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
        toolbelt = new ItemGTToolbelt("gregtech", "test_belt_edge", () -> ItemStack.EMPTY);
    }

    @AfterAll
    static void tearDown() {
        ItemHandlerTestSupport.restoreItemHandlerCapability(prevItemCap);
        GregTechAPI.materialManager = prevMaterialManager;
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
        RecipeUnitTestFixtures.restoreModuleManager(prevModule);
    }

    @Test
    void nbtShareTagPreservesOrClearsItemStackTagCompound() {
        ItemStack belt = new ItemStack(toolbelt);
        NBTTagCompound custom = new NBTTagCompound();
        custom.setInteger("k", 9);
        belt.setTagCompound(custom);
        NBTTagCompound share = toolbelt.getNBTShareTag(belt);
        assertEquals(9, share.getCompoundTag("NBT").getInteger("k"));

        ItemStack copy = new ItemStack(toolbelt);
        toolbelt.readNBTShareTag(copy, share);
        assertEquals(9, copy.getTagCompound().getInteger("k"));
        toolbelt.readNBTShareTag(copy, new NBTTagCompound());
        assertNull(copy.getTagCompound());
        toolbelt.readNBTShareTag(copy, null);
        assertNull(copy.getTagCompound());
    }

    @Test
    void incrementAndDecrementSelectedSlotWrapAroundOnNonEmptyHandler() {
        ItemGTToolbelt.ToolStackHandler handler = new ItemGTToolbelt.ToolStackHandler(2);
        assertEquals(-1, handler.getSelectedSlot());
        handler.incrementSelectedSlot();
        assertEquals(0, handler.getSelectedSlot());
        handler.incrementSelectedSlot();
        assertEquals(1, handler.getSelectedSlot());
        handler.incrementSelectedSlot();
        assertEquals(-1, handler.getSelectedSlot());
        handler.decrementSelectedSlot();
        assertEquals(1, handler.getSelectedSlot());
        handler.decrementSelectedSlot();
        assertEquals(0, handler.getSelectedSlot());
        handler.decrementSelectedSlot();
        assertEquals(-1, handler.getSelectedSlot());
    }

    @Test
    void toolClassesAndContentsChangedTrackSelectedAndAggregateTools() {
        int[] parentCallbacks = new int[1];
        ItemGTToolbelt.ToolStackHandler handler = new ItemGTToolbelt.ToolStackHandler(2) {
            @Override
            protected void onContentsChanged(int slot) {
                super.onContentsChanged(slot);
                parentCallbacks[0]++;
            }
        };
        handler.setStackInSlot(0, new ItemStack(Items.IRON_PICKAXE));
        handler.setStackInSlot(1, new ItemStack(Items.IRON_SHOVEL));
        assertTrue(parentCallbacks[0] >= 2);
        assertEquals(Collections.emptySet(), handler.getToolClasses(true));
        assertEquals(new HashSet<>(Arrays.asList(ToolClasses.PICKAXE, ToolClasses.SHOVEL)),
                handler.getToolClasses(false));
        handler.setSelectedSlot(0);
        assertEquals(Collections.singleton(ToolClasses.PICKAXE), handler.getToolClasses(true));
        handler.setStackInSlot(0, new ItemStack(Items.STICK));
        assertEquals(Collections.singleton(ToolClasses.SHOVEL), handler.getToolClasses(false));
    }

    @Test
    void deserializeAndDealCraftDamageUpdateCacheAndRespectBounds() {
        ItemGTToolbelt.ToolStackHandler handler = new ItemGTToolbelt.ToolStackHandler(2);
        NBTTagCompound tag = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        NBTTagCompound neg = new NBTTagCompound();
        neg.setInteger("Slot", -1);
        new ItemStack(Items.IRON_AXE).writeToNBT(neg);
        list.appendTag(neg);
        NBTTagCompound valid = new NBTTagCompound();
        valid.setInteger("Slot", 1);
        new ItemStack(Items.IRON_SHOVEL).writeToNBT(valid);
        list.appendTag(valid);
        tag.setTag("Items", list);
        handler.deserializeNBT(tag);
        assertEquals(Collections.singleton(ToolClasses.SHOVEL), handler.getToolClasses(false));
        handler.deserializeNBT(null);
        assertTrue(handler.getStackInSlot(1).isEmpty());
        assertEquals(Collections.emptySet(), handler.getToolClasses(false));

        Item containerTool = new Item() {
            @NotNull @Override public ItemStack getContainerItem(@NotNull ItemStack s) { return new ItemStack(Items.STICK); }
        };
        handler.setStackInSlot(0, new ItemStack(containerTool));
        handler.dealCraftDamageToSlot(-1);
        handler.dealCraftDamageToSlot(2);
        handler.dealCraftDamageToSlot(0);
        assertEquals(Items.STICK, handler.getStackInSlot(0).getItem());
    }
}
