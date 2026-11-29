package gregtech.common.items.behaviors;

import gregtech.api.items.metaitem.stats.IItemBehaviour;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.ore.OrePrefix;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

public class ScrapBoxBehavior implements IItemBehaviour {

    static final double PROBABILITY_SCALE = 100.0;

    static final class WeightedEntry<T> {

        final T value;
        final double weight;

        WeightedEntry(T value, double weight) {
            this.value = value;
            this.weight = weight;
        }
    }

    private static final class PrizeTable {

        final List<WeightedEntry<ItemStack>> entries;
        final int nonEmptyCount;

        private PrizeTable(List<WeightedEntry<ItemStack>> entries, int nonEmptyCount) {
            this.entries = entries;
            this.nonEmptyCount = nonEmptyCount;
        }

        private static PrizeTable build() {
            List<WeightedEntry<ItemStack>> table = buildPrizeTable();
            int count = 0;
            for (WeightedEntry<ItemStack> entry : table) {
                if (!entry.value.isEmpty()) {
                    count++;
                }
            }
            return new PrizeTable(Collections.unmodifiableList(table), count);
        }
    }

    private static final class PrizeTableHolder {

        private static final PrizeTable INSTANCE = PrizeTable.build();
    }

    private final Random random = new Random();

    private static PrizeTable getPrizeTable() {
        return PrizeTableHolder.INSTANCE;
    }

    private static List<WeightedEntry<ItemStack>> buildPrizeTable() {
        List<WeightedEntry<ItemStack>> table = new ArrayList<>(44);
        addPrize(table, new ItemStack(Items.BLAZE_ROD), 0.08);
        addPrize(table, new ItemStack(Items.NETHERBRICK), 3.87);
        addPrize(table, new ItemStack(Items.COOKED_PORKCHOP), 1.74);
        addPrize(table, new ItemStack(Items.GOLDEN_HELMET), 0.02);
        addPrize(table, new ItemStack(Items.WOODEN_SHOVEL), 1.93);
        addPrize(table, new ItemStack(Items.CAKE), 0.97);
        addPrize(table, new ItemStack(Items.LEATHER), 1.93);
        addPrize(table, new ItemStack(Items.APPLE), 2.90);
        addPrize(table, new ItemStack(Blocks.IRON_ORE), 0.97);
        addPrize(table, new ItemStack(Items.SIGN), 1.93);
        addPrize(table, new ItemStack(Items.WOODEN_SWORD), 1.93);
        addPrize(table, new ItemStack(Items.COOKED_BEEF), 1.74);
        addPrize(table, new ItemStack(Items.DIAMOND), 0.19);
        addPrize(table, new ItemStack(Items.BONE), 1.93);
        addPrize(table, new ItemStack(Items.ENDER_PEARL), 0.15);
        addPrize(table, new ItemStack(Items.REDSTONE), 1.74);
        addPrize(table, new ItemStack(Items.MINECART), 0.02);
        addPrize(table, new ItemStack(Blocks.DIRT), 9.67);
        addPrize(table, new ItemStack(Items.BREAD), 2.90);
        addPrize(table, new ItemStack(Items.STICK), 7.74);
        addPrize(table, new ItemStack(Items.WOODEN_PICKAXE), 1.93);
        addPrize(table, new ItemStack(Items.ROTTEN_FLESH), 3.87);
        addPrize(table, new ItemStack(Blocks.GRASS), 5.80);
        addPrize(table, new ItemStack(Items.COOKED_CHICKEN), 1.74);
        addPrize(table, new ItemStack(Blocks.GOLD_ORE), 0.97);
        addPrize(table, new ItemStack(Items.GLOWSTONE_DUST), 1.55);
        addPrize(table, new ItemStack(Items.EMERALD), 0.10);
        addPrize(table, new ItemStack(Blocks.PUMPKIN), 1.74);
        addPrize(table, new ItemStack(Blocks.GRAVEL), 5.80);
        addPrize(table, new ItemStack(Items.WOODEN_HOE), 9.69);
        addPrize(table, new ItemStack(Items.SLIME_BALL), 1.16);
        addPrize(table, new ItemStack(Items.FEATHER), 1.93);
        addPrize(table, new ItemStack(Items.EGG), 1.55);
        addPrize(table, new ItemStack(Blocks.SOUL_SAND), 1.93);

        addPrize(table, OreDictUnifier.get(OrePrefix.dust, Materials.Tin), 1.55);
        addPrize(table, OreDictUnifier.get(OrePrefix.dust, Materials.Iron), 1.35);
        addPrize(table, OreDictUnifier.get(OrePrefix.dust, Materials.Gold), 1.35);
        addPrize(table, OreDictUnifier.get(OrePrefix.dust, Materials.Copper), 1.55);

        addPrize(table, OreDictUnifier.get(OrePrefix.ore, Materials.Iron), 1.35);
        addPrize(table, OreDictUnifier.get(OrePrefix.ore, Materials.Gold), 1.35);
        addPrize(table, OreDictUnifier.get(OrePrefix.ore, Materials.Silver), 1.35);
        addPrize(table, OreDictUnifier.get(OrePrefix.ore, Materials.Copper), 1.35);

        addPrize(table, OreDictUnifier.get(OrePrefix.ingot, Materials.Rubber), 1.55);

        addPrize(table, ItemStack.EMPTY, 0.04);
        return table;
    }

    private static void addPrize(List<WeightedEntry<ItemStack>> table, ItemStack stack, double probability) {
        table.add(new WeightedEntry<>(stack, probability));
    }

    static <T> T selectWeighted(List<WeightedEntry<T>> entries, double roll, T fallback) {
        double cumulativeProbability = 0.0;
        for (WeightedEntry<T> entry : entries) {
            cumulativeProbability += entry.weight;
            if (roll <= cumulativeProbability) {
                return entry.value;
            }
        }
        return fallback;
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);

        if (!world.isRemote) {
            if (!player.capabilities.isCreativeMode) {
                stack.shrink(1);
            }

            ItemStack prize = getRandomPrize().copy();

            if (!prize.isEmpty()) {
                player.dropItem(prize, false);

            } else {
                // 未中奖提示
                player.sendMessage(new net.minecraft.util.text.TextComponentString(
                        "很遗憾，这次没有中奖！"));
            }
        }

        return ActionResult.newResult(net.minecraft.util.EnumActionResult.SUCCESS, stack);
    }

    private ItemStack getRandomPrize() {
        return selectWeighted(getPrizeTable().entries, random.nextDouble() * PROBABILITY_SCALE, ItemStack.EMPTY);
    }

    @Override
    public void addInformation(ItemStack itemStack, List<String> lines) {
        lines.add("右键打开获得随机物品");
        lines.add("可能是珍贵的资源，也可能是普通的材料");
        lines.add("总共有 " + getPrizeTable().nonEmptyCount + " 种可能的奖品");
    }
}
