package gregtech.api.util.virtualregistry;

import gregtech.api.GTValues;
import gregtech.api.util.GTLog;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Predicate;

public final class VirtualEnderRegistry {

    private static final String DATA_ID = GTValues.MODID + ".virtual_entry_data";
    static final long METADATA_DEBOUNCE_TICKS = 20L;
    static final long METADATA_MAX_WAIT_TICKS = 100L;
    static final long CONTENT_MAX_WAIT_TICKS = 900L;
    static final long MIN_SUBMIT_INTERVAL_TICKS = 20L;
    private static final long IO_WAIT_TIMEOUT_SECONDS = 30L;

    private static volatile @Nullable ServerRegistrySession activeSession;

    private VirtualEnderRegistry() {}

    public static boolean isServerSessionActive(@Nullable World world) {
        ServerRegistrySession session = activeSession;
        if (session == null || session.isCorrupted()) return false;
        if (world == null) return session.isTestSession();
        return !world.isRemote && session.matchesWorld(world);
    }

    public static boolean isCorrupted() {
        ServerRegistrySession session = activeSession;
        return session != null && session.isCorrupted();
    }

    public static long getMetadataRevision() {
        ServerRegistrySession session = activeSession;
        return session == null ? 0L : session.getMetadataRevision();
    }

    public static long getContentRevision() {
        ServerRegistrySession session = activeSession;
        return session == null ? 0L : session.getContentRevision();
    }

    public static @Nullable <T extends VirtualEntry> T getEntry(@Nullable UUID owner, EntryTypes<T> type, String name) {
        ServerRegistrySession session = activeSession;
        String canonical = VirtualEntry.canonicalizeChannelName(name);
        if (session == null || session.isCorrupted() || canonical == null) {
            return null;
        }
        return session.getEntry(owner, type, canonical);
    }

    public static void addEntry(@Nullable UUID owner, String name, VirtualEntry entry) {
        String canonical = VirtualEntry.canonicalizeChannelName(name);
        if (canonical == null) {
            throw new IllegalArgumentException("Invalid or disabled channel name: " + name);
        }
        if (entry == null || entry.isInvalidated()) {
            throw new IllegalArgumentException("Entry must be non-null and active");
        }
        requireWritableSession().addEntry(owner, canonical, entry);
    }

    public static boolean hasEntry(@Nullable UUID owner, EntryTypes<?> type, String name) {
        ServerRegistrySession session = activeSession;
        String canonical = VirtualEntry.canonicalizeChannelName(name);
        if (session == null || session.isCorrupted() || canonical == null) {
            return false;
        }
        return session.hasEntry(owner, type, canonical);
    }

    public static @NotNull <T extends VirtualEntry> T getOrCreateEntry(@Nullable UUID owner, EntryTypes<T> type,
                                                                       String name) {
        String canonical = VirtualEntry.canonicalizeChannelName(name);
        if (canonical == null) {
            throw new IllegalArgumentException("Invalid or disabled channel name: " + name);
        }
        return requireWritableSession().getOrCreateEntry(owner, type, canonical);
    }

    public static void deleteEntry(@Nullable UUID owner, EntryTypes<?> type, String name) {
        if (!tryDeleteEntry(owner, type, name, entry -> true)) {
            GTLog.logger.warn("Attempted to delete {} entry {} of type {}, which does not exist",
                    owner == null ? "public" : String.format("private [%s]", owner), name, type);
        }
    }

    public static <T extends VirtualEntry> void deleteEntry(@Nullable UUID owner, EntryTypes<T> type, String name,
                                                            Predicate<T> shouldDelete) {
        tryDeleteEntry(owner, type, name, shouldDelete);
    }

    public static <T extends VirtualEntry> boolean tryDeleteEntry(@Nullable UUID owner, EntryTypes<T> type,
                                                                  String name, Predicate<T> shouldDelete) {
        ServerRegistrySession session = activeSession;
        String canonical = VirtualEntry.canonicalizeChannelName(name);
        if (session == null || session.isCorrupted() || canonical == null) {
            return false;
        }
        return session.tryDeleteEntry(owner, type, canonical, shouldDelete);
    }

