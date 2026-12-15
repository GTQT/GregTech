package gregtech.core.network.packets;

import gregtech.api.GregTechAPI;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.network.IPacket;
import gregtech.api.network.IServerExecutor;
import gregtech.api.pattern.AbilityPlacementTracker;
import gregtech.api.pattern.StructureBuildPlanner;
import gregtech.api.pattern.StructureBuildResult;
import gregtech.api.pattern.StructureBuildTools;
import gregtech.api.pattern.StructureCellOverrides;
import gregtech.api.pattern.StructureEncodeHandlers;
import gregtech.api.pattern.StructureExclusions;
import gregtech.api.pattern.StructureItemSourceRegistry;
import gregtech.api.pattern.StructureOperationRequest;
import gregtech.api.pattern.StructureOrientation;
import gregtech.api.pattern.StructureRuntime;
import gregtech.api.pattern.casing.GTStructureChannels;
import gregtech.api.pattern.casing.StructureChannel;
import gregtech.api.util.GTLog;
import gregtech.common.items.MetaItems;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.fml.common.network.ByteBufUtils;

import io.netty.handler.codec.DecoderException;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * Unified Client -> Server packet for structure build wizard actions (evaluate bill, execute build, encode pattern,
 * and dismantle formed structure). Replaces 4 legacy SimpleNetworkWrapper packets that duplicated channel and
 * cell-override codecs.
 */
public final class PacketStructureBuildRequest implements IPacket, IServerExecutor {

    public enum Action {
        EVALUATE,
        EXECUTE,
        ENCODE,
        DISMANTLE
    }

    private static final Action[] ACTIONS = Action.values();
    private static final double MAX_DISTANCE_SQR = 64.0D * 64.0D;
    private static final int BUILD_COOLDOWN_TICKS = 40;
    private static final int MAX_CHANNEL_ENTRIES = 256;
    private static final int MAX_ABILITY_COUNT = 1024;
    private static final int MAX_CHANNEL_KEY_LENGTH = 128;

    private static final Map<UUID, long[]> LAST_BUILD = new HashMap<>();

    private Action action = Action.DISMANTLE;
    private BlockPos pos;
    private int requestId;
    private Map<String, Integer> channels = new TreeMap<>();
    private Map<BlockPos, ItemStack> cellOverrides = new HashMap<>();
    private boolean useNetworkStock = true;
    private boolean malformed;

    public PacketStructureBuildRequest() {}

    private PacketStructureBuildRequest(@NotNull Action action, @NotNull BlockPos pos, int requestId,
                                        @Nullable Map<String, Integer> channels,
                                        @Nullable Map<BlockPos, ItemStack> cellOverrides,
                                        boolean useNetworkStock) {
        this.action = action;
        this.pos = pos.toImmutable();
        this.requestId = requestId;
        this.channels = channels == null ? new TreeMap<>() : new TreeMap<>(channels);
        this.cellOverrides = normalizeOverrides(cellOverrides);
        this.useNetworkStock = useNetworkStock;
    }

    @NotNull
    public static PacketStructureBuildRequest evaluate(@NotNull BlockPos pos, int requestId,
                                                       @Nullable Map<String, Integer> channels,
                                                       @Nullable Map<BlockPos, ItemStack> cellOverrides,
                                                       boolean useNetworkStock) {
        return new PacketStructureBuildRequest(Action.EVALUATE, pos, requestId, channels, cellOverrides,
                useNetworkStock);
    }

    @NotNull
    public static PacketStructureBuildRequest execute(@NotNull BlockPos pos,
                                                      @Nullable Map<String, Integer> channels,
                                                      @Nullable Map<BlockPos, ItemStack> cellOverrides,
                                                      boolean useNetworkStock) {
        return new PacketStructureBuildRequest(Action.EXECUTE, pos, 0, channels, cellOverrides, useNetworkStock);
    }

