package gregtech.common.items.behaviors.multiblock.mover;

import gregtech.api.GregTechAPI;
import gregtech.api.util.GTLog;
import gregtech.common.ConfigHolder;
import gregtech.common.items.behaviors.multiblock.MultiblockToolNbt;
import gregtech.common.items.behaviors.multiblock.mover.MoverTransform.RotationStep;
import gregtech.common.items.behaviors.multiblock.mover.MultiblockSnapshot.BlockEntry;
import gregtech.core.network.packets.PacketMultiblockMover;
import gregtech.core.network.packets.PacketStructureBuildRequest;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Server-thread session lifecycle and item NBT binding for the multiblock mover.
 */
public final class MoverSessionManager {

    public static final MoverSessionManager INSTANCE = new MoverSessionManager();

    private static final String KEY_ID = "Id";
    private static final String KEY_DIMENSION = "Dimension";
    private static final String KEY_CONTROLLER = "Controller";
    private static final long ROTATION_COOLDOWN_TICKS = 3L;

    private static boolean registered;
    private final Map<UUID, Session> sessions = new HashMap<>();

    private MoverSessionManager() {}

    public static void init() {
        if (!registered) {
            MinecraftForge.EVENT_BUS.register(INSTANCE);
            registered = true;
        }
    }

    public void clearAll() {
        sessions.clear();
    }

    public boolean hasSession(@NotNull EntityPlayerMP player) {
        return sessions.containsKey(player.getUniqueID());
    }

    public void select(@NotNull EntityPlayerMP player, @NotNull ItemStack mover, @NotNull BlockPos controllerPos) {
        cancel(player, mover, false, null);
        try {
            MultiblockSnapshot snapshot = MultiblockSnapshot.capture(player, controllerPos);
            Session session = new Session(UUID.randomUUID(), snapshot);
            sessions.put(player.getUniqueID(), session);
            bindItem(mover, session);

            sendPreview(player, session, snapshot.getBlocks());
            long estimatedCost = MoverTransform.calculateEnergyCost(
                    snapshot.getBlockCount(), snapshot.getTileEntityCount(), RotationStep.NONE);
            player.sendStatusMessage(new TextComponentTranslation(
                    "gregtech.multiblock_mover.selected",
                    snapshot.getBlockCount(), snapshot.getTileEntityCount(), estimatedCost), true);
            MultiblockRelocator.playSelectionEffect(player, snapshot.getControllerPos());
        } catch (MoverFailure error) {
            GTLog.logger.warn("Multiblock mover selection at {} rejected for {}: {}",
                    controllerPos, player.getName(), error.getTranslationKey());
            player.sendStatusMessage(new TextComponentTranslation(error.getTranslationKey()), true);
        }
    }

    public void rotate(@NotNull EntityPlayerMP player, @NotNull UUID requestedSession, int direction) {
        if (!ConfigHolder.multiblockMover.enableRotation) {
            player.sendStatusMessage(new TextComponentTranslation(
                    "gregtech.multiblock_mover.error.rotation_disabled"), true);
            return;
        }
        Session session = sessions.get(player.getUniqueID());
        if (session == null || !session.id.equals(requestedSession) || session.committing) {
            player.sendStatusMessage(new TextComponentTranslation(
                    "gregtech.multiblock_mover.error.invalid_session"), true);
            return;
        }
        if (findBoundItem(player, session).isEmpty()) {
            cancel(player, ItemStack.EMPTY, true, "gregtech.multiblock_mover.item_missing");
            return;
        }
        if (!matchesBinding(player.getHeldItemMainhand(), session)
                && !matchesBinding(player.getHeldItemOffhand(), session)) {
            player.sendStatusMessage(new TextComponentTranslation(
                    "gregtech.multiblock_mover.error.invalid_session"), true);
            return;
        }
        long worldTick = player.world.getTotalWorldTime();
        if (!session.canRotateAt(worldTick)) return;

        RotationStep candidate = session.rotation.step(direction);
        try {
            List<BlockEntry> transformed = session.snapshot.rotate(candidate);
            session.rotation = candidate;
            session.lastRotationTick = worldTick;
            sendPreview(player, session, transformed);
            long energyCost = MoverTransform.calculateEnergyCost(
                    session.snapshot.getBlockCount(), session.snapshot.getTileEntityCount(), candidate);
            player.sendStatusMessage(new TextComponentTranslation(
                    "gregtech.multiblock_mover.rotated", candidate.getDegrees(), energyCost), true);
        } catch (MoverFailure error) {
            GTLog.logger.warn("Multiblock mover rotation {} for {} rejected: {}",
                    requestedSession, player.getName(), error.getTranslationKey());
            player.sendStatusMessage(new TextComponentTranslation(error.getTranslationKey()), true);
        }
    }

