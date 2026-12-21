package gregtech.core.network.packets;

import gregtech.api.network.IClientExecutor;
import gregtech.api.network.IPacket;
import gregtech.api.network.IServerExecutor;
import gregtech.client.renderer.handler.multiblock.MultiblockMoverPreviewRenderer;
import gregtech.common.items.behaviors.MultiblockToolBehavior;
import gregtech.common.items.behaviors.multiblock.mover.MoverSessionManager;
import gregtech.common.items.behaviors.multiblock.mover.MoverTransform.RotationStep;
import gregtech.common.items.behaviors.multiblock.mover.MultiblockSnapshot.PreviewBlock;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Unified GT-channel mover & multiblock-tool packets (replaces 4 legacy SimpleNetworkWrapper packets).
 */
public final class PacketMultiblockMover {

    private PacketMultiblockMover() {}

    /** Client -> Server mover/tool actions: preview rotation and multiblock tool mode switching. */
    public static final class Server implements IPacket, IServerExecutor {

        private static final byte ACTION_ROTATE = 0;
        private static final byte ACTION_SWITCH_MODE = 1;

        private byte action;
        private UUID sessionId;
        private int direction;
        private boolean offHand;

        public Server() {}

        @NotNull
        public static Server rotate(@NotNull UUID sessionId, int direction) {
            Server packet = new Server();
            packet.action = ACTION_ROTATE;
            packet.sessionId = sessionId;
            packet.direction = MultiblockMoverCodecHelper.normalizeDirection(direction);
            return packet;
        }

        @NotNull
        public static Server switchMode(@NotNull EnumHand hand) {
            Server packet = new Server();
            packet.action = ACTION_SWITCH_MODE;
            packet.offHand = hand == EnumHand.OFF_HAND;
            return packet;
        }

        @Override
        public void encode(PacketBuffer buf) {
            buf.writeByte(action);
            if (action == ACTION_ROTATE) {
                if (sessionId == null || !MultiblockMoverCodecHelper.isValidDirection(direction)) {
                    throw new IllegalArgumentException("Invalid mover rotation request");
                }
                buf.writeUniqueId(sessionId);
                buf.writeByte(direction);
            } else if (action == ACTION_SWITCH_MODE) {
                buf.writeBoolean(offHand);
            } else {
                throw new IllegalArgumentException("Unknown mover server action: " + action);
            }
        }

        @Override
        public void decode(PacketBuffer buf) {
            action = buf.readByte();
            if (action == ACTION_ROTATE) {
                sessionId = buf.readUniqueId();
                direction = buf.readByte();
                if (!MultiblockMoverCodecHelper.isValidDirection(direction)) {
                    throw new IllegalArgumentException("Invalid mover rotation direction");
                }
            } else if (action == ACTION_SWITCH_MODE) {
                offHand = buf.readBoolean();
            } else {
                throw new IllegalArgumentException("Unknown mover server action: " + action);
            }
        }

        @Override
        public void executeServer(NetHandlerPlayServer handler) {
            EntityPlayerMP player = handler.player;
            if (action == ACTION_ROTATE) {
                MoverSessionManager.INSTANCE.rotate(player, sessionId, direction);
            } else if (action == ACTION_SWITCH_MODE) {
                MultiblockToolBehavior.cycleMode(player, offHand ? EnumHand.OFF_HAND : EnumHand.MAIN_HAND);
            }
        }
    }

    /** Server -> Client mover preview synchronization: start/update preview or clear preview. */
    public static final class Client implements IPacket, IClientExecutor {

        private boolean clearOnly;
        private UUID sessionId;
        private int dimension;
        private BlockPos sourceController;
        private RotationStep rotation = RotationStep.NONE;
        private List<PreviewBlock> blocks = Collections.emptyList();

        public Client() {}

        @NotNull
        public static Client start(@NotNull UUID sessionId, int dimension, @NotNull BlockPos sourceController,
                                   @NotNull RotationStep rotation, @NotNull List<PreviewBlock> blocks) {
            Client packet = new Client();
            packet.clearOnly = false;
            packet.sessionId = sessionId;
            packet.dimension = dimension;
            packet.sourceController = sourceController.toImmutable();
            packet.rotation = rotation;
            packet.blocks = new ArrayList<>(blocks);
            return packet;
        }

        @NotNull
        public static Client clear(@NotNull UUID sessionId) {
            Client packet = new Client();
            packet.clearOnly = true;
            packet.sessionId = sessionId;
            return packet;
        }

