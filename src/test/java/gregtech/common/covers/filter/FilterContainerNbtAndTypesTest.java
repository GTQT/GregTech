package gregtech.common.covers.filter;

import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.util.IDirtyNotifiable;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class FilterContainerNbtAndTypesTest {

    private static StandardMetaItem metaItem;

    @BeforeAll
    static void init() {
        metaItem = new StandardMetaItem();
        metaItem.setRegistryName(new ResourceLocation("gt_issue12_filter_test", "typed_meta"));
        metaItem.addItem(1, "typed_item_filter").addComponents(IFilter.factory(SimpleItemFilter::new));
        metaItem.addItem(2, "typed_fluid_filter").addComponents(IFilter.factory(SimpleFluidFilter::new));
        ForgeRegistries.ITEMS.register(metaItem);
    }

    @Test
    void itemAndFluidContainersValidateMatchingFilterTypeOnly() {
        IDirtyNotifiable noop = () -> {};
        ItemFilterContainer itemContainer = new ItemFilterContainer(noop);
        FluidFilterContainer fluidContainer = new FluidFilterContainer(noop);
        ItemStack itemFilter = new ItemStack(metaItem, 1, 1);
        ItemStack fluidFilter = new ItemStack(metaItem, 1, 2);
        ItemStack invalid = new ItemStack(Items.PAPER);

        assertTrue(itemContainer.isItemValid(itemFilter));
        assertFalse(itemContainer.isItemValid(fluidFilter));
        assertFalse(itemContainer.isItemValid(invalid));
        assertTrue(fluidContainer.isItemValid(fluidFilter));
        assertFalse(fluidContainer.isItemValid(itemFilter));
        assertFalse(fluidContainer.isItemValid(invalid));
        assertNotNull(itemContainer.getFilterKey());
        assertNotNull(fluidContainer.getFilterKey());
    }

    @Test
    void serializeAndDeserializeRestoreFilterAndTransferSize() {
        IDirtyNotifiable noop = () -> {};
        ItemFilterContainer source = new ItemFilterContainer(noop);
        source.setMaxTransferSize(64);
        source.setFilterStack(new ItemStack(metaItem, 1, 1));
        source.setBlacklistFilter(true);
        source.setTransferSize(19);
        NBTTagCompound tag = source.serializeNBT();

        ItemFilterContainer target = new ItemFilterContainer(noop);
        target.setMaxTransferSize(64);
        target.deserializeNBT(tag);

        assertTrue(target.hasFilter());
        assertTrue(target.getFilter() instanceof SimpleItemFilter);
        assertEquals(19, target.getTransferSize());
        assertTrue(target.getFilterStack().isItemEqual(new ItemStack(metaItem, 1, 1)));
        assertTrue(target.isBlacklistFilter());
    }

    @Test
    void handleLegacyNbtHandlesBothWithAndWithoutInventoryTag() {
        IDirtyNotifiable noop = () -> {};
        ItemFilterContainer empty = new ItemFilterContainer(noop);
        NBTTagCompound bareLegacy = new NBTTagCompound();
        bareLegacy.setBoolean("IsBlacklist", true);
        empty.handleLegacyNBT(bareLegacy);
        assertFalse(empty.hasFilter());

        ItemFilterContainer preset = new ItemFilterContainer(noop);
        preset.setFilterStack(new ItemStack(metaItem, 1, 1));
        preset.handleLegacyNBT(bareLegacy);
        assertTrue(preset.isBlacklistFilter());

        ItemFilterContainer full = new ItemFilterContainer(noop);
        ItemFilterContainer src = new ItemFilterContainer(noop);
        src.setFilterStack(new ItemStack(metaItem, 1, 1));
        full.handleLegacyNBT(src.serializeNBT());
        assertTrue(full.hasFilter());
    }

    @Test
    void initialSyncDataRoundTripsFilterStackAndRates() {
        IDirtyNotifiable noop = () -> {};
        ItemFilterContainer source = new ItemFilterContainer(noop);
        source.setMaxTransferSize(48);
        source.setFilterStack(new ItemStack(metaItem, 1, 1));
        source.setBlacklistFilter(true);
        source.setTransferSize(23);

        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            source.writeInitialSyncData(buf);
            ItemFilterContainer target = new ItemFilterContainer(noop);
            target.readInitialSyncData(buf);

            assertTrue(target.hasFilter());
            assertEquals(48, target.getMaxTransferSize());
            assertEquals(23, target.getTransferSize());
            assertTrue(target.isBlacklistFilter());
        } finally {
            buf.release();
        }
    }
}
