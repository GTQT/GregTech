package gregtech.api.items.metaitem;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.capability.impl.ElectricItem;
import gregtech.api.modules.IModuleManager;
import gregtech.common.ConfigHolder;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class ElectricStatsContractTest {

    private static IModuleManager prevModule;
    private static Capability<IElectricItem> prevElectricCap;
    private static Capability<IEnergyStorage> prevFeCap;
    private static StandardMetaItem metaItem;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void setUp() {
        prevModule = RecipeUnitTestFixtures.initHeadless();
        prevElectricCap = GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM;
        prevFeCap = CapabilityEnergy.ENERGY;
        if (GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM == null) {
            GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = Mockito.mock(Capability.class);
        }
        if (CapabilityEnergy.ENERGY == null) {
            CapabilityEnergy.ENERGY = Mockito.mock(Capability.class);
        }
        metaItem = new StandardMetaItem((short) 0);
        metaItem.addItem(1, "test_battery").addComponents(ElectricStats.createRechargeableBattery(10000L, 1));
    }

    @AfterAll
    static void tearDown() {
        GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = prevElectricCap;
        CapabilityEnergy.ENERGY = prevFeCap;
        RecipeUnitTestFixtures.restoreModuleManager(prevModule);
    }

    @Test
    void factoriesModelIndexMaxStackAndSubItemsBehaveCorrectly() {
        ElectricStats battery = ElectricStats.createRechargeableBattery(10000L, 1);
        ElectricStats item = ElectricStats.createElectricItem(5000L, 2);
        ElectricStats single = ElectricStats.createBattery(4000L, 1, false);
        assertTrue(battery.chargeable && battery.dischargeable);
        assertTrue(item.chargeable && !item.dischargeable);
        assertTrue(!single.chargeable && single.dischargeable);
        assertEquals("", battery.getItemSubType(ItemStack.EMPTY));
        ItemStack stack = metaItem.getItem("test_battery").getStackForm();
        assertEquals(64, battery.getMaxStackSize(stack, 64));
        assertEquals(0, battery.getModelIndex(stack, 8));
        assertEquals(0, battery.getModelIndex(new ItemStack(Items.STICK), 8));
        NonNullList<ItemStack> subs = NonNullList.create();
        battery.getSubItems(stack, CreativeTabs.SEARCH, subs);
        assertEquals(1, subs.size());
        IElectricItem charged = subs.get(0).getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        assertEquals(10000L, charged.getCharge());
        assertEquals(ElectricItemMath.modelIndex(10000L, 10000L, 8), battery.getModelIndex(subs.get(0), 8));
        charged.discharge(5000L, 1, true, true, false);
        assertEquals(ElectricItemMath.modelIndex(5000L, 10000L, 8), battery.getModelIndex(subs.get(0), 8));
        assertEquals(0L, stack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null).getCharge());
    }

    @Test
    void maxStackSizeAcceptsNonElectricItemImplementationWithoutClassCast() {
        IElectricItem custom = Mockito.mock(IElectricItem.class);
        when(custom.getCharge()).thenReturn(25L);
        ItemStack stack = capStack(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, custom);
        ElectricStats stats = ElectricStats.createRechargeableBattery(1000L, 1);
        assertEquals(1, stats.getMaxStackSize(stack, 64));
        when(custom.getCharge()).thenReturn(0L);
        assertEquals(64, stats.getMaxStackSize(stack, 64));
    }

    @Test
    void onUpdateUsesEuToFeRatioAndOnlyDrainsActuallyInsertedEu() {
        int prevEuToFe = ConfigHolder.compat.energy.euToFeRatio;
        int prevFeToEu = ConfigHolder.compat.energy.feToEuRatio;
        boolean prevNative = ConfigHolder.compat.energy.nativeEUToFE;
        try {
            ConfigHolder.compat.energy.euToFeRatio = 4;
            ConfigHolder.compat.energy.feToEuRatio = 10;
            ConfigHolder.compat.energy.nativeEUToFE = true;
            EntityPlayer player = FluidSyncTestFixtures.newPlayer(false);
            ItemStack batStack = metaItem.getItem("test_battery").getStackForm();
            batStack.setTagCompound(new NBTTagCompound());
            batStack.getTagCompound().setBoolean("DischargeMode", true);
            ElectricItem bat = (ElectricItem) batStack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
            bat.setCharge(100L);
            IEnergyStorage fe = Mockito.mock(IEnergyStorage.class);
            when(fe.getEnergyStored()).thenReturn(360);
            when(fe.getMaxEnergyStored()).thenReturn(400);
            when(fe.receiveEnergy(40, true)).thenReturn(40);
            when(fe.receiveEnergy(40, false)).thenReturn(40);
            player.inventory.mainInventory.set(0, capStack(CapabilityEnergy.ENERGY, fe));
            ElectricStats.dischargeIntoInventory(bat, player.inventory, bat.getTransferLimit());
            assertEquals(90L, bat.getCharge());
        } finally {
            ConfigHolder.compat.energy.euToFeRatio = prevEuToFe;
            ConfigHolder.compat.energy.feToEuRatio = prevFeToEu;
            ConfigHolder.compat.energy.nativeEUToFE = prevNative;
        }
    }

    @Test
    void onUpdateDecrementsTransferLimitAcrossMultipleFeItems() {
        int prevEuToFe = ConfigHolder.compat.energy.euToFeRatio;
        boolean prevNative = ConfigHolder.compat.energy.nativeEUToFE;
        try {
            ConfigHolder.compat.energy.euToFeRatio = 4;
            ConfigHolder.compat.energy.nativeEUToFE = true;
            EntityPlayer player = FluidSyncTestFixtures.newPlayer(false);
            ItemStack batStack = metaItem.getItem("test_battery").getStackForm();
            batStack.setTagCompound(new NBTTagCompound());
            batStack.getTagCompound().setBoolean("DischargeMode", true);
            ElectricItem bat = (ElectricItem) batStack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
            bat.setCharge(200L);
            IEnergyStorage fe = Mockito.mock(IEnergyStorage.class);
            when(fe.getEnergyStored()).thenReturn(0);
            when(fe.getMaxEnergyStored()).thenReturn(400);
            when(fe.receiveEnergy(128, true)).thenReturn(40);
            when(fe.receiveEnergy(40, false)).thenReturn(40);
            when(fe.receiveEnergy(88, true)).thenReturn(40);
            player.inventory.mainInventory.set(0, capStack(CapabilityEnergy.ENERGY, fe));
            player.inventory.mainInventory.set(1, capStack(CapabilityEnergy.ENERGY, fe));
            ElectricStats.dischargeIntoInventory(bat, player.inventory, bat.getTransferLimit());
            assertEquals(180L, bat.getCharge());
        } finally {
            ConfigHolder.compat.energy.euToFeRatio = prevEuToFe;
            ConfigHolder.compat.energy.nativeEUToFE = prevNative;
        }
    }

    private static <C> ItemStack capStack(Capability<C> cap, C instance) {
        Item item = new Item() {
            @Override
            public ICapabilityProvider initCapabilities(ItemStack s, NBTTagCompound n) {
                return new ICapabilityProvider() {
                    @Override
                    public boolean hasCapability(Capability<?> c, EnumFacing f) { return c == cap; }
                    @SuppressWarnings("unchecked")
                    @Override
                    public <T> T getCapability(Capability<T> c, EnumFacing f) { return c == cap ? (T) instance : null; }
                };
            }
        };
        return new ItemStack(item);
    }
}
