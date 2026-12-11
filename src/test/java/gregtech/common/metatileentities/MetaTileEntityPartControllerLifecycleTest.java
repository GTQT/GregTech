package gregtech.common.metatileentities;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.metatileentity.multiblock.MultiblockWorldData;
import gregtech.api.pattern.casing.DeclarativePatternBuilder;
import gregtech.api.pattern.element.Elements;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.util.TaskScheduler;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityEnergyHatch;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityRotorHolder;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumStorageController;
import gregtech.common.metatileentities.storage.QuantumControllerRegistry;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.QueuedUnloadTestWorld;
import gregtech.testutil.QueuedUnloadTestWorld.TestHolder;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.event.world.WorldEvent;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class MetaTileEntityPartControllerLifecycleTest {

    private final QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();

    @AfterEach
    void tearDown() {
        MultiblockWorldData.remove(world);
        QuantumControllerRegistry.onWorldUnload(new WorldEvent.Unload(world));
        TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
    }

    @Test
    void getControllerClearsZombieOnChunkUnloadReloadAndHandlesNullControllerHolder() {
        BlockPos ctrlPos = new BlockPos(15, 64, 8);
        BlockPos partPos = new BlockPos(16, 64, 8);
        var part = new MetaTileEntityRotorHolder(new ResourceLocation("gregtech", "part_zombie"), 0);
        world.placeMte(partPos, part);
        var ctrl1 = new TwoBlockController(part);
        TestHolder ctrlHolder1 = world.placeMte(ctrlPos, ctrl1);
        ctrl1.setFrontFacing(EnumFacing.EAST);
        ctrl1.checkStructurePattern();
        assertSame(ctrl1, part.getController());

        world.serverChunks.loadedChunks.remove(ChunkPos.asLong(0, 0));
        assertNull(part.getController());
        world.placeMte(ctrlPos, new TwoBlockController(part));
        assertNull(part.getController());

        part.addToMultiBlock(ctrl1);
        ctrlHolder1.replace(new MetaTileEntityRotorHolder(new ResourceLocation("gregtech", "other_mte"), 0));
        assertNull(ctrl1.getHolder());
        assertNull(part.getController());
    }

    @Test
    void getControllerPreservesQueuedUnloadWhilePersistentChunkStaysActive() {
        BlockPos ctrlPos = new BlockPos(15, 64, 8);
        BlockPos partPos = new BlockPos(16, 64, 8);
        var part = new MetaTileEntityRotorHolder(new ResourceLocation("gregtech", "part_queued"), 0);
        world.placeMte(partPos, part);
        var ctrl = new TwoBlockController(part);
        world.placeMte(ctrlPos, ctrl);
        ctrl.setFrontFacing(EnumFacing.EAST);
        ctrl.checkStructurePattern();
        assertSame(ctrl, part.getController());

        Chunk ctrlChunk = world.queueUnload(ctrlPos);
        assertNull(part.getController());
        assertTrue(ctrlChunk.unloadQueued);
        world.markPersistent(ctrlPos);
        assertSame(ctrl, part.getController());
    }

    @Test
    void loadedControllerHandlesInitialSyncRemovalAndExplosionDuringQueuedUnload() {
        BlockPos ctrlPos = new BlockPos(15, 64, 8);
        BlockPos hatchPos = new BlockPos(16, 64, 8);
        var hatch = new MetaTileEntityEnergyHatch(new ResourceLocation("gregtech", "part_sync"), 1, 2, false);
        world.placeMte(hatchPos, hatch);
        var ctrl = new TwoBlockController(hatch);
        world.placeMte(ctrlPos, ctrl);
        ctrl.setFrontFacing(EnumFacing.EAST);
        ctrl.checkStructurePattern();
        Chunk ctrlChunk = world.queueUnload(ctrlPos);

        PacketBuffer syncBuf = new PacketBuffer(Unpooled.buffer());
        hatch.writeInitialSyncData(syncBuf);
        assertTrue(hatch.getIsWeatherOrTerrainResistant());
        assertTrue(ctrlChunk.unloadQueued);
        var clientHatch = new MetaTileEntityEnergyHatch(new ResourceLocation("gregtech", "c_hatch"), 1, 2, false);
        QueuedUnloadTestWorld clientWorld = new QueuedUnloadTestWorld(true);
        clientWorld.placeMte(hatchPos, clientHatch);
        clientWorld.placeMte(ctrlPos, new TwoBlockController(clientHatch));
        clientHatch.receiveInitialSyncData(syncBuf);
        assertTrue(clientHatch.getController() instanceof TwoBlockController);

        hatch.doExplosion(1.0f);
        assertTrue(ctrl.exploded);
        hatch.onRemoval();
        assertFalse(ctrl.isStructureFormed());
    }

    @Test
    void clientGetControllerReplacesStaleReferenceAfterClientChunkReload() {
        QueuedUnloadTestWorld clientWorld = new QueuedUnloadTestWorld(true);
        clientWorld.forbidClientWorldGetTileEntity = true;
        BlockPos ctrlPos = new BlockPos(15, 64, 8);
        BlockPos partPos = new BlockPos(16, 64, 8);
        var serverPart = new MetaTileEntityRotorHolder(new ResourceLocation("gregtech", "s_part"), 0);
        world.placeMte(partPos, serverPart);
        var serverCtrl = new TwoBlockController(serverPart);
        world.placeMte(ctrlPos, serverCtrl);
        serverCtrl.setFrontFacing(EnumFacing.EAST);
        serverCtrl.checkStructurePattern();

        PacketBuffer syncBuf = new PacketBuffer(Unpooled.buffer());
        serverPart.writeInitialSyncData(syncBuf);
        var clientPart = new MetaTileEntityRotorHolder(new ResourceLocation("gregtech", "c_part"), 0);
        clientWorld.placeMte(partPos, clientPart);
        var clientCtrl1 = new TwoBlockController(clientPart);
        clientWorld.placeMte(ctrlPos, clientCtrl1);
        clientPart.receiveInitialSyncData(syncBuf);
        assertSame(clientCtrl1, clientPart.getController());

        var clientCtrl2 = new TwoBlockController(clientPart);
        clientWorld.placeMte(ctrlPos, clientCtrl2);
        assertTrue(clientCtrl1.isValid());
        assertSame(clientCtrl2, clientPart.getController());
    }

    @Test
    void energyHatchReplacementPrunesPositionFromQuantumControllerStorageSet() {
        BlockPos qPos = new BlockPos(5, 64, 5);
        BlockPos hatchPos = qPos.east();
        var qCtrl = new MetaTileEntityQuantumStorageController(new ResourceLocation("gregtech", "q_ctrl"));
        var hatch = new MetaTileEntityEnergyHatch(new ResourceLocation("gregtech", "e_hatch"), 1, 2, false);
        world.placeMte(qPos, qCtrl);
        TestHolder hatchHolder = world.placeMte(hatchPos, hatch);
        qCtrl.onPlacement(null);
        assertEquals(1, qCtrl.writeToNBT(new NBTTagCompound())
                .getTagList("StorageInstances", Constants.NBT.TAG_LONG).tagCount());
        hatchHolder.replace(new MetaTileEntityEnergyHatch(new ResourceLocation("gregtech", "e_out"), 1, 2, true));
        assertEquals(0, qCtrl.writeToNBT(new NBTTagCompound())
                .getTagList("StorageInstances", Constants.NBT.TAG_LONG).tagCount());
    }

    private static final class TwoBlockController extends MultiblockControllerBase {
        private final MetaTileEntity part;
        boolean exploded;
        private TwoBlockController(MetaTileEntity part) {
            super(new ResourceLocation("gregtech", "two_block_ctrl"));
            this.part = part;
        }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity h) { return new TwoBlockController(part); }
        @Override protected void updateFormedValid() {}
        @Override public boolean isMultiblockPartWeatherResistant(IMultiblockPart p) { return true; }
        @Override public void explodeMultiblock(float explosionPower) { this.exploded = true; }
        @Override protected StructureDefinition<?> createStructureDefinition() {
            return DeclarativePatternBuilder.start().aisle("S").aisle("P").self('S', TwoBlockController.class)
                    .where('P', Elements.metaTileEntities(part)).buildStructureDefinition();
        }
    }
}
