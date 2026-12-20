package gregtech.api.pattern.casing;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class StructureChannelRegistryTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        Bootstrap.register();
    }

    @Test
    void registersUniqueChannelAndRejectsDuplicatesAndBlankNames() {
        String name = "test:p18:channel_reg_unique";
        StructureChannel channel = new SimpleStructureChannel(name);
        if (StructureChannelRegistry.getByName(name) == null) {
            StructureChannelRegistry.register(channel);
        }
        assertSame(channel, StructureChannelRegistry.getByName(name));
        assertTrue(StructureChannelRegistry.getAll().contains(channel));
        assertThrows(IllegalArgumentException.class,
                () -> StructureChannelRegistry.register(new SimpleStructureChannel(name)));

        StructureChannel blank = Mockito.mock(StructureChannel.class);
        when(blank.getName()).thenReturn("");
        assertThrows(IllegalArgumentException.class, () -> StructureChannelRegistry.register(blank));
        when(blank.getName()).thenReturn(null);
        assertThrows(IllegalArgumentException.class, () -> StructureChannelRegistry.register(blank));
    }

    @Test
    void registerIndicatorCopiesStackAndEmptyStackRemovesEntry() {
        StructureChannel channel = new SimpleStructureChannel("test:p18:indicator_copy");
        ItemStack stack = new ItemStack(Items.IRON_INGOT, 3);
        StructureChannelRegistry.registerIndicator(channel, 2, stack);
        stack.setCount(1);

        assertTrue(StructureChannelRegistry.hasIndicator(channel, 2));
        ItemStack fetched = StructureChannelRegistry.getIndicator(channel, 2);
        assertEquals(3, fetched.getCount());
        fetched.setCount(1);
        assertEquals(3, StructureChannelRegistry.getIndicator(channel, 2).getCount());

        StructureChannelRegistry.registerIndicator(channel, 2, ItemStack.EMPTY);
        assertFalse(StructureChannelRegistry.hasIndicator(channel, 2));
        assertTrue(StructureChannelRegistry.getIndicator(channel, 2).isEmpty());
    }

    @Test
    void registerIndicatorsFromGroupKeepsFirstPrimaryNonEmptyPerTier() {
        StructureChannel channel = new SimpleStructureChannel("test:p18:indicator_primary");
        ICasing empty = Mockito.mock(ICasing.class);
        when(empty.getTier()).thenReturn(1);
        when(empty.getItemStack()).thenReturn(ItemStack.EMPTY);
        ICasing primary = Mockito.mock(ICasing.class);
        when(primary.getTier()).thenReturn(1);
        when(primary.getItemStack()).thenReturn(new ItemStack(Items.GOLD_INGOT, 1));
        ICasing fallback = Mockito.mock(ICasing.class);
        when(fallback.getTier()).thenReturn(1);
        when(fallback.getItemStack()).thenReturn(new ItemStack(Items.IRON_INGOT, 1));

        ICasingGroup group = Mockito.mock(ICasingGroup.class);
        when(group.getCasings()).thenReturn(Arrays.asList(empty, primary, fallback));
        StructureChannelRegistry.registerIndicatorsFromGroup(group, channel);

        assertEquals(Items.GOLD_INGOT, StructureChannelRegistry.getIndicator(channel, 1).getItem());
    }
}
