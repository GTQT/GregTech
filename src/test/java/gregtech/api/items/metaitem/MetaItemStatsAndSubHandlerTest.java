package gregtech.api.items.metaitem;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.capability.impl.ElectricItem;
import gregtech.api.capability.impl.GTFluidHandlerItemStack;
import gregtech.api.items.metaitem.stats.ItemFluidContainer;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.info.MaterialIconSet;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.util.RandomPotionEffect;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.init.MobEffects;
import net.minecraft.item.EnumAction;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class MetaItemStatsAndSubHandlerTest {

    private static IModuleManager prevModule;
    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;
    private static Capability<IElectricItem> prevElectricCap;
    private static Capability<IFluidHandlerItem> prevFluidCap;
    private static MetaOreDictItem oreDictItem;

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
        prevElectricCap = GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM;
        prevFluidCap = CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
        if (GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM == null) {
            GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = Mockito.mock(Capability.class);
        }
        if (CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY == null) {
            CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY = Mockito.mock(Capability.class);
        }
        oreDictItem = new MetaOreDictItem((short) 0);
    }

    @AfterAll
    static void tearDown() {
        GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = prevElectricCap;
        CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY = prevFluidCap;
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
        RecipeUnitTestFixtures.restoreModuleManager(prevModule);
    }

    @Test
    void defaultSubItemHandlerDoesNotMutateSourceAndHandlesEmptyTankProps() {
        Item electric = new Item() {
            @Override
            public ICapabilityProvider initCapabilities(ItemStack s, NBTTagCompound n) {
                return new ElectricItem(s, 1000L, 1, true, true);
            }
        };
        ItemStack source = new ItemStack(electric);
        NonNullList<ItemStack> subs = NonNullList.create();
        DefaultSubItemHandler.INSTANCE.getSubItems(source, CreativeTabs.MISC, subs);
        assertEquals(2, subs.size());
        assertEquals(0L, source.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null).getCharge());
        assertEquals(1000L, subs.get(1).getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null).getCharge());
        IFluidHandlerItem emptyHandler = Mockito.mock(IFluidHandlerItem.class);
        when(emptyHandler.getTankProperties()).thenReturn(new IFluidTankProperties[0]);
        ItemStack emptyFluidStack = fluidCapStack(emptyHandler);
        assertEquals("", DefaultSubItemHandler.getFluidContainerSubType(emptyFluidStack));
    }

    @Test
    void foodStatsHandlesPropertiesContainerAndEmptyAddInfo() {
        EntityPlayer player = FluidSyncTestFixtures.newPlayer(false);
        ItemStack bowl = new ItemStack(Items.BOWL);
        FoodStats soup = new FoodStats(6, 0.5F, true, true, bowl,
                new RandomPotionEffect(MobEffects.SPEED, 100, 0, 100));
        assertEquals(6, soup.getFoodLevel(ItemStack.EMPTY, player));
        assertEquals(0.5F, soup.getSaturation(ItemStack.EMPTY, player));
        assertTrue(soup.alwaysEdible(ItemStack.EMPTY, player));
        assertEquals(EnumAction.DRINK, soup.getFoodAction(ItemStack.EMPTY));
        assertEquals(EnumAction.EAT, new FoodStats(4, 0.3F).getFoodAction(ItemStack.EMPTY));
        ItemStack returned = soup.onFoodEaten(ItemStack.EMPTY, player);
        assertEquals(Items.BOWL, returned.getItem());
        List<String> lines = new ArrayList<>();
        soup.addInformation(returned, lines);
        assertTrue(lines.isEmpty());
    }

    @Test
    void oreDictValueItemFormatsNameFormulaAndHandlesEmptyLookup() {
        MetaOreDictItem.OreDictValueItem entry = oreDictItem.addOreDictItem(
                1, "copper_sulfate", 0x3366FF, MaterialIconSet.DULL, OrePrefix.dust, "CuSO4");
        assertEquals("dustCopperSulfate", entry.getOre());
        assertEquals("copper_sulfate_dust", entry.getName());
        assertEquals("CuSO4", entry.getFormula());
        assertEquals(0x3366FF, entry.getMaterialRGB());
        assertEquals("CuSO₄", oreDictItem.OREDICT_TO_FORMULA.get("dustCopperSulfate"));
        ItemStack missing = entry.getItemStack(5);
        assertTrue(missing.isEmpty());
        assertEquals(0, missing.getCount());
    }

    @Test
    void itemFluidContainerGetContainerItemDoesNotMutateInputStack() {
        Item cellItem = FluidSyncTestFixtures.registerFluidHandlerItem("test_container_item_14d",
                s -> new GTFluidHandlerItemStack(s, 1000));
        ItemStack full = FluidSyncTestFixtures.fluidCell(cellItem, FluidRegistry.WATER, 1);
        ItemFluidContainer behavior = new ItemFluidContainer(true);
        ItemStack emptied = behavior.getContainerItem(full);
        assertFalse(emptied.isEmpty());
        FluidStack remaining = full.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)
                .drain(1000, false);
        assertEquals(1000, remaining.amount);
        assertTrue(behavior.getContainerItem(emptied).isEmpty());
        ItemStack plain = new ItemStack(Items.STICK);
        assertFalse(plain == behavior.getContainerItem(plain));
    }

    private static ItemStack fluidCapStack(IFluidHandlerItem handler) {
        Item item = new Item() {
            @Override
            public ICapabilityProvider initCapabilities(ItemStack s, NBTTagCompound n) {
                return new ICapabilityProvider() {
                    @Override
                    public boolean hasCapability(Capability<?> c, EnumFacing f) {
                        return c == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
                    }
                    @SuppressWarnings("unchecked")
                    @Override
                    public <T> T getCapability(Capability<T> c, EnumFacing f) {
                        return c == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY ? (T) handler : null;
                    }
                };
            }
        };
        return new ItemStack(item);
    }
}
