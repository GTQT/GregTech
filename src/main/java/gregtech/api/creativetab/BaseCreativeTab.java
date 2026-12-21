package gregtech.api.creativetab;

import gregtech.api.util.GTLog;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;

import org.jetbrains.annotations.NotNull;

import java.util.function.Supplier;

public class BaseCreativeTab extends CreativeTabs {

    private final boolean hasSearchBar;
    private final Supplier<ItemStack> iconSupplier;

    public BaseCreativeTab(String tabName, Supplier<ItemStack> iconSupplier, boolean hasSearchBar) {
        super(tabName);
        this.iconSupplier = iconSupplier;
        this.hasSearchBar = hasSearchBar;

        String background = BaseCreativeTabHelper.resolveBackgroundImageName(hasSearchBar);
        if (background != null) {
            setBackgroundImageName(background);
        }
    }

    @NotNull
    @Override
    public ItemStack createIcon() {
        return BaseCreativeTabHelper.resolveIcon(
                iconSupplier,
                ItemStack::isEmpty,
                () -> new ItemStack(Blocks.STONE),
                GTLog.logger::error,
                getTabLabel());
    }

    @Override
    public boolean hasSearchBar() {
        return hasSearchBar;
    }
}