    public void confirm(@NotNull EntityPlayerMP player, @NotNull ItemStack mover,
                        @NotNull BlockPos targetControllerPos) {
        Session session = sessions.get(player.getUniqueID());
        if (session == null) {
            player.sendStatusMessage(new TextComponentTranslation(
                    "gregtech.multiblock_mover.error.no_session"), true);
            clearBinding(mover);
            return;
        }
        if (session.committing || !matchesBinding(mover, session)) {
            player.sendStatusMessage(new TextComponentTranslation(
                    "gregtech.multiblock_mover.error.invalid_session"), true);
            cancel(player, mover, true, null);
            return;
        }

        long energyCost = MoverTransform.calculateEnergyCost(
                session.snapshot.getBlockCount(), session.snapshot.getTileEntityCount(), session.rotation);
        if (!MultiblockRelocator.canConsumeEnergy(player, mover, energyCost)) {
            player.sendStatusMessage(new TextComponentTranslation(
                    "gregtech.multiblock_mover.error.no_energy", energyCost), true);
            return;
        }

        session.committing = true;
        try {
            int moved = MultiblockRelocator.relocate(
                    player, session.id, session.snapshot, session.rotation, targetControllerPos, mover, energyCost);
            player.sendStatusMessage(new TextComponentTranslation(
                    "gregtech.multiblock_mover.success", moved), true);
            MultiblockRelocator.playSuccessEffect(
                    player, session.snapshot.getControllerPos(), targetControllerPos, moved);
            cancel(player, mover, true, null);
        } catch (MoverFailure error) {
            session.committing = false;
            GTLog.logger.warn("Multiblock mover session {} rejected for {}: {}",
                    session.id, player.getName(), error.getTranslationKey());
            player.sendStatusMessage(new TextComponentTranslation(error.getTranslationKey()), true);
            if ("gregtech.multiblock_mover.error.source_changed".equals(error.getTranslationKey())
                    || "gregtech.multiblock_mover.error.move_failed".equals(error.getTranslationKey())
                    || "gregtech.multiblock_mover.error.rollback_failed".equals(error.getTranslationKey())) {
                cancel(player, mover, true, null);
            }
        }
    }

    public void cancel(@NotNull EntityPlayerMP player, @NotNull ItemStack mover,
                       boolean notifyClient, @Nullable String messageKey) {
        Session removed = sessions.remove(player.getUniqueID());
        if (removed != null) {
            clearBinding(findBoundItem(player, removed));
        }
        clearBinding(mover);
        if (removed != null && notifyClient) {
            GregTechAPI.networkHandler.sendTo(PacketMultiblockMover.Client.clear(removed.id), player);
        }
        if (removed != null && "gregtech.multiblock_mover.cancelled".equals(messageKey)) {
            MultiblockRelocator.playCancelEffect(player, removed.snapshot.getControllerPos());
        }
        if (messageKey != null) {
            player.sendStatusMessage(new TextComponentTranslation(messageKey), true);
        }
    }

    private static void sendPreview(@NotNull EntityPlayerMP player, @NotNull Session session,
                                    @NotNull List<BlockEntry> transformed) {
        GregTechAPI.networkHandler.sendTo(PacketMultiblockMover.Client.start(
                session.id, session.snapshot.getDimension(), session.snapshot.getControllerPos(),
                session.rotation, MultiblockSnapshot.toPreviewBlocks(transformed)), player);
    }

    // --- Item NBT session binding (preserves legacy GTMultiblockMoverSession schema) ---

    public static void writeBindingTag(@NotNull NBTTagCompound root, @NotNull UUID sessionId,
                                       int dimension, @NotNull BlockPos controllerPos) {
        NBTTagCompound tag = root.getCompoundTag(MultiblockToolNbt.SESSION);
        tag.setUniqueId(KEY_ID, sessionId);
        tag.setInteger(KEY_DIMENSION, dimension);
        tag.setLong(KEY_CONTROLLER, controllerPos.toLong());
        root.setTag(MultiblockToolNbt.SESSION, tag);
    }

