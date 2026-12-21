package gregtech.integration.chisel.recipes;

import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import com.google.common.base.CaseFormat;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BiConsumer;

final class ChiselRecipeHelper {

    private ChiselRecipeHelper() {}

    @NotNull
    static String bookshelfGroupName(@NotNull String woodName) {
        return "bookshelf" + woodName.toUpperCase(Locale.ROOT);
    }

    @NotNull
    static String dyeColorGroupSuffix(@NotNull EnumDyeColor dyeColor) {
        if ("silver".equals(dyeColor.toString())) {
            return "LightGray";
        }
        return CaseFormat.LOWER_UNDERSCORE.to(CaseFormat.UPPER_CAMEL, dyeColor.getName());
    }

    @NotNull
    static String lampGroupName(@NotNull EnumDyeColor dyeColor, boolean borderless) {
        return (borderless ? "lampBorderless" : "lamp") + dyeColorGroupSuffix(dyeColor);
    }

    @NotNull
    static String itemKey(@NotNull ItemStack stack) {
        ResourceLocation registryName = stack.getItem().getRegistryName();
        String id = registryName != null ? registryName.toString() : stack.getItem().getClass().getName();
        return id + "@" + stack.getMetadata();
    }

    @NotNull
    static List<ItemStack> deduplicateStacks(@NotNull List<ItemStack> stacks) {
        List<ItemStack> unique = new ArrayList<>();
        Set<String> seenKeys = new HashSet<>();
        for (ItemStack stack : stacks) {
            if (stack == null || stack.isEmpty()) continue;
            if (seenKeys.add(itemKey(stack))) {
                unique.add(stack);
            }
        }
        return unique;
    }

    static void forEachUniqueAutoChiselPair(@NotNull List<ItemStack> rawStacks,
                                            @NotNull Set<String> registeredRecipes,
                                            @NotNull BiConsumer<ItemStack, ItemStack> consumer) {
        List<ItemStack> stacks = deduplicateStacks(rawStacks);
        for (ItemStack target : stacks) {
            String targetKey = itemKey(target);
            for (ItemStack input : stacks) {
                if (input.isItemEqual(target)) continue;
                String key = itemKey(input) + ">" + targetKey;
                if (registeredRecipes.add(key)) {
                    consumer.accept(input, target);
                }
            }
        }
    }
}
