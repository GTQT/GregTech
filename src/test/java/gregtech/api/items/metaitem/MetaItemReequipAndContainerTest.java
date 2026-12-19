package gregtech.api.items.metaitem;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.items.metaitem.stats.IItemContainerItemProvider;
import gregtech.api.items.metaitem.stats.IItemUseManager;
import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.EnumAction;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.capabilities.Capability;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MetaItemReequipAndContainerTest {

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
        metaItem = new StandardMetaItem((short) 0);
        metaItem.addItem(1, "electric").addComponents(ElectricStats.createRechargeableBattery(5000L, 1));
        metaItem.addItem(2, "container").addComponents((IItemContainerItemProvider) s -> {
            s.setCount(2);
            return s;
        });
        metaItem.addItem(3, "usable").addComponents(new IItemUseManager() {
            @Override public void onItemUseStart(ItemStack s, EntityPlayer p) {}
            @Override public boolean canStartUsing(ItemStack s, EntityPlayer p) { return false; }
            @Override public EnumAction getUseAction(ItemStack s) { return EnumAction.BLOCK; }
            @Override public int getMaxItemUseDuration(ItemStack s) { return 40; }
            @Override public void onItemUsingTick(ItemStack s, EntityPlayer p, int c) {}
            @Override public void onPlayerStoppedItemUsing(ItemStack s, EntityPlayer p, int t) {}
            @Override public ItemStack onItemUseFinish(ItemStack s, EntityPlayer p) { return s; }
        });
    }

    @AfterAll
    static void tearDown() {
        GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = prevElectricCap;
        RecipeUnitTestFixtures.restoreModuleManager(prevModule);
    }

    @Test
    void reequipIgnoresChargeChangesOnlyWhenItemAndOtherNbtMatch() {
        MetaItem<?>.MetaValueItem electric = metaItem.getItem("electric");
        ItemStack a = electric.getChargedStack(100L);
        ItemStack b = electric.getChargedStack(400L);
        assertFalse(metaItem.shouldCauseReequipAnimation(a, b, false));
        b.getTagCompound().setString("Extra", "diff");
        assertTrue(metaItem.shouldCauseReequipAnimation(a, b, false));
        assertTrue(metaItem.shouldCauseReequipAnimation(a, new ItemStack(Items.STICK), false));
    }

    @Test
    void containerItemCopiesAndNormalizesStackSizeToOne() {
        ItemStack stack = metaItem.getItem("container").getStackForm(5);
        ItemStack missing = new ItemStack(metaItem, 1, 999);
        assertFalse(metaItem.hasContainerItem(missing));
        assertTrue(metaItem.getContainerItem(missing).isEmpty());
        assertTrue(metaItem.hasContainerItem(stack));
        ItemStack container = metaItem.getContainerItem(stack);
        assertEquals(5, stack.getCount());
        assertEquals(2, container.getCount());
        assertFalse(metaItem.hasContainerItem(metaItem.getItem("electric").getStackForm()));
    }

    @Test
    void useManagerAndDisplayFallbackWorkForRegisteredAndMissingItems() {
        ItemStack usable = metaItem.getItem("usable").getStackForm();
        ItemStack missing = new ItemStack(metaItem, 1, 999);
        assertEquals(EnumAction.BLOCK, metaItem.getItemUseAction(usable));
        assertEquals(40, metaItem.getMaxItemUseDuration(usable));
        assertEquals(EnumAction.NONE, metaItem.getItemUseAction(missing));
        assertEquals(0, metaItem.getMaxItemUseDuration(missing));
        assertEquals("invalid item", metaItem.getItemStackDisplayName(missing));
        assertFalse(metaItem.showDurabilityBar(usable));
        NBTTagCompound tag = new NBTTagCompound();
        tag.setLong("Charge", 500L);
        ItemStack tagged = metaItem.getItem("electric").getStackForm(1);
        tagged.setTagCompound(tag);
        assertEquals(500L, tagged.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null).getCharge());
    }
}
