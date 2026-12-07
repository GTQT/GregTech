package gregtech.common.metatileentities.workbench;

import gregtech.api.items.toolitem.IGTTool;
import gregtech.api.items.toolitem.IGTToolDefinition;
import gregtech.api.items.toolitem.ToolHelper;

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
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CraftingToolDurabilityTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void toolAtExactMaxDamageRetainsFinalSingleDurabilityCraft() {
        IGTToolDefinition stats = Mockito.mock(IGTToolDefinition.class);
        Mockito.when(stats.getToolDamagePerCraft(Mockito.any(ItemStack.class))).thenReturn(1);
        Item toolItem = new StubGTToolItem(stats, 100);
        ItemStack toolStack = new ItemStack(toolItem, 1, 100);

        assertTrue(CraftingRecipeLogic.hasSufficientToolDurability(toolStack, 1));
        assertFalse(CraftingRecipeLogic.hasSufficientToolDurability(toolStack, 2));
    }

    @Test
    void toolInsufficientDurabilityIsRejectedAndUnbreakableAlwaysPasses() {
        IGTToolDefinition stats = Mockito.mock(IGTToolDefinition.class);
        Mockito.when(stats.getToolDamagePerCraft(Mockito.any(ItemStack.class))).thenReturn(4);
        Item toolItem = new StubGTToolItem(stats, 100);

        ItemStack lowDurability = new ItemStack(toolItem, 1, 98);
        assertFalse(CraftingRecipeLogic.hasSufficientToolDurability(lowDurability, 1));

        ItemStack unbreakable = new ItemStack(toolItem, 1, 100);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean(ToolHelper.UNBREAKABLE_KEY, true);
        unbreakable.setTagCompound(tag);
        assertTrue(CraftingRecipeLogic.hasSufficientToolDurability(unbreakable, 9));
    }

    private static final class StubGTToolItem extends Item implements IGTTool {

        private final IGTToolDefinition toolStats;

        private StubGTToolItem(IGTToolDefinition toolStats, int maxDamage) {
            this.toolStats = toolStats;
            setMaxDamage(maxDamage);
        }

        @Override
        public String getDomain() {
            return "gregtech";
        }

        @Override
        public String getToolId() {
            return "unit_test_tool";
        }

        @Override
        public boolean isElectric() {
            return false;
        }

        @Override
        public int getElectricTier() {
            return -1;
        }

        @Override
        public IGTToolDefinition getToolStats() {
            return toolStats;
        }

        @Override
        @Nullable
        public SoundEvent getSound() {
            return null;
        }

        @Override
        public boolean playSoundOnBlockDestroy() {
            return false;
        }

        @Override
        @Nullable
        public String getOreDictName() {
            return null;
        }

        @Override
        @NotNull
        public List<String> getSecondaryOreDicts() {
            return Collections.emptyList();
        }

        @Override
        @Nullable
        public Supplier<ItemStack> getMarkerItem() {
            return null;
        }
    }
}
