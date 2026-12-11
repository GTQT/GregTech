package gregtech.common.mui.widget.workbench;

import gregtech.common.metatileentities.workbench.CraftingRecipeLogic;
import gregtech.common.metatileentities.workbench.CraftingRecipeLogic.ShiftTransferSlot;
import gregtech.common.metatileentities.workbench.CraftingRecipeMemory;
import gregtech.common.metatileentities.workbench.IWorkbenchHolder;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.item.crafting.RecipesMapExtending;
import net.minecraft.profiler.Profiler;
import net.minecraft.stats.StatBase;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.DimensionType;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.MapData;
import net.minecraft.world.storage.WorldInfo;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.items.ItemStackHandler;

import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.mojang.authlib.GameProfile;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CraftingShiftOnCraftingTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    private static EntityPlayer mapTestPlayer(AtomicInteger statCalls, Map<String, WorldSavedData> savedData,
                                              AtomicInteger nextMapId) {
        WorldInfo info = new WorldInfo(new WorldSettings(0L, GameType.SURVIVAL, false, false, WorldType.FLAT), "t");
        WorldProvider provider = new WorldProvider() {
            @Override public DimensionType getDimensionType() { return DimensionType.OVERWORLD; }
            @Override public BlockPos getSpawnPoint() { return BlockPos.ORIGIN; }
        };
        World world = new World(null, info, provider, new Profiler(), false) {
            @Override protected IChunkProvider createChunkProvider() { return null; }
            @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return false; }
            @Override public int getUniqueDataId(@NotNull String key) { return nextMapId.getAndIncrement(); }
            @Override public @Nullable WorldSavedData loadData(@NotNull Class<? extends WorldSavedData> c,
                                                               @NotNull String dataId) {
                return savedData.get(dataId);
            }
            @Override public void setData(@NotNull String dataId, @NotNull WorldSavedData data) {
                savedData.put(dataId, data);
            }
        };
        return new EntityPlayer(world, new GameProfile(UUID.randomUUID(), "maptester")) {
            @Override public boolean isSpectator() { return false; }
            @Override public boolean isCreative() { return false; }
            @Override public void addStat(@NotNull StatBase stat, int amount) { statCalls.incrementAndGet(); }
        };
    }

    private static CraftingRecipeLogic mapExtendingLogic(World world, ItemStackHandler inv) {
        ItemStackHandler grid = new ItemStackHandler(9);
        for (int i = 0; i < 9; i++) {
            grid.setStackInSlot(i, i == 4 ? new ItemStack(Items.FILLED_MAP, 1, 0) : new ItemStack(Items.PAPER));
        }
        RecipesMapExtending mapExtending = new RecipesMapExtending();
        IRecipe nonShapedForwarder = new IRecipe() {
            @Override public IRecipe setRegistryName(net.minecraft.util.ResourceLocation name) { return this; }
            @Override public net.minecraft.util.ResourceLocation getRegistryName() { return null; }
            @Override public Class<IRecipe> getRegistryType() { return IRecipe.class; }
            @Override public boolean matches(@NotNull net.minecraft.inventory.InventoryCrafting c, @NotNull World w) {
                return mapExtending.matches(c, w);
            }
            @Override public @NotNull ItemStack getCraftingResult(@NotNull net.minecraft.inventory.InventoryCrafting c) {
                return mapExtending.getCraftingResult(c);
            }
            @Override public boolean canFit(int w, int h) { return mapExtending.canFit(w, h); }
            @Override public @NotNull ItemStack getRecipeOutput() { return mapExtending.getRecipeOutput(); }
            @Override public @NotNull net.minecraft.util.NonNullList<Ingredient> getIngredients() {
                return mapExtending.getIngredients();
            }
            @Override public boolean isDynamic() { return true; }
        };
        return new CraftingRecipeLogic(world, inv, grid) {
            @Override public IRecipe getCachedRecipe() { return nonShapedForwarder; }
            @Override public boolean isRecipeValid() { return nonShapedForwarder.matches(getCraftingMatrix(), world); }
        };
    }

    @Test
    void shiftCraftScalesMapBeforeInsertionAndHandleItemCraftDoesNotDoubleInvoke() {
        AtomicInteger statCalls = new AtomicInteger(), nextId = new AtomicInteger(1);
        Map<String, WorldSavedData> savedData = new HashMap<>();
        MapData initialMap = new MapData("map_0");
        initialMap.scale = 0;
        savedData.put("map_0", initialMap);
        EntityPlayer player = mapTestPlayer(statCalls, savedData, nextId);

        ItemStackHandler inv = new ItemStackHandler(2), dest = new ItemStackHandler(1);
        inv.setStackInSlot(0, new ItemStack(Items.PAPER, 8));
        inv.setStackInSlot(1, new ItemStack(Items.FILLED_MAP, 1, 0));
        CraftingRecipeLogic logic = mapExtendingLogic(player.world, inv);

        ForgeHooks.setCraftingPlayer(player);
        try {
            ItemStack crafted = logic.performShiftCraftStep(ShiftTransferSlot.fromHandler(dest), dest, null);
            assertEquals(1, statCalls.get());
            assertEquals(1, dest.getStackInSlot(0).getMetadata());
            assertFalse(dest.getStackInSlot(0).hasTagCompound() &&
                    dest.getStackInSlot(0).getTagCompound().hasKey("map_scale_direction"));
            assertEquals(1, ((MapData) savedData.get("map_1")).scale);

            IWorkbenchHolder holder = Mockito.mock(IWorkbenchHolder.class);
            Mockito.when(holder.getCraftingRecipeLogic()).thenReturn(logic);
            Mockito.when(holder.getRecipeMemory()).thenReturn(new CraftingRecipeMemory(1, new ItemStackHandler(9)));
            Mockito.when(holder.getCraftingGrid()).thenReturn(new ItemStackHandler(9));
            IntSyncValue amountCrafted = new IntSyncValue(() -> 0, v -> {});
            amountCrafted.init("amount", Mockito.mock(PanelSyncManager.class));
            new CraftingOutputSlot.CraftingSlotSH(amountCrafted, holder)
                    .handleItemCraft(crafted, player);
            assertEquals(1, statCalls.get());
        } finally {
            ForgeHooks.setCraftingPlayer(null);
        }
    }

    @Test
    void rejectedShiftCraftDoesNotInvokeOnCraftingOrScaleMap() {
        AtomicInteger statCalls = new AtomicInteger(), nextId = new AtomicInteger(1);
        Map<String, WorldSavedData> savedData = new HashMap<>();
        savedData.put("map_0", new MapData("map_0"));
        EntityPlayer player = mapTestPlayer(statCalls, savedData, nextId);

        ItemStackHandler inv = new ItemStackHandler(2), fullDest = new ItemStackHandler(1);
        inv.setStackInSlot(0, new ItemStack(Items.PAPER, 8));
        inv.setStackInSlot(1, new ItemStack(Items.FILLED_MAP, 1, 0));
        fullDest.setStackInSlot(0, new ItemStack(Items.COAL, 64));
        CraftingRecipeLogic logic = mapExtendingLogic(player.world, inv);

        ForgeHooks.setCraftingPlayer(player);
        try {
            assertTrue(logic.performShiftCraftStep(ShiftTransferSlot.fromHandler(fullDest), null, null).isEmpty());
            assertEquals(0, statCalls.get());
            assertEquals(1, nextId.get());
        } finally {
            ForgeHooks.setCraftingPlayer(null);
        }
    }
}