    @NotNull
    public static PacketStructureBuildRequest encode(@NotNull BlockPos pos,
                                                     @Nullable Map<String, Integer> channels,
                                                     @Nullable Map<BlockPos, ItemStack> cellOverrides,
                                                     boolean useNetworkStock) {
        return new PacketStructureBuildRequest(Action.ENCODE, pos, 0, channels, cellOverrides, useNetworkStock);
    }

    @NotNull
    public static PacketStructureBuildRequest dismantle(@NotNull BlockPos pos) {
        return new PacketStructureBuildRequest(Action.DISMANTLE, pos, 0, null, null, false);
    }

    public static void clearCooldown(@NotNull UUID playerId) {
        LAST_BUILD.remove(playerId);
    }

    public static void clearAllCooldowns() {
        LAST_BUILD.clear();
    }

    @Override
    public void encode(PacketBuffer buf) {
        buf.writeByte(action.ordinal());
        buf.writeBlockPos(pos);
        if (action == Action.DISMANTLE) {
            return;
        }
        if (action == Action.EVALUATE) {
            buf.writeVarInt(requestId);
        }
        buf.writeVarInt(channels.size());
        for (Map.Entry<String, Integer> entry : channels.entrySet()) {
            ByteBufUtils.writeUTF8String(buf, entry.getKey());
            buf.writeVarInt(entry.getValue());
        }
        buf.writeVarInt(cellOverrides.size());
        for (Map.Entry<BlockPos, ItemStack> entry : cellOverrides.entrySet()) {
            buf.writeBlockPos(entry.getKey());
            buf.writeItemStack(entry.getValue());
        }
        buf.writeBoolean(useNetworkStock);
    }

    @Override
    public void decode(PacketBuffer buf) {
        int ordinal = buf.readUnsignedByte();
        if (ordinal >= ACTIONS.length) {
            malformed = true;
            buf.skipBytes(buf.readableBytes());
            return;
        }
        action = ACTIONS[ordinal];
        pos = buf.readBlockPos();
        if (action == Action.DISMANTLE) {
            return;
        }
        if (action == Action.EVALUATE) {
            requestId = buf.readVarInt();
        }
        int channelCount = buf.readVarInt();
        if (channelCount < 0 || channelCount > MAX_CHANNEL_ENTRIES) {
            malformed = true;
            buf.skipBytes(buf.readableBytes());
            return;
        }
        Map<String, Integer> readChannels = new TreeMap<>();
        for (int i = 0; i < channelCount; i++) {
            if (!buf.isReadable()) {
                malformed = true;
                return;
            }
            String key = readUtf8String(buf);
            int value = buf.readVarInt();
            if (!key.isEmpty() && key.length() <= MAX_CHANNEL_KEY_LENGTH) {
                readChannels.put(key, value);
            }
        }
        channels = readChannels;

        int overrideCount = buf.readVarInt();
        if (overrideCount < 0 || overrideCount > StructureCellOverrides.MAX_OVERRIDES) {
            malformed = true;
            buf.skipBytes(buf.readableBytes());
            return;
        }
        Map<BlockPos, ItemStack> readOverrides = new HashMap<>(overrideCount);
        for (int i = 0; i < overrideCount; i++) {
            if (!buf.isReadable()) {
                malformed = true;
                return;
            }
            BlockPos cellPos = buf.readBlockPos();
            ItemStack stack;
            try {
                stack = buf.readItemStack();
            } catch (IOException ex) {
                throw new DecoderException("Invalid override item stack", ex);
            }
            if (cellPos != null && StructureCellOverrides.isUsable(stack)) {
                readOverrides.put(cellPos, StructureCellOverrides.normalize(stack));
            }
        }
        cellOverrides = readOverrides;
        if (!buf.isReadable()) {
            malformed = true;
            return;
        }
        useNetworkStock = buf.readBoolean();
    }

