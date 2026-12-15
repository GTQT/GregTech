package gregtech.common.metatileentities.workbench;

import gregtech.api.items.itemhandlers.GTItemStackHandler;
import gregtech.common.metatileentities.workbench.CraftingRecipeLogic.ShiftTransferSlot;
import gregtech.testutil.WorkbenchMapTestSupport.MapWorldEnv;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.RecipesMapExtending;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;

import static gregtech.testutil.WorkbenchMapTestSupport.mapRecipeLogic;
import static gregtech.testutil.WorkbenchMapTestSupport.withCraftingPlayer;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchMapDirectHandlerTest {

    @BeforeAll static void bootstrap() { Bootstrap.register(); }

    @Test
    void protectedGetStackLimitOverrideRejectsBeforeAllocatingMapId() {
        MapWorldEnv env = new MapWorldEnv();
        ItemStackHandler source = new ItemStackHandler(2);
        source.setStackInSlot(0, new ItemStack(Items.PAPER, 8));
        source.setStackInSlot(1, new ItemStack(Items.FILLED_MAP, 1, 0));
        GTItemStackHandler dest = new GTItemStackHandler(null, 1) {
            @Override
            protected int getStackLimit(int slot, @NotNull ItemStack stack) {
                return stack.getMetadata() == 1 ? 0 : super.getStackLimit(slot, stack);
            }
        };
        CraftingRecipeLogic logic = mapRecipeLogic(env.player.world, source, new RecipesMapExtending());

        withCraftingPlayer(env.player, () -> {
            assertTrue(logic.performShiftCraftStep(ShiftTransferSlot.fromHandler(dest), dest, null).isEmpty());
            assertEquals(8, source.getStackInSlot(0).getCount());
            assertEquals(1, source.getStackInSlot(1).getCount());
            assertTrue(dest.getStackInSlot(0).isEmpty());
            assertEquals(0, env.idCounter.get());
            assertEquals(0, env.statCalls.get());
            assertNull(env.savedData.get("map_1"));
        });
    }

    @Test
    void allowSameItemInsertDisabledBeforeFinalCommitRejectsWithoutAllocatingMapId() {
        MapWorldEnv env = new MapWorldEnv();
        GTItemStackHandler dest = new GTItemStackHandler(null, 2);
        dest.setStackInSlot(1, new ItemStack(Items.FILLED_MAP, 1, 1));
        AtomicBoolean toggled = new AtomicBoolean(false);
        ItemStackHandler source = new ItemStackHandler(2) {
            @Override
            public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
                ItemStack extracted = super.extractItem(slot, amount, simulate);
                if (!simulate && !extracted.isEmpty() && toggled.compareAndSet(false, true)) {
                    dest.setAllowSameItemInsert(false);
                }
                return extracted;
            }
        };
        source.setStackInSlot(0, new ItemStack(Items.PAPER, 8));
        source.setStackInSlot(1, new ItemStack(Items.FILLED_MAP, 1, 0));
        CraftingRecipeLogic logic = mapRecipeLogic(env.player.world, source, new RecipesMapExtending());

        withCraftingPlayer(env.player, () -> {
            assertTrue(logic.performShiftCraftStep(ShiftTransferSlot.fromHandler(dest), dest, null).isEmpty());
            assertTrue(toggled.get());
            assertEquals(8, source.getStackInSlot(0).getCount());
            assertEquals(1, source.getStackInSlot(1).getCount());
            assertTrue(dest.getStackInSlot(0).isEmpty());
            assertEquals(0, env.idCounter.get());
            assertEquals(0, env.statCalls.get());
            assertNull(env.savedData.get("map_1"));
        });
    }
}