    public static Set<String> getEntryNames(@Nullable UUID owner, EntryTypes<?> type) {
        ServerRegistrySession session = activeSession;
        if (session == null || session.isCorrupted()) {
            return Collections.emptySet();
        }
        return session.getEntryNames(owner, type);
    }

    public static DescriptionEditResult updateDescription(@Nullable UUID owner, EntryTypes<?> type, String name,
                                                          long expectedEntryId, int expectedRevision,
                                                          @NotNull String newDescription) {
        ServerRegistrySession session = activeSession;
        if (session == null || session.isCorrupted()) {
            return DescriptionEditResult.denied();
        }
        String canonical = VirtualEntry.canonicalizeChannelName(name);
        if (canonical == null) {
            return DescriptionEditResult.notFound();
        }
        if (!VirtualEntry.isValidDescription(newDescription)) {
            return DescriptionEditResult.invalid();
        }
        return session.updateDescription(owner, type, canonical, expectedEntryId, expectedRevision, newDescription);
    }

    public static void initializeStorage(@Nullable World world) {
        if (world == null || world.isRemote || world.provider == null || world.provider.getDimension() != 0) {
            return;
        }
        MinecraftServer server = world.getMinecraftServer();
        if (server == null || world.getSaveHandler() == null) {
            return;
        }
        File mapFile = world.getSaveHandler().getMapFileFromName(DATA_ID);
        if (mapFile == null || mapFile.getParentFile() == null) {
            return;
        }

        ServerRegistrySession current = activeSession;
        if (current != null) {
            if (current.isForServer(server)) {
                return;
            }
            current.flushAndShutdown();
        }

        ServerRegistrySession next = new ServerRegistrySession(server, mapFile.getParentFile().toPath(),
                AtomicRegistryStore.MAX_NBT_TRACKER_BYTES, false);
        next.loadFromDisk();
        activeSession = next;
    }

    public static void onWorldSave(@Nullable World world) {
        if (world == null || world.isRemote || world.provider == null || world.provider.getDimension() != 0) {
            return;
        }
        ServerRegistrySession session = activeSession;
        if (session != null && session.matchesWorld(world)) {
            session.onWorldSave();
        }
    }

    public static void onServerTick() {
        ServerRegistrySession session = activeSession;
        if (session != null) {
            session.onServerTick();
        }
    }

    public static void onServerStopping() {
        ServerRegistrySession session = activeSession;
        if (session != null) {
            session.onServerStopping();
        }
    }

    public static void onServerStopped() {
        ServerRegistrySession session = activeSession;
        activeSession = null;
        if (session != null) {
            session.flushAndShutdown();
        }
    }

    public static void clearMaps() {
        onServerStopped();
    }

    public static void beginTestSession() {
        beginTestSession(null);
    }

    public static void beginTestSession(@Nullable Path saveDir) {
        beginTestSession(saveDir, AtomicRegistryStore.MAX_NBT_TRACKER_BYTES);
    }

    static void beginTestSession(@Nullable Path saveDir, long maxNbtTrackerBytes) {
        onServerStopped();
        ServerRegistrySession session = new ServerRegistrySession(null, saveDir, maxNbtTrackerBytes, true);
        if (saveDir != null) {
            session.loadFromDisk();
        }
        activeSession = session;
    }

    public static void endTestSession() {
        onServerStopped();
    }

    static void awaitPendingIoForTest() {
        ServerRegistrySession session = activeSession;
        if (session != null) {
            session.awaitInFlight();
        }
    }

    static void requestWorldSaveForTest(boolean onMainThread) {
        ServerRegistrySession session = activeSession;
        if (session != null) {
            session.requestWorldSave(onMainThread);
        }
    }

    static long getSavedMetadataRevisionForTest() {
        ServerRegistrySession session = activeSession;
        return session == null ? 0L : session.getSavedMetadataRevision();
    }

    static long getSavedContentRevisionForTest() {
        ServerRegistrySession session = activeSession;
        return session == null ? 0L : session.getSavedContentRevision();
    }

    static long getWriteSubmitCountForTest() {
        ServerRegistrySession session = activeSession;
        return session == null ? 0L : session.getWriteSubmitCount();
    }