    private static String readUtf8String(PacketBuffer buf) {
        int byteLength = 0;
        for (int i = 0; i < 2; i++) {
            int next = buf.readUnsignedByte();
            byteLength |= (next & 0x7F) << (i * 7);
            if ((next & 0x80) == 0) {
                if (byteLength > buf.readableBytes()) {
                    throw new DecoderException("Channel key length exceeds remaining buffer bytes");
                }
                String value = buf.toString(buf.readerIndex(), byteLength, StandardCharsets.UTF_8);
                buf.skipBytes(byteLength);
                return value;
            }
        }
        throw new DecoderException("Channel key length prefix exceeds 2 bytes");
    }

    @Override
    public void executeServer(NetHandlerPlayServer handler) {
        EntityPlayerMP player = handler.player;
        if (malformed || pos == null || player.getDistanceSq(pos) > MAX_DISTANCE_SQR
                || !player.world.isBlockLoaded(pos, false)) {
            return;
        }
        MultiblockControllerBase controller = controllerAt(player, pos);
        if (controller == null) {
            return;
        }
        switch (action) {
            case DISMANTLE:
                executeDismantle(player, controller);
                break;
            case EVALUATE:
                executeEvaluate(player, controller);
                break;
            case EXECUTE:
                executeBuild(player, controller);
                break;
            case ENCODE:
                executeEncode(player, controller);
                break;
        }
    }

    private void executeDismantle(@NotNull EntityPlayerMP player,
                                  @NotNull MultiblockControllerBase controller) {
        if (heldBuildTool(player).isEmpty()) {
            return;
        }
        if (!canEditBlock(player, pos)) {
            GTLog.logger.warn("[StructureBuild] Rejected dismantle from {} at {}: player cannot edit target",
                    player.getName(), pos);
            player.sendStatusMessage(
                    new TextComponentTranslation("gregtech.multiblock.build_wizard.demolish_failed"), true);
            return;
        }
        boolean removed = controller.dismantleStructure(player);
        player.sendStatusMessage(new TextComponentTranslation(removed
                ? "gregtech.multiblock.build_wizard.demolish_done"
                : "gregtech.multiblock.build_wizard.demolish_failed"), true);
    }

    private void executeEvaluate(@NotNull EntityPlayerMP player, @NotNull MultiblockControllerBase controller) {
        StructureBuildResult result = StructureBuildPlanner.evaluate(
                player, controller, StructureOrientation.fromController(controller),
                resolveChannels(controller), sanitizeOverrides(cellOverrides), useNetworkStock);
        GregTechAPI.networkHandler.sendTo(PacketStructureBuildResponse.bill(
                requestId, result, StructureItemSourceRegistry.hasLinkedSource(player)), player);
    }

    private void executeBuild(@NotNull EntityPlayerMP player, @NotNull MultiblockControllerBase controller) {
        ItemStack held = heldBuildTool(player);
        if (held.isEmpty()) {
            return;
        }
        if (!canEditBlock(player, pos)) {
            GTLog.logger.warn("[StructureBuild] Rejected build from {} at {}: player cannot edit target",
                    player.getName(), pos);
            GregTechAPI.networkHandler.sendTo(
                    PacketStructureBuildResponse.result(StructureBuildResult.empty(), false), player);
            player.sendStatusMessage(
                    new TextComponentTranslation("gregtech.multiblock.build_wizard.build_denied"), true);
            return;
        }
        if (!readyForNextBuild(player)) {
            player.sendStatusMessage(new TextComponentTranslation("gregtech.multiblock.build_wizard.cooldown"), true);
            return;
        }
        Map<String, Integer> sanitizedChannels = resolveChannels(controller);
        Map<BlockPos, ItemStack> overrides = sanitizeOverrides(cellOverrides);
        StructureOperationRequest request = StructureOperationRequest.build(
                player, controller, StructureOrientation.fromController(controller),
                sanitizedChannels, held).withCellOverrides(overrides).withNetworkStock(useNetworkStock);
        LAST_BUILD.put(player.getUniqueID(),
                new long[] { player.world.provider.getDimension(), player.world.getTotalWorldTime() });

        boolean handledByController = controller.autoBuildStructure(request);
        StructureBuildResult result;
        if (handledByController) {
            result = StructureBuildResult.empty();
        } else {
            StructureRuntime runtime = controller.getOrCreateStructureRuntime();
            result = runtime.buildAllPieces(request);
        }
        GregTechAPI.networkHandler.sendTo(PacketStructureBuildResponse.result(result, handledByController), player);
        if (result.getPlacedCells() <= 0 && result.getMissingItems().isEmpty() && !handledByController) {
            player.sendStatusMessage(
                    new TextComponentTranslation("gregtech.multiblock.build_wizard.nothing_to_build"), true);
        }
    }

