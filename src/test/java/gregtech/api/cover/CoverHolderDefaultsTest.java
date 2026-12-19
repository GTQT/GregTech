package gregtech.api.cover;

import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;

import codechicken.lib.raytracer.IndexedCuboid6;
import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Cuboid6;
import codechicken.lib.vec.Matrix4;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;

@ExtendWith(HeadlessMteTestExtension.class)
class CoverHolderDefaultsTest {

    private static final CoverDefinition DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_holder_cover"),
            (d, v, s) -> new SimpleCover(d, v, s, ItemStack.EMPTY),
            ItemStack.EMPTY);

    @Test
    void dropAllCoversRemovesOnlyPresentSidesAndSpawnsDrops() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld(false);
        world.chunkAt(BlockPos.ORIGIN);
        StubHolder holder = new StubHolder(world, 0.0);
        SimpleCover north = new SimpleCover(DEF, holder, EnumFacing.NORTH, new ItemStack(Items.IRON_INGOT));
        SimpleCover down = new SimpleCover(DEF, holder, EnumFacing.DOWN, ItemStack.EMPTY);
        holder.addCover(EnumFacing.NORTH, north);
        holder.addCover(EnumFacing.DOWN, down);

        holder.dropAllCovers();

        assertTrue(north.removed);
        assertTrue(down.removed);
        assertEquals(1, world.loadedEntityList.size());
    }

    @Test
    void updateCoversTicksOnlyTickableCovers() {
        StubHolder holder = new StubHolder(new QueuedUnloadTestWorld(false), 0.0);
        TickingCover tickable = new TickingCover(DEF, holder, EnumFacing.UP);
        SimpleCover staticCover = new SimpleCover(DEF, holder, EnumFacing.SOUTH, ItemStack.EMPTY);
        holder.addCover(EnumFacing.UP, tickable);
        holder.addCover(EnumFacing.SOUTH, staticCover);

        holder.updateCovers();
        holder.updateCovers();

        assertEquals(2, tickable.ticks);
        assertFalse(staticCover.removed);
    }

    @Test
    void addCoverCollisionBoundingBoxAddsOnlyWhenPlateThicknessPositive() {
        StubHolder thin = new StubHolder(new QueuedUnloadTestWorld(false), 0.125);
        thin.addCover(EnumFacing.EAST, new SimpleCover(DEF, thin, EnumFacing.EAST, ItemStack.EMPTY));
        List<IndexedCuboid6> thinBoxes = new ArrayList<>();
        thin.addCoverCollisionBoundingBox(thinBoxes);

        assertEquals(1, thinBoxes.size());
        CoverRayTracer.CoverSideData data = (CoverRayTracer.CoverSideData) thinBoxes.get(0).data;
        assertEquals(EnumFacing.EAST, data.side);

        StubHolder full = new StubHolder(new QueuedUnloadTestWorld(false), 0.0);
        full.addCover(EnumFacing.EAST, new SimpleCover(DEF, full, EnumFacing.EAST, ItemStack.EMPTY));
        List<IndexedCuboid6> fullBoxes = new ArrayList<>();
        full.addCoverCollisionBoundingBox(fullBoxes);
        assertTrue(fullBoxes.isEmpty());
    }

    @Test
    @SuppressWarnings("unchecked")
    void hasCapabilityAndHasCoverDelegateToHolderMethods() {
        Capability<Object> presentCap = mock(Capability.class, CALLS_REAL_METHODS);
        Capability<Object> absentCap = mock(Capability.class, CALLS_REAL_METHODS);
        StubHolder holder = new StubHolder(new QueuedUnloadTestWorld(false), 0.0);
        holder.cap = presentCap;
        holder.addCover(EnumFacing.WEST, new SimpleCover(DEF, holder, EnumFacing.WEST, ItemStack.EMPTY));

        assertTrue(holder.hasCapability(presentCap, EnumFacing.UP));
        assertFalse(holder.hasCapability(absentCap, EnumFacing.UP));
        assertTrue(holder.hasCover(EnumFacing.WEST));
        assertFalse(holder.hasCover(EnumFacing.EAST));
    }

    private static class SimpleCover extends CoverBase {

        final ItemStack drop;
        boolean removed;

        SimpleCover(@NotNull CoverDefinition def, @NotNull CoverableView view, @NotNull EnumFacing side,
                    @NotNull ItemStack drop) {
            super(def, view, side);
            this.drop = drop;
        }

        @Override
        public boolean canAttach(@NotNull CoverableView coverable, @NotNull EnumFacing side) {
            return true;
        }

        @Override
        public @NotNull List<ItemStack> getDrops() {
            return drop.isEmpty() ? Collections.emptyList() : Collections.singletonList(drop.copy());
        }

        @Override
        public void onRemoval() {
            removed = true;
        }

        @Override
        public void renderCover(@NotNull CCRenderState renderState, @NotNull Matrix4 translation,
                                @NotNull IVertexOperation[] pipeline, @NotNull Cuboid6 plateBox,
                                @NotNull BlockRenderLayer layer) {}
    }

    private static final class TickingCover extends SimpleCover implements ITickable {

        int ticks;

        TickingCover(@NotNull CoverDefinition def, @NotNull CoverableView view, @NotNull EnumFacing side) {
            super(def, view, side, ItemStack.EMPTY);
        }

        @Override
        public void update() {
            ticks++;
        }
    }

    private static final class StubHolder implements CoverHolder {

        private final QueuedUnloadTestWorld world;
        private final double plateThickness;
        private final Map<EnumFacing, Cover> covers = new EnumMap<>(EnumFacing.class);
        Capability<?> cap;

        StubHolder(QueuedUnloadTestWorld world, double plateThickness) {
            this.world = world;
            this.plateThickness = plateThickness;
        }

        @Override public void addCover(@NotNull EnumFacing side, @NotNull Cover cover) { covers.put(side, cover); }
        @Override public boolean canPlaceCoverOnSide(@NotNull EnumFacing side) { return true; }
        @Override public boolean acceptsCovers() { return true; }
        @Override public void removeCover(@NotNull EnumFacing side) { covers.remove(side); }
        @Override public void writeCustomData(int d, @NotNull Consumer<@NotNull PacketBuffer> buf) {}
        @Override public double getCoverPlateThickness() { return plateThickness; }
        @Override public boolean shouldRenderCoverBackSides() { return false; }
        @Override public int getPaintingColorForRendering() { return 0xFFFFFF; }
        @Override public QueuedUnloadTestWorld getWorld() { return world; }
        @Override public BlockPos getPos() { return BlockPos.ORIGIN; }
        @Override public @Nullable TileEntity getNeighbor(@NotNull EnumFacing facing) { return null; }
        @Override public long getOffsetTimer() { return 0L; }
        @Override public boolean isValid() { return true; }
        @Override public void markDirty() {}
        @Override public void notifyBlockUpdate() {}
        @Override public void scheduleRenderUpdate() {}
        @Override public @Nullable Cover getCoverAtSide(@NotNull EnumFacing side) { return covers.get(side); }
        @Override public boolean hasAnyCover() { return !covers.isEmpty(); }
        @Override public int getInputRedstoneSignal(@NotNull EnumFacing side, boolean ignoreCover) { return 0; }
        @Override public void writeCoverData(@NotNull Cover c, int d, @NotNull Consumer<@NotNull PacketBuffer> buf) {}
        @Override public @NotNull ItemStack getStackForm() { return ItemStack.EMPTY; }
        @Override @SuppressWarnings("unchecked") public <T> @Nullable T getCapability(@NotNull Capability<T> c, @Nullable EnumFacing f) { return c == cap ? (T) this : null; }
    }
}