    private static ServerRegistrySession requireWritableSession() {
        ServerRegistrySession session = activeSession;
        if (session == null) {
            throw new IllegalStateException("VirtualEnderRegistry server session is not active");
        }
        if (session.isCorrupted()) {
            throw new IllegalStateException("VirtualEnderRegistry is in corrupted fault state");
        }
        return session;
    }

    public enum EditStatus {
        UPDATED,
        UNCHANGED,
        CONFLICT,
        NOT_FOUND,
        DENIED,
        INVALID
    }

    public static final class DescriptionEditResult {

        private final EditStatus status;
        private final @NotNull String authoritativeDescription;
        private final int authoritativeRevision;

        private DescriptionEditResult(EditStatus status, @NotNull String authoritativeDescription,
                                      int authoritativeRevision) {
            this.status = status;
            this.authoritativeDescription = authoritativeDescription;
            this.authoritativeRevision = authoritativeRevision;
        }

        public EditStatus getStatus() {
            return status;
        }

        public @NotNull String getAuthoritativeDescription() {
            return authoritativeDescription;
        }

        public int getAuthoritativeRevision() {
            return authoritativeRevision;
        }

        static DescriptionEditResult updated(String desc, int rev) {
            return new DescriptionEditResult(EditStatus.UPDATED, desc, rev);
        }

        static DescriptionEditResult unchanged(String desc, int rev) {
            return new DescriptionEditResult(EditStatus.UNCHANGED, desc, rev);
        }

        static DescriptionEditResult conflict(String desc, int rev) {
            return new DescriptionEditResult(EditStatus.CONFLICT, desc, rev);
        }

        static DescriptionEditResult notFound() {
            return new DescriptionEditResult(EditStatus.NOT_FOUND, "", 0);
        }

        public static DescriptionEditResult denied() {
            return new DescriptionEditResult(EditStatus.DENIED, "", 0);
        }

        static DescriptionEditResult invalid() {
            return new DescriptionEditResult(EditStatus.INVALID, "", 0);
        }
    }

    private static final class ServerRegistrySession {

        private final @Nullable MinecraftServer server;
        private final boolean testSession;
        private final @Nullable AtomicRegistryStore store;
        private final Map<UUID, VirtualRegistryMap> registries = new HashMap<>();
        private final Object ioLock = new Object();

        private long nextEntryId = 1L;
        private boolean corrupted;
        private volatile long tickCount;
        private volatile long metadataRevision;
        private volatile long contentRevision;
        private long firstUnsavedMetadataTick = -1L;
        private long lastMetadataChangeTick = -1L;
        private long firstUnsavedContentTick = -1L;
        private long lastSaveSubmitTick = -MIN_SUBMIT_INTERVAL_TICKS;
        private long writeSubmitCount;

        private long savedMetadataRevision;
        private long savedContentRevision;
        private boolean writeInFlight;
        private @Nullable Future<?> inFlightFuture;
        private boolean lastWriteFailed;
        private int consecutiveFailures;
        private long retryNotBeforeTick;
        private boolean flushRequested;
        private long flushTargetMetaRev;
        private long flushTargetContentRev;
        private boolean shutdown;

        ServerRegistrySession(@Nullable MinecraftServer server, @Nullable Path saveDir,
                              long maxNbtTrackerBytes, boolean testSession) {
            this.server = server;
            this.testSession = testSession;
            this.store = saveDir == null ? null : new AtomicRegistryStore(saveDir, maxNbtTrackerBytes);
        }

        boolean isTestSession() {
            return testSession;
        }

        boolean isForServer(@Nullable MinecraftServer other) {
            return this.server != null && this.server == other;
        }

        boolean matchesWorld(World world) {
            if (testSession) return !world.isRemote;
            return this.server != null && world.getMinecraftServer() == this.server;
        }

        boolean isCorrupted() {
            return corrupted;
        }

        long getMetadataRevision() {
            return metadataRevision;
        }

        long getContentRevision() {
            return contentRevision;
        }

        long getWriteSubmitCount() {
            return writeSubmitCount;
        }

        long getSavedMetadataRevision() {
            synchronized (ioLock) {
                return savedMetadataRevision;
            }
        }

        long getSavedContentRevision() {
            synchronized (ioLock) {
                return savedContentRevision;
            }
        }