    @Nullable
    public static UUID readBoundSessionId(@Nullable NBTTagCompound root) {
        if (root == null || !root.hasKey(MultiblockToolNbt.SESSION, Constants.NBT.TAG_COMPOUND)) {
            return null;
        }
        NBTTagCompound tag = root.getCompoundTag(MultiblockToolNbt.SESSION);
        return tag.hasUniqueId(KEY_ID) ? tag.getUniqueId(KEY_ID) : null;
    }

    public static boolean clearBindingTag(@Nullable NBTTagCompound root) {
        if (root == null) return false;
        root.removeTag(MultiblockToolNbt.SESSION);
        return root.getKeySet().isEmpty();
    }

    public static boolean hasBinding(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && readBoundSessionId(stack.getTagCompound()) != null;
    }

    private static void bindItem(@NotNull ItemStack stack, @NotNull Session session) {
        NBTTagCompound root = stack.getTagCompound();
        if (root == null) {
            root = new NBTTagCompound();
            stack.setTagCompound(root);
        }
        writeBindingTag(root, session.id, session.snapshot.getDimension(), session.snapshot.getControllerPos());
    }

    private static boolean matchesBinding(@Nullable ItemStack stack, @NotNull Session session) {
        if (stack == null || stack.isEmpty()) return false;
        UUID bound = readBoundSessionId(stack.getTagCompound());
        return bound != null && bound.equals(session.id);
    }

    private static void clearBinding(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;
        if (clearBindingTag(stack.getTagCompound())) {
            stack.setTagCompound(null);
        }
    }

    @NotNull
    private static ItemStack findBoundItem(@NotNull EntityPlayerMP player, @NotNull Session session) {
        for (ItemStack stack : player.inventory.mainInventory) {
            if (matchesBinding(stack, session)) return stack;
        }
        for (ItemStack stack : player.inventory.offHandInventory) {
            if (matchesBinding(stack, session)) return stack;
        }
        return ItemStack.EMPTY;
    }

    // --- Player lifecycle hooks ---

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.world.isRemote
                || !(event.player instanceof EntityPlayerMP player) || player.ticksExisted % 20 != 0) {
            return;
        }
        Session session = sessions.get(player.getUniqueID());
        if (session == null) return;
        ItemStack boundMover = findBoundItem(player, session);
        if (boundMover.isEmpty()) {
            cancel(player, ItemStack.EMPTY, true, "gregtech.multiblock_mover.item_missing");
            return;
        }
        long timeoutMillis = ConfigHolder.multiblockMover.sessionTimeoutTicks * 50L;
        if (System.currentTimeMillis() - session.createdAt >= timeoutMillis) {
            cancel(player, boundMover, true, "gregtech.multiblock_mover.expired");
        }
    }

    @SubscribeEvent
    public void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.player instanceof EntityPlayerMP player) {
            cancelForLifecycle(player);
            PacketStructureBuildRequest.clearCooldown(player.getUniqueID());
        }
    }

    @SubscribeEvent
    public void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.player instanceof EntityPlayerMP player) {
            cancelForLifecycle(player);
        }
    }

    @SubscribeEvent
    public void onPlayerDeath(LivingDeathEvent event) {
        if (event.getEntityLiving() instanceof EntityPlayerMP player) {
            cancelForLifecycle(player);
        }
    }

    private void cancelForLifecycle(@NotNull EntityPlayerMP player) {
        Session session = sessions.get(player.getUniqueID());
        if (session != null) {
            cancel(player, findBoundItem(player, session), true, null);
        }
    }

    private static final class Session {

        private final UUID id;
        private final MultiblockSnapshot snapshot;
        private final long createdAt = System.currentTimeMillis();
        private boolean committing;
        private RotationStep rotation = RotationStep.NONE;
        private long lastRotationTick = Long.MIN_VALUE;

        private Session(@NotNull UUID id, @NotNull MultiblockSnapshot snapshot) {
            this.id = id;
            this.snapshot = snapshot;
        }

        private boolean canRotateAt(long worldTick) {
            return lastRotationTick == Long.MIN_VALUE || worldTick - lastRotationTick >= ROTATION_COOLDOWN_TICKS;
        }
    }

    public static final class MoverFailure extends Exception {

        private final String translationKey;

        public MoverFailure(@NotNull String translationKey) {
            super(translationKey);
            this.translationKey = translationKey;
        }

        public MoverFailure(@NotNull String translationKey, @NotNull Throwable cause) {
            super(translationKey, cause);
            this.translationKey = translationKey;
        }

        @NotNull
        public String getTranslationKey() {
            return translationKey;
        }
    }
}
