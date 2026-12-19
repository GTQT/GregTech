package gregtech.common.items.behaviors.spray;

import gregtech.api.color.ColorMode;
import gregtech.api.pipenet.block.BlockPipe;
import gregtech.api.pipenet.block.IPipeType;
import gregtech.api.pipenet.tile.IPipeTile;
import gregtech.api.pipenet.tile.PipeCoverableImplementation;
import gregtech.api.unification.material.Material;
import gregtech.common.items.behaviors.ItemBehaviorMath;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.StructureGuardTestSupport;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SprayBehaviorsTest {

    enum DummyPipeType implements IPipeType<Object> {
        DEFAULT;
        @Override public String getName() { return "default"; }
        @Override public float getThickness() { return 0.5F; }
        @Override public Object modifyProperties(Object base) { return base; }
        @Override public boolean isPaintable() { return true; }
    }

    private static final class StubPipe extends TileEntity implements IPipeTile<DummyPipeType, Object> {
        final Map<EnumFacing, TileEntity> neighbors = new EnumMap<>(EnumFacing.class);
        int connections;
        int color = -1;
        StubPipe(BlockPos pos) { setPos(pos); }
        void link(EnumFacing side, StubPipe other) {
            neighbors.put(side, other);
            connections |= (1 << side.getIndex());
        }
        @Override public World getPipeWorld() { return getWorld(); }
        @Override public BlockPos getPipePos() { return getPos(); }
        @Override public BlockPipe<DummyPipeType, Object, ?> getPipeBlock() { return null; }
        @Override public void transferDataFrom(IPipeTile<DummyPipeType, Object> src) {}
        @Override public int getPaintingColor() { return color; }
        @Override public void setPaintingColor(int c) { this.color = c; }
        @Override public boolean isPainted() { return color != -1; }
        @Override public int getDefaultPaintingColor() { return 0xFFFFFF; }
        @Override public int getConnections() { return connections; }
        @Override public int getNumConnections() { return Integer.bitCount(connections); }
        @Override public boolean isConnected(EnumFacing s) { return (connections & (1 << s.getIndex())) != 0; }
        @Override public void setConnection(EnumFacing s, boolean c, boolean from) {}
        @Override public int getBlockedConnections() { return 0; }
        @Override public boolean isFaceBlocked(EnumFacing s) { return false; }
        @Override public void setFaceBlocked(EnumFacing s, boolean b) {}
        @Override public int getVisualConnections() { return connections; }
        @Override public DummyPipeType getPipeType() { return DummyPipeType.DEFAULT; }
        @Override public Object getNodeData() { return null; }
        @Override public PipeCoverableImplementation getCoverableImplementation() { return null; }
        @Override public @Nullable Material getFrameMaterial() { return null; }
        @Override public boolean supportsTicking() { return false; }
        @Override public IPipeTile<DummyPipeType, Object> setSupportsTicking() { return this; }
        @Override public boolean canPlaceCoverOnSide(EnumFacing s) { return false; }
        @Override public <T> T getCapability(Capability<T> cap, EnumFacing s) { return null; }
        @Override public <T> T getCapabilityInternal(Capability<T> cap, EnumFacing s) { return null; }
        @Override public void notifyBlockUpdate() {}
        @Override public void writeCoverCustomData(int id, Consumer<PacketBuffer> w) {}
        @Override public void markAsDirty() {}
        @Override public boolean isValidTile() { return true; }
        @Override public void scheduleChunkForRenderUpdate() {}
        @Override public void onNeighborChanged(@NotNull EnumFacing f) {}
        @Override public @Nullable TileEntity getNeighbor(@NotNull EnumFacing f) { return neighbors.get(f); }
    }

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void abstractSpray_traversePipesPaintsWithinMaxLengthAndAvoidsCycles() {
        AtomicInteger sprays = new AtomicInteger();
        AbstractSprayBehavior behavior = new AbstractSprayBehavior() {
            @Override public @Nullable EnumDyeColor getColor(@NotNull ItemStack s) { return EnumDyeColor.RED; }
            @Override public @NotNull ColorMode getColorMode(@NotNull ItemStack s) { return ColorMode.PREFER_DYE; }
            @Override public int getMaximumSprayLength(@NotNull ItemStack s) { return 2; }
            @Override public void onSpray(@NotNull EntityPlayer p, @NotNull ItemStack s) { sprays.incrementAndGet(); }
        };
        StubPipe a = new StubPipe(new BlockPos(0, 0, 0));
        StubPipe b = new StubPipe(new BlockPos(1, 0, 0));
        StubPipe c = new StubPipe(new BlockPos(2, 0, 0));
        a.link(EnumFacing.EAST, b);
        b.link(EnumFacing.WEST, a);
        b.link(EnumFacing.EAST, c);

        behavior.traversePipes(a, FluidSyncTestFixtures.newPlayer(false), new ItemStack(Items.STICK),
                EnumDyeColor.RED.colorValue);
        assertEquals(2, sprays.get());
        assertEquals(EnumDyeColor.RED.colorValue, a.getPaintingColor());
        assertEquals(EnumDyeColor.RED.colorValue, b.getPaintingColor());
        assertEquals(-1, c.getPaintingColor());
        assertEquals(EnumDyeColor.RED.ordinal(), behavior.getColorOrdinal(new ItemStack(Items.STICK)));
        assertEquals(0, ItemBehaviorMath.resolvePreferredSprayMode(true, true, true));
        assertEquals(1, ItemBehaviorMath.resolvePreferredSprayMode(false, true, true));
    }

    @Test
    void creativeSpray_readsWithoutAllocatingNbtAndSwitchesColorModes() {
        CreativeSprayBehavior creative = new CreativeSprayBehavior();
        ItemStack stack = new ItemStack(Items.STICK);
        assertNull(creative.getColor(stack));
        assertEquals(-1, creative.getColorInt(stack));
        assertFalse(creative.usesRGB(stack));
        assertEquals(ColorMode.DYE, creative.getColorMode(stack));
        assertNull(stack.getTagCompound());

        creative.setColor(stack, EnumDyeColor.BLUE);
        assertEquals(EnumDyeColor.BLUE, creative.getColor(stack));
        creative.setColorOrdinal(stack, 99);
        assertNull(creative.getColor(stack));
        creative.useRGB(stack, true);
        creative.setColor(stack, 0x112233);
        assertEquals(ColorMode.ARGB, creative.getColorMode(stack));
        assertEquals(0x112233, creative.getItemStackColor(stack, 1));
        assertEquals(0xFFFFFF, creative.getItemStackColor(stack, 0));
    }

    @Test
    void durabilitySpray_exhaustsCleanlyAndGuardsZeroMaxUses() {
        ItemStack empty = new ItemStack(Items.GLASS_BOTTLE, 1, 3);
        DurabilitySprayBehavior can = new DurabilitySprayBehavior(empty, 2, EnumDyeColor.GREEN);
        ItemStack stack = new ItemStack(Items.PAPER);
        assertTrue(can.canSpray(stack));
        assertEquals(0.0D, can.getDurabilityForDisplay(stack), 1.0E-9);
        assertFalse(can.damageCan(stack));
        assertEquals(0.5D, can.getDurabilityForDisplay(stack), 1.0E-9);
        assertTrue(can.damageCan(stack));
        assertFalse(can.canSpray(stack));
        assertTrue(can.damageCan(stack));

        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        EntityPlayer creative = StructureGuardTestSupport.createPlayer(world, false, true, true);
        DurabilitySprayBehavior zeroMax = new DurabilitySprayBehavior(0, null);
        ItemStack zeroStack = new ItemStack(Items.PAPER);
        zeroMax.onSpray(creative, zeroStack);
        assertEquals(0.0D, zeroMax.getDurabilityForDisplay(zeroStack), 1.0E-9);
        assertEquals(ColorMode.DYE, zeroMax.getColorMode(zeroStack));
    }

    @Test
    void durabilitySpray_exposesColorUsesReplacementAndDisplayMetadata() {
        ItemStack empty = new ItemStack(Items.GLASS_BOTTLE, 1, 3);
        DurabilitySprayBehavior can = new DurabilitySprayBehavior(empty, 4, EnumDyeColor.CYAN);
        ItemStack active = new ItemStack(Items.PAPER);

        assertEquals(EnumDyeColor.CYAN, can.getColor(active));
        assertEquals(4, can.getUsesLeft(active));
        assertEquals(0, can.getUsesLeft(empty.copy()));
        assertNotNull(can.getDurabilityColorsForDisplay(active));
        assertFalse(can.doDamagedStateColors(active));

        DurabilitySprayBehavior solvent = new DurabilitySprayBehavior(2, null);
        assertNull(solvent.getColor(active));
        assertNotNull(solvent.getDurabilityColorsForDisplay(active));
    }
}
