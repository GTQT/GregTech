package gregtech.tools.enchants;

import gregtech.api.items.toolitem.ToolClasses;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnumEnchantmentType;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Enchantments;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolEnchantmentsTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void enderDamageMatchesLevelsAndEnchantabilityBounds() {
        EnchantmentEnderDamage ench = EnchantmentEnderDamage.INSTANCE;
        assertEquals(EnumEnchantmentType.WEAPON, ench.type);
        assertEquals(5, ench.getMaxLevel());
        assertEquals(5, ench.getMinEnchantability(1));
        assertEquals(37, ench.getMinEnchantability(5));
        assertEquals(25, ench.getMaxEnchantability(1));
        assertEquals(57, ench.getMaxEnchantability(5));
        assertEquals("gregtech:disjunction", ench.getRegistryName().toString());
        assertEquals("enchantment.disjunction", ench.getName());
    }

    @Test
    void hardHammerMatchesLevelsCompatibilityAndToolClassRules() {
        EnchantmentHardHammer ench = EnchantmentHardHammer.INSTANCE;
        assertEquals(EnumEnchantmentType.DIGGER, ench.type);
        assertEquals(1, ench.getMaxLevel());
        assertEquals(20, ench.getMinEnchantability(1));
        assertEquals(60, ench.getMaxEnchantability(1));
        assertEquals("gregtech:hard_hammer", ench.getRegistryName().toString());
        assertEquals("enchantment.hard_hammer", ench.getName());
        assertFalse(ench.canApplyTogether(Enchantments.SILK_TOUCH));
        assertFalse(ench.canApplyTogether(Enchantments.FORTUNE));
        assertTrue(ench.canApplyTogether(Enchantments.EFFICIENCY));

        ItemStack pickOnly = new ItemStack(new ToolClassItem(Collections.singleton(ToolClasses.PICKAXE)));
        ItemStack pickAndHammer = new ItemStack(
                new ToolClassItem(new HashSet<>(Arrays.asList(ToolClasses.PICKAXE, ToolClasses.HARD_HAMMER))));
        ItemStack shovelOnly = new ItemStack(new ToolClassItem(Collections.singleton(ToolClasses.SHOVEL)));
        assertTrue(ench.canApplyAtEnchantingTable(pickOnly));
        assertFalse(ench.canApplyAtEnchantingTable(pickAndHammer));
        assertFalse(ench.canApplyAtEnchantingTable(shovelOnly));
    }

    @Test
    void hardHammerRejectsSelfAndNonTableEnchantableItems() {
        EnchantmentHardHammer ench = EnchantmentHardHammer.INSTANCE;
        assertFalse(ench.canApplyTogether(ench));
        ItemStack rejected = new ItemStack(new ToolClassItem(Collections.singleton(ToolClasses.PICKAXE), false));
        assertFalse(ench.canApplyAtEnchantingTable(rejected));
        assertTrue(ench.canApplyTogether(Enchantments.UNBREAKING));
        assertFalse(ench.canApplyAtEnchantingTable(ItemStack.EMPTY));
        assertEquals(1, ench.getMaxLevel());
        assertEquals(20, ench.getMinEnchantability(1));
        assertEquals(60, ench.getMaxEnchantability(1));
    }

    private static final class ToolClassItem extends Item {

        private final Set<String> classes;
        private final boolean tableEnchantable;

        private ToolClassItem(Set<String> classes) {
            this(classes, true);
        }

        private ToolClassItem(Set<String> classes, boolean tableEnchantable) {
            this.classes = classes;
            this.tableEnchantable = tableEnchantable;
        }

        @NotNull
        @Override
        public Set<String> getToolClasses(@NotNull ItemStack stack) {
            return classes;
        }

        @Override
        public boolean canApplyAtEnchantingTable(@NotNull ItemStack stack,
                                                 @NotNull Enchantment enchantment) {
            return tableEnchantable;
        }
    }
}
