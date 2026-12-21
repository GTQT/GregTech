package gregtech.integration.tconstruct.traits;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.modules.IModuleManager;
import gregtech.integration.tconstruct.traits.ModifierGTElectric.ElectricToolBuffer;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.capabilities.Capability;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import slimeknights.tconstruct.library.utils.TagUtil;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TiCElectricBufferTest {

    private static IModuleManager prevModules;

    @BeforeAll
    static void boot() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void shutdown() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void electricBufferChargesDischargesSimulatesAndNotifiesListeners() {
        ElectricToolBuffer buffer = new ElectricToolBuffer(new ItemStack(Items.IRON_PICKAXE, 1));
        AtomicInteger notifications = new AtomicInteger();
        buffer.addChargeListener((s, c) -> notifications.incrementAndGet());

        assertTrue(buffer.chargeable());
        assertFalse(buffer.canProvideChargeExternally());
        assertEquals(ModifierGTElectric.DEFAULT_MAX_CHARGE, buffer.getMaxCharge());
        assertEquals(GTValues.V[ModifierGTElectric.DEFAULT_TIER], buffer.getTransferLimit());
        assertEquals(128L, buffer.charge(500L, 2, false, true));
        assertEquals(0L, buffer.charge(0L, 2, true, false));
        assertEquals(0L, buffer.discharge(100L, 2, true, false, false));
        assertEquals(0, notifications.get());

        assertEquals(500L, buffer.charge(500L, 2, true, false));
        assertEquals(300L, buffer.discharge(300L, 2, true, false, true));
        assertEquals(300L, buffer.discharge(300L, 2, true, false, false));
        assertEquals(200L, buffer.getCharge());
        assertEquals(2, notifications.get());
    }

    @Test
    @SuppressWarnings("unchecked")
    void electricBufferCapabilityProviderMatchesOnlyElectricCapability() {
        ElectricToolBuffer buffer = new ElectricToolBuffer(new ItemStack(Items.IRON_PICKAXE, 1));
        Capability<IElectricItem> prev = GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM;
        Capability<IElectricItem> electricCap = Mockito.mock(Capability.class);
        Capability<Object> otherCap = Mockito.mock(Capability.class);
        try {
            GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = electricCap;
            assertTrue(buffer.hasCapability(electricCap, null));
            assertSame(buffer, buffer.getCapability(electricCap, null));
            assertFalse(buffer.hasCapability(otherCap, null));
            assertNull(buffer.getCapability(otherCap, null));
            assertFalse(buffer.hasCapability(null, null));
            assertNull(buffer.getCapability(null, null));
        } finally {
            GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = prev;
        }
    }

    @Test
    void electricBufferClampsCorruptNbtAndValidatesSetters() {
        ItemStack stack = new ItemStack(Items.IRON_PICKAXE, 1);
        ElectricToolBuffer buffer = new ElectricToolBuffer(stack);
        NBTTagCompound toolTag = TagUtil.getToolTag(stack);
        toolTag.setInteger(ModifierGTElectric.NBT_TIER, 999);
        toolTag.setLong(ModifierGTElectric.NBT_CHARGE, -50L);
        TagUtil.setToolTag(stack, toolTag);

        assertEquals(GTValues.V.length - 1, buffer.getTier());
        assertEquals(0L, buffer.getCharge());

        buffer.setTier(3);
        buffer.setMaxChargeOverride(5000L);
        buffer.setInfiniteCharge(true);
        assertEquals(3, buffer.getTier());
        assertEquals(5000L, buffer.getMaxCharge());
        assertEquals(5000L, buffer.getCharge());
        assertEquals(300L, buffer.discharge(300L, 3, true, false, false));
        assertEquals(5000L, buffer.getCharge());

        assertThrows(IllegalArgumentException.class, () -> buffer.setTier(-1));
        assertThrows(IllegalArgumentException.class, () -> buffer.setTier(GTValues.V.length));
        assertThrows(IllegalArgumentException.class, () -> buffer.setMaxChargeOverride(-1L));
    }

    @Test
    void settersPersistToFreshStacksAndNotifyChargeListeners() {
        ItemStack tierStack = new ItemStack(Items.IRON_PICKAXE, 1);
        new ElectricToolBuffer(tierStack).setTier(4);
        assertEquals(4, new ElectricToolBuffer(tierStack).getTier());

        ItemStack maxStack = new ItemStack(Items.IRON_PICKAXE, 1);
        ElectricToolBuffer maxBuf = new ElectricToolBuffer(maxStack);
        AtomicInteger maxEvents = new AtomicInteger();
        maxBuf.addChargeListener((s, c) -> maxEvents.incrementAndGet());
        maxBuf.setMaxChargeOverride(7777L);
        assertEquals(7777L, new ElectricToolBuffer(maxStack).getMaxCharge());
        assertEquals(1, maxEvents.get());

        ItemStack infStack = new ItemStack(Items.IRON_PICKAXE, 1);
        ElectricToolBuffer infBuf = new ElectricToolBuffer(infStack);
        AtomicInteger infEvents = new AtomicInteger();
        infBuf.addChargeListener((s, c) -> infEvents.incrementAndGet());
        infBuf.setInfiniteCharge(true);
        assertEquals(ModifierGTElectric.DEFAULT_MAX_CHARGE, new ElectricToolBuffer(infStack).getCharge());
        assertEquals(1, infEvents.get());
    }
}
