package gregtech.common.metatileentities.workbench;

import gregtech.api.transfer.item.OverlayItemHandlerStorage;
import gregtech.api.transfer.item.TransactionalItemStorage;
import gregtech.api.transfer.transaction.TransactionContext;
import gregtech.common.metatileentities.workbench.CraftingRecipeLogic.ShiftTransferSlot;
import gregtech.common.mui.widget.workbench.CraftingOutputSlot;
import gregtech.testutil.WorkbenchMapTestSupport.MapWorldEnv;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.RecipesMapExtending;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.storage.MapData;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;

import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.concurrent.atomic.AtomicBoolean;

import static gregtech.testutil.WorkbenchMapTestSupport.mapRecipeLogic;
import static gregtech.testutil.WorkbenchMapTestSupport.withCraftingPlayer;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchMapExtendLateFailTest {

    @BeforeAll static void bootstrap() { Bootstrap.register(); }

    @Test
    void lateDestinationContentionRollsBackWithoutAllocatingMapId() {
        MapWorldEnv env = new MapWorldEnv();
        ItemStackHandler dest = new ItemStackHandler(1);
        AtomicBoolean raceTriggered = new AtomicBoolean(false);
        ItemStackHandler source = new ItemStackHandler(2) {
            @Override public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
                ItemStack extracted = super.extractItem(slot, amount, simulate);
                if (!simulate && !extracted.isEmpty() && raceTriggered.compareAndSet(false, true)) {
                    dest.setStackInSlot(0, new ItemStack(Blocks.COBBLESTONE));
                }
                return extracted;
            }
        };
        source.setStackInSlot(0, new ItemStack(Items.PAPER, 8));
        source.setStackInSlot(1, new ItemStack(Items.FILLED_MAP, 1, 0));
        CraftingRecipeLogic logic = mapRecipeLogic(env.player.world, source, new RecipesMapExtending());

        withCraftingPlayer(env.player, () -> {
            assertTrue(logic.performShiftCraftStep(ShiftTransferSlot.fromHandler(dest), dest, null).isEmpty());
            assertTrue(raceTriggered.get());
            assertEquals(8, source.getStackInSlot(0).getCount());
            assertEquals(1, source.getStackInSlot(1).getCount());
            assertEquals(0, source.getStackInSlot(1).getMetadata());
            assertSame(Blocks.COBBLESTONE, Block.getBlockFromItem(dest.getStackInSlot(0).getItem()));
            assertEquals(0, env.statCalls.get() + env.idCounter.get());
            assertNull(env.savedData.get("map_1"));
        });
    }

    @Test
    void mapPlacementOccursBeforeOuterCloseCallbackSoLaterWriterCannotBeOverwritten() {
        MapWorldEnv env = new MapWorldEnv();
        ItemStackHandler dest = new ItemStackHandler(1);
        AtomicBoolean callbackRan = new AtomicBoolean(false);
        AtomicBoolean callbackSawOccupied = new AtomicBoolean(false);
        final ItemStack[] callbackRemainder = { ItemStack.EMPTY };
        class CallbackSource extends ItemStackHandler implements TransactionalItemStorage.Provider {
            CallbackSource() { super(2); }
            @Override public @NotNull TransactionalItemStorage transactionalStorage() {
                return new OverlayItemHandlerStorage(this) {
                    @Override protected void onOuterClose(TransactionContext.Result result) {
                        super.onOuterClose(result);
                        if (result.wasCommitted() && callbackRan.compareAndSet(false, true)) {
                            callbackSawOccupied.set(!dest.getStackInSlot(0).isEmpty());
                            callbackRemainder[0] = dest.insertItem(0, new ItemStack(Blocks.COBBLESTONE), false);
                        }
                    }
                };
            }
        }
        CallbackSource source = new CallbackSource();
        source.setStackInSlot(0, new ItemStack(Items.PAPER, 8));
        source.setStackInSlot(1, new ItemStack(Items.FILLED_MAP, 1, 0));
        CraftingRecipeLogic logic = mapRecipeLogic(env.player.world, source, new RecipesMapExtending());

        withCraftingPlayer(env.player, () -> {
            ItemStack crafted = logic.performShiftCraftStep(ShiftTransferSlot.fromHandler(dest), dest, null);
            assertEquals(1, crafted.getMetadata());
            assertTrue(callbackSawOccupied.get(), "Extended map must already occupy dest before outerCloseCallback");
            assertEquals(1, callbackRemainder[0].getCount(), "Cobblestone must be rejected instead of overwritten");
            assertSame(Items.FILLED_MAP, dest.getStackInSlot(0).getItem());
            assertEquals(1, dest.getStackInSlot(0).getMetadata());
        });
    }

    @Test
    void customShiftTransferSlotPredicateRejectsBeforeAllocatingMapId() {
        MapWorldEnv env = new MapWorldEnv(1);
        ItemStackHandler source = new ItemStackHandler(2);
        source.setStackInSlot(0, new ItemStack(Items.PAPER, 8));
        source.setStackInSlot(1, new ItemStack(Items.FILLED_MAP, 1, 0));
        ItemStackHandler dest = new ItemStackHandler(1);
        ShiftTransferSlot customSlot = new ShiftTransferSlot(dest, 0, 64,
                stack -> stack.getMetadata() <= 1, stack -> dest.setStackInSlot(0, stack));
        var filteredModular = CraftingOutputSlot.buildShiftTransferSlots(
                Collections.singletonList(new ModularSlot(dest, 0).filter(stack -> stack.getMetadata() <= 1)), null);
        CraftingRecipeLogic logic = mapRecipeLogic(env.player.world, source, new RecipesMapExtending());

        withCraftingPlayer(env.player, () -> {
            assertTrue(logic.performShiftCraftStep(Collections.singletonList(customSlot), dest, null).isEmpty());
            assertTrue(logic.performShiftCraftStep(filteredModular, dest, null).isEmpty());
            assertEquals(8, source.getStackInSlot(0).getCount());
            assertEquals(1, source.getStackInSlot(1).getCount());
            assertTrue(dest.getStackInSlot(0).isEmpty());
            assertEquals(1, env.idCounter.get(), "idcounts must remain at 1 without allocating map_2");
            assertNull(env.savedData.get("map_2"));
            assertEquals(0, env.statCalls.get());
        });
    }

    @Test
    void uncontestedShiftCraftExtendsMapIntoPlayerInventory() {
        MapWorldEnv env = new MapWorldEnv();
        ItemStackHandler source = new ItemStackHandler(2);
        source.setStackInSlot(0, new ItemStack(Items.PAPER, 8));
        source.setStackInSlot(1, new ItemStack(Items.FILLED_MAP, 1, 0));
        PlayerMainInvWrapper playerInv = new PlayerMainInvWrapper(env.player.inventory);
        CraftingRecipeLogic logic = mapRecipeLogic(env.player.world, source, new RecipesMapExtending());

        withCraftingPlayer(env.player, () -> {
            ItemStack crafted = logic.performShiftCraftStep(ShiftTransferSlot.fromHandler(playerInv), playerInv, null);
            assertEquals(1, crafted.getMetadata());
            assertEquals(1, env.statCalls.get());
            assertEquals(1, env.idCounter.get());
            ItemStack slot0 = env.player.inventory.getStackInSlot(0);
            assertEquals(1, slot0.getMetadata());
            assertFalse(slot0.hasTagCompound() && slot0.getTagCompound().hasKey("map_scale_direction"));
            assertEquals(1, ((MapData) env.savedData.get("map_1")).scale);
            assertNull(env.savedData.get("map_2"));
        });
    }

    @Test
    void trackingPositionMapAndNonDirectTargetRejectWithoutAllocatingMapId() {
        MapWorldEnv env = new MapWorldEnv();
        ItemStackHandler source = new ItemStackHandler(2);
        source.setStackInSlot(0, new ItemStack(Items.PAPER, 8));
        source.setStackInSlot(1, new ItemStack(Items.FILLED_MAP, 1, 0));
        ItemStackHandler filteredLike = new ItemStackHandler(1) {
            @Override public boolean isItemValid(int slot, @NotNull ItemStack stack) {
                return stack.getItem() == Items.FILLED_MAP && stack.getMetadata() == 0;
            }
        };
        IRecipe trackingRecipe = new RecipesMapExtending() {
            @Override public @NotNull ItemStack getCraftingResult(@NotNull InventoryCrafting inv) {
                ItemStack out = new ItemStack(Items.FILLED_MAP, 1, 0);
                NBTTagCompound tag = new NBTTagCompound();
                tag.setBoolean("map_tracking_position", true);
                out.setTagCompound(tag);
                return out;
            }
        };
        CraftingRecipeLogic logic = mapRecipeLogic(env.player.world, source, trackingRecipe);

        withCraftingPlayer(env.player, () -> {
            assertTrue(logic.performShiftCraftStep(
                    ShiftTransferSlot.fromHandler(filteredLike), filteredLike, null).isEmpty());
            assertEquals(8, source.getStackInSlot(0).getCount());
            assertEquals(1, source.getStackInSlot(1).getCount());
            assertTrue(filteredLike.getStackInSlot(0).isEmpty());
            assertEquals(0, env.statCalls.get() + env.idCounter.get());
            assertNull(env.savedData.get("map_1"));
        });
    }
}
