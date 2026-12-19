package gregtech.api.items.metaitem;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.items.metaitem.stats.IItemCapabilityProvider;
import gregtech.api.items.metaitem.stats.IItemComponent;
import gregtech.api.items.metaitem.stats.IItemDurabilityManager;
import gregtech.api.items.metaitem.stats.IItemModelDispatcher;
import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MetaItemCoreTest {

    private static IModuleManager prevModule;
    private static Capability<IElectricItem> prevElectricCap;
    private static StandardMetaItem metaItem;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void setUp() {
        prevModule = RecipeUnitTestFixtures.initHeadless();
        prevElectricCap = GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM;
        if (GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM == null) {
            GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = Mockito.mock(Capability.class);
        }
        metaItem = new StandardMetaItem((short) 10);
        metaItem.setTranslationKey("testmeta");
        metaItem.addItem(1, "plain").setRarity(EnumRarity.RARE).setTier(3).setBurnValue(400).setMaxStackSize(16);
        metaItem.addItem(2, "battery").addComponents(ElectricStats.createRechargeableBattery(5000L, 1));
        metaItem.addItem(3, "null_cap").addComponents((IItemCapabilityProvider) s -> null);
        IItemModelDispatcher disp = (s, max) -> Math.min(max, 1);
        metaItem.addItem(4, "multi_model").setModelAmount(3).addComponents(disp);
        metaItem.addItem(5, "dur").addComponents((IItemDurabilityManager) s -> 0.42D);
        metaItem.addItem(6, "hidden").setInvisible();
    }

    @AfterAll
    static void tearDown() {
        GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = prevElectricCap;
        RecipeUnitTestFixtures.restoreModuleManager(prevModule);
    }

    @Test
    void addItemValidatesBoundsAndDuplicateIds() {
        assertThrows(IllegalArgumentException.class, () -> metaItem.addItem(1, "dup"));
        assertThrows(IllegalArgumentException.class, () -> metaItem.addItem(-20, "neg"));
        assertThrows(IllegalArgumentException.class, () -> metaItem.addItem(Short.MAX_VALUE, "big"));
        assertNotNull(metaItem.getItem((short) 1));
        assertSame(metaItem.getItem("plain"), metaItem.getItem(metaItem.getItem("plain").getStackForm()));
        assertNull(metaItem.getItem("missing"));
    }

    @Test
    void valueItemGettersAndValidationGuardBadInputs() {
        MetaItem<?>.MetaValueItem plain = metaItem.getItem("plain");
        ItemStack stack = plain.getStackForm();
        assertEquals(EnumRarity.RARE, metaItem.getRarity(stack));
        assertEquals(3, metaItem.getTier(stack));
        assertEquals(400, metaItem.getItemBurnTime(stack));
        assertEquals(16, metaItem.getItemStackLimit(stack));
        assertEquals("testmeta.plain", metaItem.getTranslationKey(stack));
        assertEquals("testmeta", metaItem.getTranslationKey());
        assertThrows(IllegalArgumentException.class, () -> plain.setMaxStackSize(0));
        assertThrows(IllegalArgumentException.class, () -> plain.setBurnValue(0));
        assertThrows(IllegalArgumentException.class, () -> plain.setModelAmount(0));
        assertThrows(IllegalArgumentException.class, () -> plain.setRecyclingData(null));
        assertThrows(IllegalArgumentException.class, () -> plain.setUnificationData(null, null));
        assertThrows(IllegalArgumentException.class, () -> plain.addOreDict((String) null));
    }

    @Test
    void initCapabilitiesFiltersNullProvidersAndHandlesMissingItem() {
        ItemStack missing = new ItemStack(metaItem, 1, 999);
        assertNull(metaItem.initCapabilities(missing, null));
        ItemStack nullCap = metaItem.getItem("null_cap").getStackForm();
        ICapabilityProvider combined = metaItem.initCapabilities(nullCap, null);
        assertNotNull(combined);
        assertFalse(combined.hasCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null));
        assertEquals(0.42D, metaItem.getDurabilityForDisplay(metaItem.getItem("dur").getStackForm()));
        assertEquals(-1.0D, metaItem.getDurabilityForDisplay(missing));
        assertEquals(1, metaItem.getModelIndex(metaItem.getItem("multi_model").getStackForm()));
        assertEquals(0, metaItem.getModelIndex(metaItem.getItem("plain").getStackForm()));
    }

    @Test
    void chargedInfiniteAndOverrideStacksEnforceElectricContract() {
        MetaItem<?>.MetaValueItem battery = metaItem.getItem("battery");
        MetaItem<?>.MetaValueItem plain = metaItem.getItem("plain");
        assertThrows(IllegalStateException.class, () -> plain.getChargedStack(100L));
        assertThrows(IllegalStateException.class, plain::getInfiniteChargedStack);
        assertThrows(IllegalStateException.class, () -> plain.getMaxChargeOverrideStack(100L));
        ItemStack charged = battery.getChargedStack(2500L);
        IElectricItem e = charged.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        assertEquals(2500L, e.getCharge());
        ItemStack infinite = battery.getInfiniteChargedStack();
        assertEquals(5000L, infinite.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null).getCharge());
        ItemStack override = battery.getMaxChargeOverrideStack(9000L);
        assertEquals(9000L, override.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null).getMaxCharge());
        assertFalse(metaItem.getItem("hidden").isInCreativeTab(CreativeTabs.SEARCH));
        assertTrue(plain.isInCreativeTab(CreativeTabs.SEARCH));
        IItemComponent unused = new IItemComponent() {};
        assertNotNull(unused);
    }
}