        @Override
        public void encode(PacketBuffer buf) {
            if (sessionId == null) {
                throw new IllegalArgumentException("Mover preview session id cannot be null");
            }
            buf.writeBoolean(clearOnly);
            buf.writeUniqueId(sessionId);
            if (clearOnly) {
                return;
            }
            if (sourceController == null || rotation == null) {
                throw new IllegalArgumentException("Mover preview controller and rotation cannot be null");
            }
            if (blocks.size() > MultiblockMoverCodecHelper.MAX_BLOCKS) {
                throw new IllegalArgumentException("Mover preview is too large");
            }
            int packetStart = buf.writerIndex();
            buf.writeInt(dimension);
            buf.writeBlockPos(sourceController);
            buf.writeByte(rotation.getQuarterTurns());
            buf.writeVarInt(blocks.size());
            for (PreviewBlock block : blocks) {
                BlockPos relative = block.getRelativePos();
                if (!MultiblockMoverCodecHelper.isValidRelativePosition(relative.getX(), relative.getY(),
                        relative.getZ())) {
                    throw new IllegalArgumentException("Mover preview coordinate exceeds protocol limits");
                }
                buf.writeShort(relative.getX());
                buf.writeShort(relative.getY());
                buf.writeShort(relative.getZ());
                buf.writeInt(block.getBlockStateId());
                int flags = MultiblockMoverCodecHelper.encodePreviewFlags(block.isController(),
                        block.getMetaTileEntityId() != null, block.getPaintingColor());
                buf.writeByte(flags);
                if (block.getMetaTileEntityId() != null) {
                    MultiblockMoverCodecHelper.writeResourceLocation(buf, block.getMetaTileEntityId());
                    MultiblockMoverCodecHelper.validateFacing(block.getFrontFacing());
                    buf.writeByte(block.getFrontFacing());
                    if (block.getPaintingColor() >= 0) {
                        buf.writeInt(block.getPaintingColor());
                    }
                }
            }
            if (buf.writerIndex() - packetStart > MultiblockMoverCodecHelper.MAX_PAYLOAD_BYTES) {
                throw new IllegalArgumentException("Mover preview payload exceeds protocol limits");
            }
        }

        @Override
        public void decode(PacketBuffer buf) {
            clearOnly = buf.readBoolean();
            sessionId = buf.readUniqueId();
            if (clearOnly) {
                blocks = Collections.emptyList();
                return;
            }
            dimension = buf.readInt();
            sourceController = buf.readBlockPos();
            int rotationId = buf.readUnsignedByte();
            MultiblockMoverCodecHelper.validateRotationId(rotationId);
            rotation = RotationStep.byQuarterTurns(rotationId);
            int count = buf.readVarInt();
            MultiblockMoverCodecHelper.validatePreviewCount(count, buf.readableBytes());
            List<PreviewBlock> decoded = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                int x = buf.readShort();
                int y = buf.readShort();
                int z = buf.readShort();
                if (!MultiblockMoverCodecHelper.isValidRelativePosition(x, y, z)) {
                    throw new IllegalArgumentException("Invalid mover preview coordinate");
                }
                int stateId = buf.readInt();
                IBlockState state = stateId < 0 ? null : Block.getStateById(stateId);
                if (state == null || Block.getStateId(state) != stateId) {
                    throw new IllegalArgumentException("Invalid mover preview block state");
                }
                int flags = buf.readUnsignedByte();
                MultiblockMoverCodecHelper.validatePreviewFlags(flags);
                ResourceLocation metaTileId = null;
                int facing = -1;
                int paintingColor = -1;
                if ((flags & MultiblockMoverCodecHelper.FLAG_META_TILE) != 0) {
                    metaTileId = MultiblockMoverCodecHelper.readResourceLocation(buf);
                    if (!buf.isReadable()) throw new IllegalArgumentException("Missing mover MTE facing");
                    facing = buf.readUnsignedByte();
                    MultiblockMoverCodecHelper.validateFacing(facing);
                    if ((flags & MultiblockMoverCodecHelper.FLAG_PAINTING_COLOR) != 0) {
                        if (buf.readableBytes() < 4) throw new IllegalArgumentException("Missing mover MTE color");
                        paintingColor = buf.readInt();
                    }
                }
                decoded.add(new PreviewBlock(new BlockPos(x, y, z), stateId,
                        (flags & MultiblockMoverCodecHelper.FLAG_CONTROLLER) != 0, metaTileId, facing, paintingColor));
            }
            blocks = decoded;
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void executeClient(NetHandlerPlayClient handler) {
            if (clearOnly) {
                MultiblockMoverPreviewRenderer.clear(sessionId);
            } else {
                MultiblockMoverPreviewRenderer.start(sessionId, dimension, sourceController, rotation, blocks);
            }
        }
    }
}
