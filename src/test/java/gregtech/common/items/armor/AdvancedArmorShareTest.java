package gregtech.common.items.armor;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.modules.IModuleManager;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

class AdvancedArmorShareTest {

    private static IModuleManager prevModule;
    private static Capability<IElectricItem> prevElectricCap;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void setUp() {
        prevModule = RecipeUnitTestFixtures.initHeadless();
        prevElectricCap = GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM;
        if (prevElectricCap == null) {
            GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        }
    }

    @AfterAll
    static void tearDown() {
        GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = prevElectricCap;
        RecipeUnitTestFixtures.restoreModuleManager(prevModule);
    }

    @Test
    void shareEnergyChargesMainAndOffhandToFullWithoutUnsupportedOperation() {
        EntityPlayer player = FluidSyncTestFixtures.newPlayer(false);
        Collections.fill(player.inventory.mainInventory, ItemStack.EMPTY);
        IElectricItem source = mockElectric(Long.MAX_VALUE, Long.MAX_VALUE, 1000L, 5, true);
        long[] discharged = { 0L };
        when(source.canUse(anyLong())).thenReturn(true);
        when(source.discharge(anyLong(), anyInt(), anyBoolean(), anyBoolean(), anyBoolean()))
                .thenAnswer(inv -> { discharged[0] += inv.getArgument(0, Long.class); return inv.getArgument(0); });
        IElectricItem overflowItem = mockElectric(0L, Long.MAX_VALUE, Long.MAX_VALUE / 2L, 3, true);
        when(overflowItem.charge(Long.MAX_VALUE, 5, true, false)).thenReturn(100L);
        long[] offCharge = { 50L };
        IElectricItem offhandItem = mockMutableBattery(offCharge, 100L, 50L, 3);
        player.inventory.mainInventory.set(0, capStack(source));
        player.inventory.mainInventory.set(1, capStack(overflowItem));
        player.inventory.offHandInventory.set(0, capStack(offhandItem));
        AdvancedNanoMuscleSuite.shareEnergy(player, source, 1L);
        assertEquals(0L, discharged[0]);
        AdvancedNanoMuscleSuite.shareEnergy(player, source, 0L);
        assertEquals(150L, discharged[0]);
        assertEquals(100L, offCharge[0]);
    }

    @Test
    void nightvisionGogglesTextureAndSlotContract() {
        NightvisionGoggles goggles = new NightvisionGoggles(2, 80_000L, 1, EntityEquipmentSlot.HEAD);
        assertEquals(EntityEquipmentSlot.HEAD, goggles.getEquipmentSlot(ItemStack.EMPTY));
        assertEquals("gregtech:textures/armor/nightvision_goggles.png",
                goggles.getArmorTexture(ItemStack.EMPTY, null, EntityEquipmentSlot.HEAD, null));
    }

    private static IElectricItem mockMutableBattery(long[] charge, long max, long limit, int tier) {
        IElectricItem item = mockElectric(charge[0], max, limit, tier, true);
        when(item.getCharge()).thenAnswer(inv -> charge[0]);
        when(item.charge(anyLong(), anyInt(), anyBoolean(), anyBoolean())).thenAnswer(inv -> {
            long room = max - charge[0];
            long delta = Math.min(room, inv.getArgument(0, Long.class));
            if (!inv.getArgument(3, Boolean.class)) charge[0] += delta;
            return delta;
        });
        return item;
    }

    private static IElectricItem mockElectric(long charge, long max, long limit, int tier, boolean chargeable) {
        IElectricItem item = Mockito.mock(IElectricItem.class);
        when(item.getCharge()).thenReturn(charge);
        when(item.getMaxCharge()).thenReturn(max);
        when(item.getTransferLimit()).thenReturn(limit);
        when(item.getTier()).thenReturn(tier);
        when(item.chargeable()).thenReturn(chargeable);
        return item;
    }

    private static ItemStack capStack(IElectricItem cap) {
        Item item = new Item() {
            @Override public ICapabilityProvider initCapabilities(ItemStack s, NBTTagCompound n) {
                return new ICapabilityProvider() {
                    @Override public boolean hasCapability(Capability<?> c, EnumFacing f) {
                        return c == GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM;
                    }
                    @SuppressWarnings("unchecked")
                    @Override public <T> T getCapability(Capability<T> c, EnumFacing f) {
                        return c == GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM ? (T) cap : null;
                    }
                };
            }
        };
        return new ItemStack(item);
    }
}
