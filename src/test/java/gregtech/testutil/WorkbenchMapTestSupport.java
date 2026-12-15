package gregtech.testutil;

import gregtech.common.metatileentities.workbench.CraftingRecipeLogic;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.profiler.Profiler;
import net.minecraft.stats.StatBase;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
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
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import com.mojang.authlib.GameProfile;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

public final class WorkbenchMapTestSupport {

    private WorkbenchMapTestSupport() {}

    public static final class MapWorldEnv {

        public final AtomicInteger statCalls = new AtomicInteger();
        public final AtomicInteger idCounter;
        public final Map<String, WorldSavedData> savedData = new HashMap<>();
        public final EntityPlayer player;

        public MapWorldEnv() {
            this(0);
        }

        public MapWorldEnv(int initialMaxMapId) {
            this.idCounter = new AtomicInteger(initialMaxMapId);
            for (int id = 0; id <= initialMaxMapId; id++) {
                String name = "map_" + id;
                MapData data = new MapData(name);
                data.scale = 0;
                savedData.put(name, data);
            }
            WorldInfo info = new WorldInfo(new WorldSettings(0L, GameType.SURVIVAL, false, false, WorldType.FLAT), "t");
            WorldProvider provider = new WorldProvider() {
                @Override public DimensionType getDimensionType() { return DimensionType.OVERWORLD; }
                @Override public BlockPos getSpawnPoint() { return BlockPos.ORIGIN; }
            };
            World world = new World(null, info, provider, new Profiler(), false) {
                @Override protected IChunkProvider createChunkProvider() { return null; }
                @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return false; }
                @Override public int getUniqueDataId(@NotNull String key) { return idCounter.incrementAndGet(); }
                @Override public @Nullable WorldSavedData loadData(@NotNull Class<? extends WorldSavedData> c,
                                                                   @NotNull String id) {
                    return savedData.get(id);
                }
                @Override public void setData(@NotNull String id, @NotNull WorldSavedData data) {
                    savedData.put(id, data);
                }
            };
            this.player = new EntityPlayer(world, new GameProfile(UUID.randomUUID(), "maptester")) {
                @Override public boolean isSpectator() { return false; }
                @Override public boolean isCreative() { return false; }
                @Override public void addStat(@NotNull StatBase stat, int amount) { statCalls.incrementAndGet(); }
            };
        }
    }

    public static void withCraftingPlayer(EntityPlayer player, Runnable action) {
        EntityPlayer prev = ForgeHooks.getCraftingPlayer();
        ForgeHooks.setCraftingPlayer(player);
        try {
            action.run();
        } finally {
            ForgeHooks.setCraftingPlayer(prev);
        }
    }

    public static CraftingRecipeLogic mapRecipeLogic(World world, IItemHandlerModifiable inv, IRecipe delegate) {
        ItemStackHandler grid = new ItemStackHandler(9);
        for (int i = 0; i < 9; i++) {
            grid.setStackInSlot(i, i == 4 ? new ItemStack(Items.FILLED_MAP, 1, 0) : new ItemStack(Items.PAPER));
        }
        IRecipe nonShaped = new IRecipe() {
            @Override public IRecipe setRegistryName(ResourceLocation name) { return this; }
            @Override public ResourceLocation getRegistryName() { return null; }
            @Override public Class<IRecipe> getRegistryType() { return IRecipe.class; }
            @Override public boolean matches(@NotNull InventoryCrafting c, @NotNull World w) {
                return delegate.matches(c, w);
            }
            @Override public @NotNull ItemStack getCraftingResult(@NotNull InventoryCrafting c) {
                return delegate.getCraftingResult(c);
            }
            @Override public boolean canFit(int w, int h) { return delegate.canFit(w, h); }
            @Override public @NotNull ItemStack getRecipeOutput() { return delegate.getRecipeOutput(); }
            @Override public @NotNull NonNullList<Ingredient> getIngredients() { return delegate.getIngredients(); }
            @Override public boolean isDynamic() { return true; }
        };
        return new CraftingRecipeLogic(world, inv, grid) {
            @Override public IRecipe getCachedRecipe() { return nonShaped; }
            @Override public boolean isRecipeValid() { return nonShaped.matches(getCraftingMatrix(), world); }
        };
    }
}
