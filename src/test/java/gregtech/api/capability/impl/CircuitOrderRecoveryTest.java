package gregtech.api.capability.impl;

import gregtech.api.capability.CircuitOrder;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.RecipeMapMultiblockController;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.util.world.DummyChunkProvider;
import gregtech.api.util.world.DummySaveHandler;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityItemBus;
import gregtech.testutil.CircuitOrderMachine;
import gregtech.testutil.HeadlessRecipeTestExtension;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.command.ServerCommandManager;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.profiler.Profiler;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.Isolated;

import java.io.File;
import java.net.Proxy;
import java.util.List;

import static gregtech.api.capability.CircuitCommitResult.COMMITTED;
import static gregtech.api.capability.CircuitIntent.CLEAR;
import static gregtech.api.capability.CircuitIntent.UNMANAGED;
import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Isolated
@ExtendWith(HeadlessRecipeTestExtension.class)
class CircuitOrderRecoveryTest {

    private static final String PENDING = "PendingCircuitOrder";

    private static NBTTagCompound validOrder() {
        return new CircuitOrder(CLEAR, singletonList(new ItemStack(Items.BOOK, 2)),
                singletonList(new FluidStack(FluidRegistry.WATER, 500))).serializeNBT();
    }

    private static void assertDiscarded(NBTTagCompound order) {
        CircuitOrderMachine machine = new CircuitOrderMachine(null);
        machine.items.setStackInSlot(0, new ItemStack(Items.BOOK, 2));
        machine.getImportFluids().fill(new FluidStack(FluidRegistry.WATER, 500), true);
        NBTTagCompound state = new NBTTagCompound();
        state.setTag(PENDING, order);
        assertDoesNotThrow(() -> machine.ghost.read(state));
        assertSame(UNMANAGED, machine.inspect().getPendingIntent());
        assertFalse(machine.ghost.isReserved());
        assertEquals(2, machine.items.getStackInSlot(0).getCount());
        assertSame(Items.BOOK, machine.items.getStackInSlot(0).getItem());
        assertEquals(500, machine.getImportFluids().getTankAt(0).getFluidAmount());
        machine.ghost.write(state);
        assertFalse(state.hasKey(PENDING));
    }

    @Test
    void removedItemOrFluidDiscardsTheWholeReservationAndKeepsRealContents() {
        NBTTagCompound missingItem = validOrder();
        NBTTagList items = missingItem.getTagList("Items", Constants.NBT.TAG_COMPOUND);
        items.getCompoundTagAt(0).setString("id", "removed_mod:missing_book");
        assertDiscarded(missingItem);

        NBTTagCompound missingFluid = validOrder();
        NBTTagList fluids = missingFluid.getTagList("Fluids", Constants.NBT.TAG_COMPOUND);
        fluids.getCompoundTagAt(0).setString("FluidName", "removed_mod_missing_fluid");
        assertDiscarded(missingFluid);
    }

    @Test
    void malformedConfigOrListDoesNotRestoreAPartialOrder() {
        for (int config : new int[] { -2, 33 }) {
            NBTTagCompound invalid = validOrder();
            invalid.setInteger("Config", config);
            assertDiscarded(invalid);
        }
        NBTTagCompound missing = validOrder();
        missing.removeTag("Config");
        assertDiscarded(missing);
        NBTTagCompound wrongType = validOrder();
        wrongType.setString("Items", "unexpected");
        assertDiscarded(wrongType);
        NBTTagCompound incomplete = validOrder();
        incomplete.removeTag("Fluids");
        assertDiscarded(incomplete);
    }