        void loadFromDisk() {
            if (store == null) return;
            AtomicRegistryStore.LoadResult result = store.load();
            this.registries.clear();
            this.registries.putAll(result.registries);
            this.corrupted = result.corrupted;
            for (VirtualRegistryMap map : this.registries.values()) {
                map.forEachEntry(entry -> {
                    entry.assignEntryId(nextEntryId++);
                    entry.setContentChangeListener(this::markContentDirty);
                    entry.setMetadataChangeListener(this::markMetadataDirty);
                });
            }
        }

        @Nullable
        <T extends VirtualEntry> T getEntry(@Nullable UUID owner, EntryTypes<T> type, String name) {
            VirtualRegistryMap map = registries.get(owner);
            if (map == null) return null;
            T entry = map.getEntry(type, name);
            return (entry != null && !entry.isInvalidated()) ? entry : null;
        }

        boolean hasEntry(@Nullable UUID owner, EntryTypes<?> type, String name) {
            VirtualRegistryMap map = registries.get(owner);
            if (map == null) return false;
            VirtualEntry entry = map.getEntry(type, name);
            return entry != null && !entry.isInvalidated();
        }

        void addEntry(@Nullable UUID owner, String name, VirtualEntry entry) {
            if (entry instanceof VirtualChest chest && chest.getSlots() != VirtualChest.DEFAULT_SIZE) {
                throw new IllegalArgumentException("Ender item channel must have 9 slots, got " + chest.getSlots());
            }
            applyColorFromNameIfDefault(name, entry);
            if (VirtualEntry.isDisabledColor(entry.getColor())) {
                throw new IllegalArgumentException("Disabled color cannot be registered for channel: " + name);
            }
            VirtualRegistryMap map = registries.computeIfAbsent(owner, k -> new VirtualRegistryMap());
            VirtualEntry previous = map.getEntry(entry.getType(), name);
            if (previous != null && previous != entry) {
                previous.invalidate();
            }
            if (entry.getEntryId() == 0L) {
                entry.assignEntryId(nextEntryId++);
            }
            entry.setContentChangeListener(this::markContentDirty);
            entry.setMetadataChangeListener(this::markMetadataDirty);
            map.addEntry(name, entry);
            markMetadataDirty();
        }

        @NotNull
        <T extends VirtualEntry> T getOrCreateEntry(@Nullable UUID owner, EntryTypes<T> type, String name) {
            T existing = getEntry(owner, type, name);
            if (existing != null) {
                return existing;
            }
            T created = type.createInstance();
            applyColorFromNameIfDefault(name, created);
            addEntry(owner, name, created);
            return created;
        }

        <T extends VirtualEntry> boolean tryDeleteEntry(@Nullable UUID owner, EntryTypes<T> type, String name,
                                                        Predicate<T> shouldDelete) {
            T entry = getEntry(owner, type, name);
            if (entry == null || !shouldDelete.test(entry)) {
                return false;
            }
            VirtualRegistryMap map = registries.get(owner);
            if (map == null) return false;
            VirtualEntry removed = map.deleteEntry(type, name);
            if (removed == null) return false;
            removed.invalidate();
            if (map.isEmpty()) {
                registries.remove(owner);
            }
            markMetadataDirty();
            return true;
        }

        Set<String> getEntryNames(@Nullable UUID owner, EntryTypes<?> type) {
            VirtualRegistryMap map = registries.get(owner);
            return map == null ? Collections.emptySet() : map.getEntryNames(type);
        }

        DescriptionEditResult updateDescription(@Nullable UUID owner, EntryTypes<?> type, String name,
                                                long expectedEntryId, int expectedRevision,
                                                @NotNull String newDescription) {
            VirtualEntry entry = getEntry(owner, type, name);
            if (entry == null || entry.isInvalidated() || entry.getEntryId() != expectedEntryId) {
                return DescriptionEditResult.notFound();
            }
            if (entry.getDescriptionRevision() != expectedRevision) {
                return DescriptionEditResult.conflict(entry.getDescription(), entry.getDescriptionRevision());
            }
            if (entry.getDescription().equals(newDescription)) {
                return DescriptionEditResult.unchanged(entry.getDescription(), entry.getDescriptionRevision());
            }
            entry.setDescription(newDescription);
            return DescriptionEditResult.updated(entry.getDescription(), entry.getDescriptionRevision());
        }

