package gregtech.testutil;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.AbilityInstances;
import gregtech.api.metatileentity.multiblock.IMultiblockAbilityPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.pattern.StructureDependency;
import gregtech.api.pattern.StructureEvaluationContext;
import gregtech.api.pattern.StructureIncrementalSupport;
import gregtech.api.pattern.casing.DeclarativePatternBuilder;
import gregtech.api.pattern.element.Elements;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.util.BlockInfo;
import gregtech.api.util.world.DummySaveHandler;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.WorldInfo;

import com.mojang.authlib.GameProfile;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class StructureGuardTestSupport {

    private StructureGuardTestSupport() {}
    public static TestWorld createWorld() { return new TestWorld(); }
    public static TestPlayer createPlayer(World world, boolean spectator, boolean creative, boolean allowEdit) { return new TestPlayer(world, spectator, creative, allowEdit); }
    public static TestController placeTwoBlockController(TestWorld world, BlockPos pos) { return place(world, pos, new TestController(null)); }
    public static TestController placeUpgradeableController(TestWorld world, BlockPos pos) { return place(world, pos, new TestController(new TestAbilityPart())); }
    private static TestController place(TestWorld world, BlockPos pos, TestController controller) { world.placeMte(pos, controller); return controller; }

    public static final class TestWorld extends World {

        private final Map<BlockPos, IBlockState> states = new HashMap<>();
        private final Map<BlockPos, TileEntity> tiles = new HashMap<>();
        private final Set<BlockPos> protectedPositions = new HashSet<>();
        public final List<ItemStack> spawnedDrops = new ArrayList<>();
        public int setBlockCalls;

        private TestWorld() {
            super(new DummySaveHandler(),
                    new WorldInfo(new WorldSettings(0L, GameType.SURVIVAL, false, false, WorldType.DEFAULT), "guard"),
                    new WorldProviderSurface(), new Profiler(), false);
        }

        public void protect(BlockPos pos) { protectedPositions.add(pos.toImmutable()); }
        public void unprotect(BlockPos pos) { protectedPositions.remove(pos.toImmutable()); }
        public void putBlock(BlockPos pos, IBlockState state) { states.put(pos.toImmutable(), state); }

        public QueuedUnloadTestWorld.TestHolder placeMte(BlockPos pos, MetaTileEntity mte) {
            BlockPos imm = pos.toImmutable();
            QueuedUnloadTestWorld.TestHolder holder = new QueuedUnloadTestWorld.TestHolder();
            holder.setWorld(this);
            holder.setPos(imm);
            holder.replace(mte);
            mte.setFrontFacing(EnumFacing.NORTH);
            tiles.put(imm, holder);
            states.put(imm, Blocks.IRON_BLOCK.getDefaultState());
            return holder;
        }

        @Override protected IChunkProvider createChunkProvider() { return null; }
        @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return true; }
        @Override public boolean isBlockLoaded(BlockPos pos, boolean allowEmpty) { return true; }
        @Override public boolean isBlockModifiable(EntityPlayer player, BlockPos pos) { return !protectedPositions.contains(pos.toImmutable()); }
        @Override public IBlockState getBlockState(BlockPos pos) { return states.getOrDefault(pos.toImmutable(), Blocks.AIR.getDefaultState()); }
        @Override public TileEntity getTileEntity(BlockPos pos) { return tiles.get(pos.toImmutable()); }
        @Override public void notifyBlockUpdate(BlockPos pos, IBlockState oldState, IBlockState newState, int flags) {}
        @Override public void markChunkDirty(BlockPos pos, TileEntity unusedTileEntity) {}
        @Override public BlockPos getSpawnPoint() { return BlockPos.ORIGIN; }

        @Override
        public boolean setBlockState(BlockPos pos, IBlockState newState, int flags) {
            BlockPos imm = pos.toImmutable();
            setBlockCalls++;
            if (newState.getBlock() == Blocks.AIR) { states.remove(imm); tiles.remove(imm); return true; }
            states.put(imm, newState);
            if (newState.getBlock() == Blocks.CHEST) {
                UpgradeHolder holder = new UpgradeHolder();
                holder.setWorld(this);
                holder.setPos(imm);
                tiles.put(imm, holder);
            }
            return true;
        }

        @Override
        public boolean spawnEntity(Entity entity) {
            if (entity instanceof EntityItem item) spawnedDrops.add(item.getItem().copy());
            return true;
        }
    }

    private static final class UpgradeHolder extends MetaTileEntityHolder {
        @Override
        public MetaTileEntity setMetaTileEntity(@NotNull MetaTileEntity sample, @Nullable NBTTagCompound tag, @Nullable NBTTagCompound itemData) {
            MetaTileEntity copy = sample.createMetaTileEntity(this);
            setRawMetaTileEntity(copy);
            return copy;
        }
    }

    public static final class TestPlayer extends EntityPlayer {
        private final boolean spectator, creative;
        public ITextComponent lastActionBar;
        private TestPlayer(World world, boolean spectator, boolean creative, boolean allowEdit) {
            super(world, new GameProfile(UUID.randomUUID(), "guard_tester"));
            this.spectator = spectator;
            this.creative = creative;
            this.capabilities.allowEdit = allowEdit;
            this.capabilities.isCreativeMode = creative;
        }
        @Override public boolean isSpectator() { return spectator; }
        @Override public boolean isCreative() { return creative; }
        @Override public void sendStatusMessage(ITextComponent text, boolean bar) { if (bar) lastActionBar = text; }
    }

    public static final class TestAbilityPart extends MetaTileEntity implements IMultiblockAbilityPart<Object> {
        public TestAbilityPart() { super(new ResourceLocation("gregtech", "guard_test_ability")); }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity holder) { return new TestAbilityPart(); }
        @Override public ItemStack getStackForm(int amount) { return new ItemStack(Blocks.CHEST, amount); }
        @Override public boolean isAttachedToMultiBlock() { return false; }
        @Override public void addToMultiBlock(MultiblockControllerBase controllerBase) {}
        @Override public void removeFromMultiBlock(MultiblockControllerBase controllerBase) {}
        @Override public void registerAbilities(@NotNull AbilityInstances abilityInstances) {}
        @SuppressWarnings("unchecked") @Override public MultiblockAbility<Object> getAbility() {
            return (MultiblockAbility<Object>) (MultiblockAbility<?>) MultiblockAbility.IMPORT_ITEMS;
        }
    }

    public static final class TestController extends MultiblockControllerBase {
        @Nullable private final TestAbilityPart upgradeAbility;
        private TestController(@Nullable TestAbilityPart upgradeAbility) {
            super(new ResourceLocation("gregtech", "guard_test_controller"));
            this.upgradeAbility = upgradeAbility;
        }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity holder) { return new TestController(upgradeAbility); }
        @Override public ItemStack getStackForm(int amount) { return new ItemStack(Blocks.IRON_BLOCK, amount); }
        @Override protected void updateFormedValid() {}
        @Override
        protected StructureDefinition<?> createStructureDefinition() {
            if (upgradeAbility == null) {
                return DeclarativePatternBuilder.start().aisle("S", "C").self('S', TestController.class)
                        .where('C', Elements.block(Blocks.STONE.getDefaultState())).buildStructureDefinition();
            }
            QueuedUnloadTestWorld.TestHolder sampleHolder = new QueuedUnloadTestWorld.TestHolder();
            sampleHolder.replace(upgradeAbility);
            BlockInfo hatchInfo = new BlockInfo(Blocks.CHEST.getDefaultState(), sampleHolder);
            BlockInfo stoneInfo = new BlockInfo(Blocks.STONE.getDefaultState());
            StructureElementPreview preview = StructureElementPreview.builder()
                    .limited(StructureElementPreview.CandidateGroup.builder(() -> new BlockInfo[] { hatchInfo }).global(1, 1).build())
                    .common(() -> new BlockInfo[] { stoneInfo }).build();
            IStructureElement<Object> upgradeableCasing = new IStructureElement<>() {
                @Override public boolean check(@NotNull StructureEvaluationContext<Object> context) {
                    return context.getBlockState().getBlock() == Blocks.STONE || context.getBlockState().getBlock() == Blocks.CHEST;
                }
                @Override public @NotNull StructureIncrementalSupport getIncrementalSupport() { return StructureIncrementalSupport.MATCH_ONLY; }
                @Override public @NotNull Set<StructureDependency> getDependencies() { return Collections.emptySet(); }
                @Override public boolean hasExplicitIncrementalContract() { return true; }
                @Override public @NotNull BlockInfo[] getCandidates() { return new BlockInfo[] { stoneInfo, hatchInfo }; }
                @Override public @NotNull StructureElementPreview getPreview() { return preview; }
            };
            return DeclarativePatternBuilder.start().aisle("S", "C").self('S', TestController.class)
                    .where('C', upgradeableCasing).globalAbilityLimit(MultiblockAbility.IMPORT_ITEMS, 1, 1).buildStructureDefinition();
        }
    }
}