    private void executeEncode(@NotNull EntityPlayerMP player, @NotNull MultiblockControllerBase controller) {
        StructureBuildResult result = StructureBuildPlanner.evaluate(
                player, controller, StructureOrientation.fromController(controller),
                resolveChannels(controller), sanitizeOverrides(cellOverrides), useNetworkStock);
        List<ItemStack> required = new ArrayList<>(result.getRequiredItems().size());
        for (StructureBuildResult.ItemAmount amount : result.getRequiredItems()) {
            ItemStack stack = amount.getStack().copy();
            stack.setCount(amount.getCount());
            required.add(stack);
        }
        if (!StructureEncodeHandlers.hasHandler()) {
            player.sendStatusMessage(
                    new TextComponentTranslation("gregtech.multiblock.build_wizard.encode_unavailable"), true);
            return;
        }
        boolean encoded = StructureEncodeHandlers.encode(player, controller, required);
        player.sendStatusMessage(new TextComponentTranslation(encoded
                ? "gregtech.multiblock.build_wizard.encode_done"
                : "gregtech.multiblock.build_wizard.encode_unavailable"), true);
    }

    private static boolean readyForNextBuild(@NotNull EntityPlayerMP player) {
        long[] last = LAST_BUILD.get(player.getUniqueID());
        if (last == null || last[0] != player.world.provider.getDimension()) {
            return true;
        }
        long elapsed = player.world.getTotalWorldTime() - last[1];
        return elapsed < 0 || elapsed >= BUILD_COOLDOWN_TICKS;
    }

    @NotNull
    private static Map<BlockPos, ItemStack> normalizeOverrides(@Nullable Map<BlockPos, ItemStack> raw) {
        Map<BlockPos, ItemStack> normalized = new HashMap<>();
        if (raw == null) return normalized;
        for (Map.Entry<BlockPos, ItemStack> entry : raw.entrySet()) {
            if (entry.getKey() != null && StructureCellOverrides.isUsable(entry.getValue())) {
                normalized.put(entry.getKey().toImmutable(), StructureCellOverrides.normalize(entry.getValue()));
            }
        }
        return normalized;
    }

    @NotNull
    private static Map<BlockPos, ItemStack> sanitizeOverrides(@NotNull Map<BlockPos, ItemStack> raw) {
        Map<BlockPos, ItemStack> sanitized = new HashMap<>();
        for (Map.Entry<BlockPos, ItemStack> entry : raw.entrySet()) {
            BlockPos cellPos = entry.getKey();
            if (cellPos == null || !StructureCellOverrides.isUsable(entry.getValue())) continue;
            if (Math.abs(cellPos.getX()) > StructureCellOverrides.MAX_OFFSET
                    || Math.abs(cellPos.getY()) > StructureCellOverrides.MAX_OFFSET
                    || Math.abs(cellPos.getZ()) > StructureCellOverrides.MAX_OFFSET) {
                continue;
            }
            sanitized.put(cellPos, StructureCellOverrides.normalize(entry.getValue()));
            if (sanitized.size() >= StructureCellOverrides.MAX_OVERRIDES) {
                break;
            }
        }
        return sanitized;
    }

    static boolean canEditBlock(boolean spectator, boolean allowEdit, @NotNull BooleanSupplier blockModifiable) {
        return !spectator && allowEdit && blockModifiable.getAsBoolean();
    }