    @Test
    void crossChunkControllerReplacementDoesNotLeaveAPhantomSharedBus() {
        var world = new ReloadWorld();
        BlockPos pos = new BlockPos(16, 64, 0);
        var bus = world.place(pos.west(), new MetaTileEntityItemBus(new ResourceLocation("gregtech", "bus"), 1, false));
        var first = world.place(pos, new ReloadController(bus));
        bus.addToMultiBlock(first);
        assertSame(first, bus.peekActiveController());
        var tiles = world.getChunk(pos).getTileEntityMap();
        var oldHolder = tiles.remove(pos);
        assertTrue(first.isValid() && first.isStructureFormed());
        assertNull(bus.peekActiveController());
        var replacement = world.place(pos, new ReloadController(bus));
        bus.addToMultiBlock(replacement);
        assertFalse(bus.hasMultipleFormedControllers());
        assertSame(replacement, bus.peekActiveController());
        var order = new CircuitOrder(CLEAR, singletonList(new ItemStack(Items.BOOK)), emptyList());
        assertEquals(COMMITTED, bus.tryCommit(order));
        assertSame(Items.BOOK, bus.getImportItems().getStackInSlot(0).getItem());
        bus.removeFromMultiBlock(replacement);
        assertNull(bus.peekActiveController());
        tiles.put(pos, oldHolder);
        assertNull(bus.peekActiveController());
    }

    private static final class ReloadController extends RecipeMapMultiblockController {
        private final MetaTileEntityItemBus bus;
        ReloadController(MetaTileEntityItemBus bus) {
            super(new ResourceLocation("gregtech", "reload"), CircuitOrderMachine.testMap("test_reload_bus"));
            this.bus = bus;
            inputInventory = bus.getImportItems();
        }

        @Override public List<IMultiblockPart> getMultiblockParts() { return singletonList(bus); }
        @Override public boolean isStructureFormed() { return true; }
        @Override protected StructureDefinition<?> createStructureDefinition() { throw new AssertionError(); }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart part) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tile) { throw new AssertionError(); }
    }

    private static final class ReloadWorld extends World {
        private final ThreadServer server = new ThreadServer();
        ReloadWorld() {
            super(new DummySaveHandler(), new WorldInfo(new NBTTagCompound()), new WorldProviderSurface(),
                    new Profiler(), false);
            chunkProvider = createChunkProvider();
        }

        @Override public MinecraftServer getMinecraftServer() { return server; }
        @Override protected DummyChunkProvider createChunkProvider() { return new DummyChunkProvider(this); }
        @Override protected boolean isChunkLoaded(int x, int z, boolean empty) {
            return chunkProvider.getLoadedChunk(x, z) != null;
        }

        <T extends MetaTileEntity> T place(BlockPos pos, T machine) {
            var chunk = getChunk(pos);
            if (!chunk.isLoaded()) chunk.onLoad();
            var holder = new QueuedUnloadTestWorld.TestHolder();
            holder.setWorld(this);
            holder.setPos(pos);
            holder.replace(machine);
            chunk.getTileEntityMap().put(pos, holder);
            return machine;
        }
    }

    private static final class ThreadServer extends MinecraftServer {
        ThreadServer() {
            super(new File("."), Proxy.NO_PROXY, null, null, null, null, null);
            getPlayerUsageSnooper().stopSnooper();
        }

        @Override public boolean isCallingFromMinecraftThread() { return true; }
        @Override public ServerCommandManager createCommandManager() { return null; }
        @Override public boolean init() { throw new AssertionError(); }
        @Override public boolean canStructuresSpawn() { return false; }
        @Override public GameType getGameType() { return GameType.SURVIVAL; }
        @Override public EnumDifficulty getDifficulty() { return EnumDifficulty.NORMAL; }
        @Override public boolean isHardcore() { return false; }
        @Override public int getOpPermissionLevel() { return 0; }
        @Override public boolean shouldBroadcastRconToOps() { return false; }
        @Override public boolean shouldBroadcastConsoleToOps() { return false; }
        @Override public boolean isDedicatedServer() { return true; }
        @Override public boolean shouldUseNativeTransport() { return false; }
        @Override public boolean isCommandBlockEnabled() { return false; }
        @Override public String shareToLAN(GameType type, boolean cheats) { return null; }
    }
}