        private static void applyColorFromNameIfDefault(String name, VirtualEntry entry) {
            int sep = name.lastIndexOf('#');
            if (sep >= 0) {
                String suffix = name.substring(sep + 1);
                if (VirtualEntry.isValidHexColor(suffix)) {
                    entry.setColor(VirtualEntry.parseColorStrict(suffix));
                }
            }
        }

        private void markMetadataDirty() {
            this.metadataRevision++;
            if (this.firstUnsavedMetadataTick < 0L) {
                this.firstUnsavedMetadataTick = this.tickCount;
            }
            this.lastMetadataChangeTick = this.tickCount;
        }

        private void markContentDirty() {
            this.contentRevision++;
            if (this.firstUnsavedContentTick < 0L) {
                this.firstUnsavedContentTick = this.tickCount;
            }
        }

        void onServerTick() {
            this.tickCount++;
            boolean pendingFlush;
            boolean retryDue;
            boolean hasDirty;
            synchronized (ioLock) {
                hasDirty = this.metadataRevision > this.savedMetadataRevision ||
                        this.contentRevision > this.savedContentRevision;
                pendingFlush = this.flushRequested && hasDirty;
                retryDue = this.lastWriteFailed && hasDirty && this.tickCount >= this.retryNotBeforeTick;
            }

            if (!hasDirty) {
                this.firstUnsavedMetadataTick = -1L;
                this.lastMetadataChangeTick = -1L;
                this.firstUnsavedContentTick = -1L;
                synchronized (ioLock) {
                    this.flushRequested = false;
                }
                return;
            }

            if (pendingFlush || retryDue) {
                submitSnapshotIfIdle(false);
                return;
            }

            boolean intervalReady = this.tickCount - this.lastSaveSubmitTick >= MIN_SUBMIT_INTERVAL_TICKS;
            boolean metadataDue = intervalReady && this.firstUnsavedMetadataTick >= 0L && (
                    this.tickCount - this.lastMetadataChangeTick >= METADATA_DEBOUNCE_TICKS ||
                            this.tickCount - this.firstUnsavedMetadataTick >= METADATA_MAX_WAIT_TICKS);
            boolean contentDue = intervalReady && this.firstUnsavedContentTick >= 0L &&
                    (this.tickCount - this.firstUnsavedContentTick >= CONTENT_MAX_WAIT_TICKS);

            if (metadataDue || contentDue) {
                submitSnapshotIfIdle(false);
            }
        }

        void onWorldSave() {
            boolean onMainThread = this.testSession ||
                    (this.server != null && this.server.isCallingFromMinecraftThread());
            requestWorldSave(onMainThread);
        }

        void requestWorldSave(boolean onMainThread) {
            synchronized (ioLock) {
                if (this.metadataRevision <= this.savedMetadataRevision &&
                        this.contentRevision <= this.savedContentRevision) {
                    return;
                }
                this.flushRequested = true;
                this.flushTargetMetaRev = Math.max(this.flushTargetMetaRev, this.metadataRevision);
                this.flushTargetContentRev = Math.max(this.flushTargetContentRev, this.contentRevision);
            }
            if (onMainThread) {
                submitSnapshotIfIdle(false);
            }
        }

        void onServerStopping() {
            synchronized (ioLock) {
                if (this.metadataRevision > this.savedMetadataRevision ||
                        this.contentRevision > this.savedContentRevision) {
                    this.flushRequested = true;
                    this.flushTargetMetaRev = Math.max(this.flushTargetMetaRev, this.metadataRevision);
                    this.flushTargetContentRev = Math.max(this.flushTargetContentRev, this.contentRevision);
                }
            }
            submitSnapshotIfIdle(true);
        }

        private boolean hasUnsavedChanges() {
            synchronized (ioLock) {
                return this.metadataRevision > this.savedMetadataRevision ||
                        this.contentRevision > this.savedContentRevision;
            }
        }

