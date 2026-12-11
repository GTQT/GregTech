package gregtech.mixins.minecraft;

import gregtech.api.items.toolitem.IGTTool;
import gregtech.api.items.toolitem.IGTToolDefinition;
import gregtech.api.items.toolitem.ItemGTToolbelt;
import gregtech.api.items.toolitem.ToolHelper;
import gregtech.api.unification.material.Material;

import net.minecraft.init.Bootstrap;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.SoundEvent;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeRepairItemRulesTest {

    private static final Material MAT_A = Mockito.mock(Material.class);
    private static final Material MAT_B = Mockito.mock(Material.class);

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void acceptsOnlyDamagedNonUnbreakableMatchingToolItems() {
        StubTool wrench = new StubTool(false);
        StubTool otherWrench = new StubTool(false);
        ItemStack damagedA = stack(wrench, 10, "a", "wrench", false);
        ItemStack damagedB = stack(wrench, 20, "a", "wrench", false);
        ItemStack undamaged = stack(wrench, 0, "a", "wrench", false);
        ItemStack unbreakable = stack(wrench, 10, "a", "wrench", true);
        ItemStack differentItem = stack(otherWrench, 10, "a", "wrench", false);

        assertTrue(IGTTool.canRepairGTTools(damagedA, damagedB));
        assertTrue(IGTTool.canRepairGTTools(
                stack(wrench, 10, "a", "", false), stack(wrench, 20, "a", "", false)));
        assertFalse(IGTTool.canRepairGTTools(undamaged, undamaged));
        assertFalse(IGTTool.canRepairGTTools(damagedA, unbreakable));
        assertFalse(IGTTool.canRepairGTTools(damagedA, differentItem));
    }

    @Test
    void rejectsElectricMismatchedMaterialDisjointClassAndToolbelt() {
        StubTool wrench = new StubTool(false);
        StubTool electricWrench = new StubTool(true);
        ItemGTToolbelt belt = new ItemGTToolbelt("gregtech", "test_belt", () -> ItemStack.EMPTY);

        ItemStack damaged = stack(wrench, 10, "a", "wrench", false);
        ItemStack otherMat = stack(wrench, 10, "b", "wrench", false);
        ItemStack otherClass = stack(wrench, 10, "a", "hammer", false);
        ItemStack electricA = stack(electricWrench, 10, "a", "wrench", false);
        ItemStack electricB = stack(electricWrench, 20, "a", "wrench", false);

        assertFalse(IGTTool.canRepairGTTools(damaged, otherMat));
        assertFalse(IGTTool.canRepairGTTools(damaged, otherClass));
        assertFalse(IGTTool.canRepairGTTools(electricA, electricB));
        assertFalse(IGTTool.canRepairGTTools(
                new ItemStack(belt, 1, 5), new ItemStack(belt, 1, 6)));
    }

    private static ItemStack stack(Item item, int dmg, String matKey, String toolClass, boolean unbreakable) {
        ItemStack stack = new ItemStack(item, 1, dmg);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("mat", matKey);
        tag.setString("cls", toolClass);
        if (unbreakable) {
            tag.setBoolean(ToolHelper.UNBREAKABLE_KEY, true);
        }
        stack.setTagCompound(tag);
        return stack;
    }

    private static final class StubTool extends Item implements IGTTool {

        private final boolean electric;
        private final IGTToolDefinition stats = Mockito.mock(IGTToolDefinition.class);

        private StubTool(boolean electric) {
            this.electric = electric;
            setMaxDamage(100);
        }

        @Override public String getDomain() { return "gregtech"; }
        @Override public String getToolId() { return "stub_tool"; }
        @Override public boolean isElectric() { return electric; }
        @Override public int getElectricTier() { return electric ? 1 : -1; }
        @Override public IGTToolDefinition getToolStats() { return stats; }
        @Override @Nullable public SoundEvent getSound() { return null; }
        @Override public boolean playSoundOnBlockDestroy() { return false; }
        @Override @Nullable public String getOreDictName() { return null; }
        @Override @NotNull public List<String> getSecondaryOreDicts() { return Collections.emptyList(); }
        @Override @Nullable public Supplier<ItemStack> getMarkerItem() { return null; }

        @Override
        public Material getToolMaterial(ItemStack stack) {
            NBTTagCompound tag = stack.getTagCompound();
            return tag != null && "b".equals(tag.getString("mat")) ? MAT_B : MAT_A;
        }

        @Override
        public Set<String> getToolClasses(ItemStack stack) {
            NBTTagCompound tag = stack.getTagCompound();
            String cls = tag == null ? "" : tag.getString("cls");
            return cls.isEmpty() ? Collections.emptySet() : Collections.singleton(cls);
        }
    }
}
