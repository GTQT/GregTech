package gregtech.common.items.battery;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.capability.impl.ElectricItem;
import gregtech.api.modules.IModuleManager;
import gregtech.testutil.ItemHandlerTestSupport;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.IEventListener;
import net.minecraftforge.fml.common.eventhandler.ListenerList;
import net.minecraftforge.items.IItemHandler;

import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class BatteryCaseTestSupport {

    static final long BATTERY_CAPACITY = 10_000_000L;
    private static final ResourceLocation CASE_CAP_KEY = new ResourceLocation("gregtech", "test_battery_case_cap");
    private static final ResourceLocation BATTERY_CAP_KEY = new ResourceLocation("gregtech", "test_ev_battery_cap");

    private BatteryCaseTestSupport() {}

    @SuppressWarnings("unchecked")
    static Env startEnv() {
        IModuleManager prevModule = RecipeUnitTestFixtures.initHeadless();
        Capability<IItemHandler> prevItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
        Capability<IElectricItem> prevElectricCap = GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM;
        if (GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM == null) {
            GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM =
                    Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        }
        int busId = findMainBusId();
        IEventListener listener = event -> {
            if (event instanceof AttachCapabilitiesEvent<?> attach && attach.getObject() instanceof ItemStack stack) {
                if (stack.getItem() == Items.SADDLE) {
                    attach.addCapability(CASE_CAP_KEY, new BatteryCaseBehavior.BatteryCaseProvider(stack));
                } else if (stack.getItem() == Items.MINECART) {
                    attach.addCapability(BATTERY_CAP_KEY,
                            new ElectricItem(stack, BATTERY_CAPACITY, GTValues.EV, true, true));
                }
            }
        };
        new AttachCapabilitiesEvent<>(ItemStack.class, ItemStack.EMPTY).getListenerList()
                .register(busId, EventPriority.NORMAL, listener);
        return new Env(prevModule, prevItemCap, prevElectricCap, busId, listener);
    }

    private static int findMainBusId() {
        Event probe = new Event();
        ListenerList list = probe.getListenerList();
        for (int id = 0; id < 16; id++) {
            boolean[] hit = new boolean[1];
            IEventListener marker = e -> hit[0] = true;
            list.register(id, EventPriority.NORMAL, marker);
            MinecraftForge.EVENT_BUS.post(probe);
            list.unregister(id, marker);
            if (hit[0]) return id;
        }
        throw new IllegalStateException("MinecraftForge.EVENT_BUS id not found");
    }

    static ItemStack newCaseStack() { return new ItemStack(Items.SADDLE); }

    static ItemStack newCaseWithBatteries(long... charges) {
        ItemStack stack = newCaseStack();
        BatteryCaseInventory inv = BatteryCaseBehavior.getInventory(stack);
        for (int i = 0; i < charges.length; i++) {
            assertTrue(inv.insertItem(i, evBattery(charges[i]), false).isEmpty());
        }
        return stack;
    }

    static ItemStack evBattery(long charge) {
        ItemStack battery = new ItemStack(Items.MINECART);
        assertEquals(charge, electricOf(battery).charge(charge, GTValues.EV, true, false));
        return battery;
    }

    static IElectricItem electricOf(ItemStack stack) {
        IElectricItem item = stack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        assertNotNull(item);
        return item;
    }

    static NBTTagCompound invTag(int size, int slot, ItemStack stack) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("Size", size);
        NBTTagList items = new NBTTagList();
        NBTTagCompound entry = new NBTTagCompound();
        entry.setInteger("Slot", slot);
        stack.writeToNBT(entry);
        items.appendTag(entry);
        tag.setTag("Items", items);
        return tag;
    }

    static final class Env implements AutoCloseable {

        private final IModuleManager prevModule;
        private final Capability<IItemHandler> prevItemCap;
        private final Capability<IElectricItem> prevElectricCap;
        private final int busId;
        private final IEventListener listener;

        Env(IModuleManager prevModule, Capability<IItemHandler> prevItemCap, Capability<IElectricItem> prevElectricCap,
            int busId, IEventListener listener) {
            this.prevModule = prevModule;
            this.prevItemCap = prevItemCap;
            this.prevElectricCap = prevElectricCap;
            this.busId = busId;
            this.listener = listener;
        }

        @Override
        public void close() {
            new AttachCapabilitiesEvent<>(ItemStack.class, ItemStack.EMPTY).getListenerList()
                    .unregister(busId, listener);
            GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = prevElectricCap;
            ItemHandlerTestSupport.restoreItemHandlerCapability(prevItemCap);
            RecipeUnitTestFixtures.restoreModuleManager(prevModule);
        }
    }
}
