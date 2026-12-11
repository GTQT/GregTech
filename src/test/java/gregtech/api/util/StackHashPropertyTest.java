package gregtech.api.util;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StackHashPropertyTest {

    @Property
    void itemEqualityRespectsOnlyEnabledKeys(@ForAll @IntRange(min = 1, max = 64) int count,
                                            @ForAll int bits, @ForAll int value) {
        Bootstrap.register();
        ItemStack a = new ItemStack(Items.IRON_INGOT, count);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("n", value);
        a.setTagCompound(tag);
        ItemStack b = a.copy();
        b.setCount(count + 1);
        b.getTagCompound().setInteger("n", ~value);
        ItemStackHashStrategy strategy = ItemStackHashStrategy.builder().compareItem(true)
                .compareCount((bits & 1) != 0).compareTag((bits & 2) != 0).compareMetadata((bits & 4) != 0)
                .compareDamage((bits & 8) != 0).build();
        assertEquals((bits & 3) == 0, strategy.equals(a, b));
        assertEquals(strategy.equals(a, b), strategy.equals(b, a));
        assertEquals(strategy.hashCode(a), strategy.hashCode(a.copy()));
        if (strategy.equals(a, b)) assertEquals(strategy.hashCode(a), strategy.hashCode(b));
        assertTrue(strategy.equals(null, ItemStack.EMPTY));
        assertFalse(strategy.equals(a, ItemStack.EMPTY));
        assertFalse(strategy.equals(ItemStack.EMPTY, a));
    }

    @Property
    void fluidEqualityIsSymmetricAndConsistentWithHashing(@ForAll @IntRange(min = 1) int amount,
                                                         @ForAll int bits, @ForAll int value) {
        Bootstrap.register();
        FluidStack a = new FluidStack(FluidRegistry.WATER, amount, new NBTTagCompound());
        a.tag.setInteger("n", value);
        FluidStack b = new FluidStack(FluidRegistry.LAVA, amount - 1, a.tag.copy());
        b.tag.setInteger("n", ~value);
        FluidStackHashStrategy strategy = FluidStackHashStrategy.builder().compareFluid((bits & 1) != 0)
                .compareAmount((bits & 2) != 0).compareNBT((bits & 4) != 0).build();
        assertEquals((bits & 7) == 0, strategy.equals(a, b));
        assertEquals(strategy.equals(a, b), strategy.equals(b, a));
        assertEquals(strategy.hashCode(a), strategy.hashCode(a.copy()));
        if (strategy.equals(a, b)) assertEquals(strategy.hashCode(a), strategy.hashCode(b));
        assertTrue(strategy.equals(null, null));
        assertFalse(strategy.equals(a, null));
        assertFalse(strategy.equals(null, a));
    }

    @Test
    void allItemKeysParticipateInTheSameOrderIncludingDamageAndMetadata() {
        Bootstrap.register();
        ItemStack stack = new ItemStack(Items.DYE, 7, 11);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("color", 29);
        stack.setTagCompound(tag);
        ItemStackHashStrategy all = ItemStackHashStrategy.builder().compareItem(true).compareCount(true)
                .compareDamage(true).compareTag(true).compareMetadata(true).build();
        assertEquals(Objects.hash(stack.getItem(), 7, 11, tag, 11), all.hashCode(stack));
        assertEquals(0, all.hashCode(null));
        assertEquals(0, all.hashCode(ItemStack.EMPTY));
        assertFalse(all.equals(stack, new ItemStack(Items.COAL, 7, 11)));
        ItemStack other = stack.copy();
        other.setItemDamage(10);
        assertFalse(all.equals(stack, other));
        assertFalse(ItemStackHashStrategy.builder().compareMetadata(true).build().equals(stack, other));
        other = stack.copy();
        other.setTagCompound(null);
        assertNotNull(ItemStackHashStrategy.comparingItemDamageCount());
        assertTrue(ItemStackHashStrategy.comparingItemDamageCount().equals(stack, other));
        assertFalse(ItemStackHashStrategy.comparingAll().equals(stack, other));
        assertEquals(1, ItemStackHashStrategy.builder().build().hashCode(stack));
    }

    @Test
    void fluidHashUsesRegistryNameAndOnlyTheRequestedAmountAndTag() {
        Bootstrap.register();
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("grade", 11);
        FluidStack water = new FluidStack(FluidRegistry.WATER, 600, tag);
        FluidStack lava = new FluidStack(FluidRegistry.LAVA, 600, tag.copy());
        FluidStackHashStrategy all = FluidStackHashStrategy.comparingAll();
        FluidStackHashStrategy byType = FluidStackHashStrategy.comparingAllButAmount();
        assertFalse(all.equals(water, lava));
        assertFalse(byType.equals(lava, water));
        assertEquals(0, all.hashCode(null));
        assertEquals(Objects.hash(water.getFluid().getName(), 600, tag), all.hashCode(water));
        assertEquals(Objects.hash(water.getFluid().getName(), tag), byType.hashCode(water));
        assertEquals(1, FluidStackHashStrategy.builder().build().hashCode(water));
        assertEquals(Objects.hash(600), FluidStackHashStrategy.builder().compareAmount(true).build().hashCode(water));
        FluidStack changed = water.copy();
        changed.tag = null;
        assertFalse(byType.equals(water, changed));
        assertFalse(all.equals(water, changed));
    }
}
