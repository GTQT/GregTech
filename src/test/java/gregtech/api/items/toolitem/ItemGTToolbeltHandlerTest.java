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

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemGTToolbeltHandlerTest {

    private static IModuleManager prevModule;
    private static Capability<IItemHandler> prevItemCap;
    private static IMaterialRegistryManager prevMaterialManager;
    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;
    private static ItemGTToolbelt toolbelt;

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
        if (GregTechAPI.materialManager == null) {
            GregTechAPI.materialManager = Mockito.mock(IMaterialRegistryManager.class);
        }
        prevItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
        toolbelt = new ItemGTToolbelt("gregtech", "test_belt", () -> ItemStack.EMPTY);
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
    void deserializeIgnoresUntrustedSizeAndClampsSelectedSlot() {
        ItemGTToolbelt.ToolStackHandler handler = new ItemGTToolbelt.ToolStackHandler(3);
        handler.setSelectedSlot(2);
        NBTTagCompound corrupt = new NBTTagCompound();
        corrupt.setInteger("Size", 50000);
        corrupt.setByte("SelectedSlot", (byte) 9);
        NBTTagList items = new NBTTagList();
        NBTTagCompound outOfBounds = new NBTTagCompound();
        outOfBounds.setInteger("Slot", 40000);
        new ItemStack(Items.IRON_PICKAXE).writeToNBT(outOfBounds);
        items.appendTag(outOfBounds);
        corrupt.setTag("Items", items);
        handler.deserializeNBT(corrupt);
        assertEquals(3, handler.getSlots());
        assertEquals(2, handler.getSelectedSlot());
        handler.setSize(1);
        assertEquals(0, handler.getSelectedSlot());
    }

    @Test
    void zeroSlotHandlerAndFallbackStayImmutableAndSafe() {
        ItemGTToolbelt.ToolStackHandler empty = new ItemGTToolbelt.ToolStackHandler(0);
        empty.incrementSelectedSlot();
        assertEquals(-1, empty.getSelectedSlot());
        empty.decrementSelectedSlot();
        assertEquals(-1, empty.getSelectedSlot());
        empty.setSelectedSlot(5);
        assertEquals(-1, empty.getSelectedSlot());
        empty.dealCraftDamageToSlot(0);

        ItemGTToolbelt.FALLBACK.setSelectedSlot(2);
        ItemGTToolbelt.FALLBACK.incrementSelectedSlot();
        ItemGTToolbelt.FALLBACK.disablePassthrough();
        assertEquals(-1, ItemGTToolbelt.FALLBACK.getSelectedSlot());
        assertEquals(0, ItemGTToolbelt.FALLBACK.getSlots());
        ItemGTToolbelt.FALLBACK.setSize(5);
        assertEquals(0, ItemGTToolbelt.FALLBACK.getSlots());
    }

    @Test
    void getHarvestLevelDelegatesSelectedStackRatherThanBeltStack() {
        ItemStack belt = new ItemStack(toolbelt);
        ItemGTToolbelt.ToolStackHandler handler =
                (ItemGTToolbelt.ToolStackHandler) belt.getCapability(
                        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        Item markerTool = new Item() {
            @Override
            public int getHarvestLevel(@NotNull ItemStack stack, @NotNull String toolClass,
                                       @Nullable EntityPlayer player, @Nullable IBlockState blockState) {
                return stack.getItem() == this ? 7 : -1;
            }
        };
        handler.setStackInSlot(0, new ItemStack(markerTool));
        handler.setSelectedSlot(0);
        assertEquals(7, toolbelt.getHarvestLevel(belt, ToolClasses.PICKAXE, null, null));
    }

    @Test
    void providerHandlesMissingToolPropertyAndShareTagRoundTrips() {
        ItemStack belt = new ItemStack(toolbelt);
        ToolHelper.getToolTag(belt).setString(ToolHelper.MATERIAL_KEY, "nonexistent_mat");
        ItemGTToolbelt.ToolbeltCapabilityProvider provider = new ItemGTToolbelt.ToolbeltCapabilityProvider(belt);
        assertEquals(4, provider.getHandler().getSlots());
        ItemGTToolbelt.ToolStackHandler handler =
                (ItemGTToolbelt.ToolStackHandler) belt.getCapability(
                        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        handler.setSelectedSlot(1);
        NBTTagCompound share = toolbelt.getNBTShareTag(belt);
        ItemStack copy = new ItemStack(toolbelt);
        toolbelt.readNBTShareTag(copy, share);
        assertEquals(1, toolbelt.getSelectedSlot(copy));
        assertTrue(toolbelt.hasContainerItem(belt));
        assertFalse(toolbelt.shouldGetContainerItem());
        assertEquals(Collections.emptySet(), handler.getToolClasses(true));
    }
}