    private static boolean canEditBlock(@NotNull EntityPlayerMP player, @NotNull BlockPos targetPos) {
        return canEditBlock(player.isSpectator(), player.capabilities.allowEdit,
                () -> player.world.isBlockModifiable(player, targetPos));
    }

    @NotNull
    Map<String, Integer> resolveChannels(@NotNull MultiblockControllerBase controller) {
        return sanitizeChannels(controller, channels);
    }

    @NotNull
    static Map<String, Integer> sanitizeChannels(@NotNull MultiblockControllerBase controller,
                                                 @NotNull Map<String, Integer> requested) {
        if (requested.isEmpty()) return new TreeMap<>();

        Map<String, int[]> ranges = new HashMap<>();
        for (StructureChannel channel : controller.getSupportedChannels()) {
            if (channel == null || channel.getName() == null) continue;
            int[] range = controller.getChannelRange(channel);
            ranges.put(channel.getName(), range != null && range.length >= 2 ? range : new int[] { 0, 0 });
        }
        return sanitizeChannels(ranges, requested);
    }

    @NotNull
    static Map<String, Integer> sanitizeChannels(@NotNull Map<String, int[]> ranges,
                                                 @NotNull Map<String, Integer> requested) {
        Map<String, Integer> sanitized = new TreeMap<>();
        if (requested.isEmpty()) return sanitized;

        for (Map.Entry<String, Integer> entry : requested.entrySet()) {
            if (sanitized.size() >= MAX_CHANNEL_ENTRIES) break;
            String key = entry.getKey();
            if (key == null || key.isEmpty() || key.length() > MAX_CHANNEL_KEY_LENGTH) continue;
            int value = entry.getValue() == null ? 0 : entry.getValue();
            if (key.startsWith(AbilityPlacementTracker.ABILITY_COUNT_PREFIX)) {
                if (key.length() > AbilityPlacementTracker.ABILITY_COUNT_PREFIX.length()) {
                    sanitized.put(key, Math.max(0, Math.min(MAX_ABILITY_COUNT, value)));
                }
                continue;
            }
            if (StructureExclusions.isExclusionKey(key)) {
                int pieceIndex = StructureExclusions.indexOf(key);
                if (pieceIndex > 0) {
                    sanitized.put(StructureExclusions.key(pieceIndex), value == 0 ? 0 : 1);
                }
                continue;
            }
            if (GTStructureChannels.NO_HATCH.getName().equals(key)) {
                sanitized.put(key, value == 0 ? 0 : 1);
                continue;
            }
            int[] range = ranges.get(key);
            if (range == null || value <= 0) continue;
            int min = Math.min(range[0], range[1]);
            int max = Math.max(range[0], range[1]);
            int clamped = Math.max(min, Math.min(max, value));
            if (clamped > 0) {
                sanitized.put(key, clamped);
            }
        }
        return sanitized;
    }

    @NotNull
    private static ItemStack heldBuildTool(@NotNull EntityPlayerMP player) {
        ItemStack main = player.getHeldItemMainhand();
        if (isBuildTool(main)) return main;
        ItemStack off = player.getHeldItemOffhand();
        return isBuildTool(off) ? off : ItemStack.EMPTY;
    }

    private static boolean isBuildTool(@NotNull ItemStack stack) {
        if (stack.isEmpty()) return false;
        return (MetaItems.MULTIBLOCK_BUILDER != null && MetaItems.MULTIBLOCK_BUILDER.isItemEqual(stack))
                || (MetaItems.MULTIBLOCK_TOOL != null && MetaItems.MULTIBLOCK_TOOL.isItemEqual(stack))
                || StructureBuildTools.isRegistered(stack);
    }

    @Nullable
    private static MultiblockControllerBase controllerAt(@NotNull EntityPlayerMP player, @NotNull BlockPos pos) {
        TileEntity tile = player.world.getTileEntity(pos);
        if (!(tile instanceof IGregTechTileEntity gregTechTile)) {
            return null;
        }
        MetaTileEntity mte = gregTechTile.getMetaTileEntity();
        return mte instanceof MultiblockControllerBase controller ? controller : null;
    }
}
