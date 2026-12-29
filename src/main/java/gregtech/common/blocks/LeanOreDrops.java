package gregtech.common.blocks;

import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.ore.OrePrefix;

import net.minecraft.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * GT5U's small-ore drop table, kept in the same order and with the same weights.
 */
enum LeanOreDrops {

    gemExquisite(OrePrefix.gemExquisite, OrePrefix.gem, 1),
    gemFlawless(OrePrefix.gemFlawless, OrePrefix.gem, 2),
    gem(OrePrefix.gem, null, 12),
    gemFlawed(OrePrefix.gemFlawed, OrePrefix.crushed, 5),
    crushed(OrePrefix.crushed, null, 10),
    gemChipped(OrePrefix.gemChipped, OrePrefix.dustImpure, 5),
    dustImpure(OrePrefix.dustImpure, null, 10);

    private final OrePrefix primary;
    private final @Nullable OrePrefix fallback;
    private final int weight;

    LeanOreDrops(OrePrefix primary, @Nullable OrePrefix fallback, int weight) {
        this.primary = primary;
        this.fallback = fallback;
        this.weight = weight;
    }

    static List<ItemStack> getDropList(Material material) {
        List<ItemStack> drops = new ArrayList<>();
        for (LeanOreDrops drop : values()) {
            ItemStack stack = OreDictUnifier.get(drop.primary, material);
            if (stack.isEmpty() && drop.fallback != null) {
                stack = OreDictUnifier.get(drop.fallback, material);
            }
            if (stack.isEmpty()) continue;

            for (int i = 0; i < drop.weight; i++) {
                drops.add(stack.copy());
            }
        }
        return drops;
    }
}