        private boolean submitSnapshotIfIdle(boolean ignoreBackoff) {
            if (this.store == null || this.corrupted) {
                return false;
            }
            final long snapMeta;
            final long snapContent;
            synchronized (ioLock) {
                if (this.shutdown || this.writeInFlight) {
                    return false;
                }
                if (this.metadataRevision <= this.savedMetadataRevision &&
                        this.contentRevision <= this.savedContentRevision) {
                    this.flushRequested = false;
                    return false;
                }
                if (!ignoreBackoff && this.tickCount < this.retryNotBeforeTick) {
                    return false;
                }
                snapMeta = this.metadataRevision;
                snapContent = this.contentRevision;
            }

            final byte[] uncompressedNbt;
            try {
                uncompressedNbt = AtomicRegistryStore.serializeRootUncompressed(this.registries);
            } catch (IOException e) {
                GTLog.logger.error("Failed to serialize VirtualEnderRegistry snapshot", e);
                recordWriteFailure();
                return false;
            }

            synchronized (ioLock) {
                if (this.shutdown || this.writeInFlight) {
                    return false;
                }
                this.writeInFlight = true;
                this.lastSaveSubmitTick = this.tickCount;
                this.firstUnsavedMetadataTick = -1L;
                this.lastMetadataChangeTick = -1L;
                this.firstUnsavedContentTick = -1L;
                if (snapMeta >= this.flushTargetMetaRev && snapContent >= this.flushTargetContentRev) {
                    this.flushRequested = false;
                }
                this.writeSubmitCount++;
                this.inFlightFuture = this.store.submit(() -> executeWrite(uncompressedNbt, snapMeta, snapContent));
            }
            return true;
        }

        private void executeWrite(byte[] uncompressedNbt, long snapMeta, long snapContent) {
            boolean completed = false;
            try {
                this.store.writeNextGeneration(uncompressedNbt);
                synchronized (ioLock) {
                    this.savedMetadataRevision = Math.max(this.savedMetadataRevision, snapMeta);
                    this.savedContentRevision = Math.max(this.savedContentRevision, snapContent);
                    this.lastWriteFailed = false;
                    this.consecutiveFailures = 0;
                    this.retryNotBeforeTick = 0L;
                    this.writeInFlight = false;
                    this.inFlightFuture = null;
                }
                completed = true;
            } catch (IOException e) {
                GTLog.logger.error("Failed to persist VirtualEnderRegistry snapshot", e);
                recordWriteFailure();
                completed = true;
            } finally {
                if (!completed) {
                    recordWriteFailure();
                }
            }
        }

        private void recordWriteFailure() {
            synchronized (ioLock) {
                this.lastWriteFailed = true;
                this.consecutiveFailures++;
                long shift = Math.min(this.consecutiveFailures - 1, 4);
                long backoff = Math.min(1200L, 100L << shift);
                this.retryNotBeforeTick = this.tickCount + backoff;
                this.writeInFlight = false;
                this.inFlightFuture = null;
            }
        }

        boolean awaitInFlight() {
            Future<?> pending;
            synchronized (ioLock) {
                pending = this.inFlightFuture;
            }
            if (pending == null) return true;
            try {
                pending.get(IO_WAIT_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                return true;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                GTLog.logger.error("Interrupted waiting for VirtualEnderRegistry write task", e);
                return false;
            } catch (ExecutionException | TimeoutException e) {
                GTLog.logger.error("Error waiting for VirtualEnderRegistry write task", e);
                return false;
            }
        }

        void flushAndShutdown() {
            if (this.store != null) {
                boolean drained = awaitInFlight();
                if (drained && !this.corrupted && hasUnsavedChanges()) {
                    if (submitSnapshotIfIdle(true)) {
                        awaitInFlight();
                    }
                }
                synchronized (ioLock) {
                    this.shutdown = true;
                }
                this.store.shutdown(IO_WAIT_TIMEOUT_SECONDS);
                if (!this.corrupted && hasUnsavedChanges()) {
                    GTLog.logger.error("VirtualEnderRegistry closed with unsaved changes (meta={}/{}, content={}/{})",
                            this.savedMetadataRevision, this.metadataRevision,
                            this.savedContentRevision, this.contentRevision);
                }
            } else {
                synchronized (ioLock) {
                    this.shutdown = true;
                }
            }
            for (VirtualRegistryMap map : this.registries.values()) {
                map.invalidateAll();
            }
            this.registries.clear();
        }
    }
}
