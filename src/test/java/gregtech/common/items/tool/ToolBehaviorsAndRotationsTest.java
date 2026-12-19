package gregtech.common.items.tool;

import gregtech.api.items.toolitem.ToolHelper;
import gregtech.api.modules.IModuleManager;
import gregtech.api.util.world.DummySaveHandler;
import gregtech.common.items.tool.rotation.CustomBlockRotations;
import gregtech.common.items.tool.rotation.ICustomRotationBehavior;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.HeadlessServerWorld;
import gregtech.testutil.PlungerTestFixtures;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.DimensionType;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.WorldInfo;

import com.mojang.authlib.GameProfile;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolBehaviorsAndRotationsTest {

    private static IModuleManager prevModule;
    private static boolean activeRotation;
    private static ICustomRotationBehavior testRotation;

    @BeforeAll
    static void setUp() {
        prevModule = RecipeUnitTestFixtures.initHeadless();
        PlungerTestFixtures.ensureToolHelperRemapper();
        testRotation = new ICustomRotationBehavior() {
            @Override
            public boolean doesApply(@NotNull IBlockState state, @NotNull World world, @NotNull BlockPos pos) {
                return activeRotation && state.getBlock() == Blocks.GOLD_BLOCK;
            }

            @Override
            public boolean customRotate(IBlockState state, World world, BlockPos pos, RayTraceResult hitResult) {
                return false;
            }
        };
        CustomBlockRotations.registerCustomRotation(testRotation);
    }

    @AfterEach
    void resetFlags() {
        activeRotation = false;
    }

    @AfterAll
    static void tearDown() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModule);
    }

    @Test
    void customBlockRotationsMatchesRegisteredBehaviorOnlyWhenActive() {
        World world = new HeadlessServerWorld();
        assertNull(CustomBlockRotations.getCustomRotation(Blocks.GOLD_BLOCK.getDefaultState(), world, BlockPos.ORIGIN));
        activeRotation = true;
        assertSame(testRotation,
                CustomBlockRotations.getCustomRotation(Blocks.GOLD_BLOCK.getDefaultState(), world, BlockPos.ORIGIN));
        assertNull(CustomBlockRotations.getCustomRotation(Blocks.STONE.getDefaultState(), world, BlockPos.ORIGIN));
    }

    @Test
    void torchPlaceBehaviorHandlesOutOfBoundsAndNegativeCacheSlotsSafely() {
        EntityPlayer player = FluidSyncTestFixtures.newPlayer(false);
        Collections.fill(player.inventory.mainInventory, ItemStack.EMPTY);
        ItemStack tool = new ItemStack(Items.IRON_PICKAXE);
        player.setHeldItem(EnumHand.MAIN_HAND, tool);
        NBTTagCompound beh = ToolHelper.getBehaviorsTag(tool);
        TorchPlaceBehavior.INSTANCE.addBehaviorNBT(tool, beh);
        assertTrue(beh.getBoolean(ToolHelper.TORCH_PLACING_KEY));

        beh.setInteger(ToolHelper.TORCH_PLACING_CACHE_SLOT_KEY, 999);
        assertEquals(EnumActionResult.PASS, TorchPlaceBehavior.INSTANCE.onItemUse(
                player, player.world, BlockPos.ORIGIN, EnumHand.MAIN_HAND, EnumFacing.UP, 0.5F, 0.5F, 0.5F));

        beh.setInteger(ToolHelper.TORCH_PLACING_CACHE_SLOT_KEY, Integer.MIN_VALUE);
        assertEquals(EnumActionResult.PASS, TorchPlaceBehavior.INSTANCE.onItemUse(
                player, player.world, BlockPos.ORIGIN, EnumHand.MAIN_HAND, EnumFacing.UP, 0.5F, 0.5F, 0.5F));
    }

    @Test
    void harvestCropsBehaviorReturnsPassOnNonCropBlockWithoutClassCast() {
        WorldInfo info = new WorldInfo(
                new WorldSettings(0L, GameType.SURVIVAL, false, false, WorldType.FLAT), "t");
        WorldProvider provider = new WorldProvider() {
            @NotNull @Override public DimensionType getDimensionType() { return DimensionType.OVERWORLD; }
            @NotNull @Override public BlockPos getSpawnPoint() { return BlockPos.ORIGIN; }
        };
        World world = new World(new DummySaveHandler(), info, provider, new Profiler(), false) {
            @Override protected IChunkProvider createChunkProvider() { return null; }
            @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return false; }
            @NotNull @Override public IBlockState getBlockState(@NotNull BlockPos pos) {
                return Blocks.STONE.getDefaultState();
            }
        };
        EntityPlayer player = new EntityPlayer(world, new GameProfile(new UUID(0L, 1L), "t")) {
            @Override public boolean isSpectator() { return false; }
            @Override public boolean isCreative() { return false; }
        };
        player.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.IRON_HOE));
        assertEquals(EnumActionResult.PASS, HarvestCropsBehavior.INSTANCE.onItemUse(
                player, world, BlockPos.ORIGIN, EnumHand.MAIN_HAND, EnumFacing.UP, 0.5F, 0.5F, 0.5F));
    }

    @Test
    void entityShearBehaviorReturnsFalseForNonShearableEntity() {
        EntityPlayer player = FluidSyncTestFixtures.newPlayer(false);
        EntityLivingBase target = FluidSyncTestFixtures.newPlayer(false);
        assertFalse(EntityShearBehavior.INSTANCE.onEntityInteract(
                new ItemStack(Items.SHEARS), player, target, EnumHand.MAIN_HAND));
    }
}
