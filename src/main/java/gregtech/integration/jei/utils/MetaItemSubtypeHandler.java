package gregtech.integration.jei.utils;

import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.items.metaitem.MetaItem.MetaValueItem;

import net.minecraft.item.ItemStack;

import mezz.jei.api.ISubtypeRegistry.ISubtypeInterpreter;
import org.jetbrains.annotations.NotNull;

public class MetaItemSubtypeHandler implements ISubtypeInterpreter {

    @NotNull
    @Override
    public String apply(ItemStack itemStack) {
        if (itemStack == null || itemStack.isEmpty() || !(itemStack.getItem() instanceof MetaItem<?> metaItem)) {
            return ISubtypeInterpreter.NONE;
        }
        MetaValueItem metaValueItem = metaItem.getItem(itemStack);
        String additionalData = "";
        if (metaValueItem != null && metaValueItem.getSubItemHandler() != null) {
            additionalData = metaValueItem.getSubItemHandler().getItemSubType(itemStack);
        }
        return DepositDisplayHelper.formatSubtypeKey(itemStack.getMetadata(), additionalData);
    }
}
