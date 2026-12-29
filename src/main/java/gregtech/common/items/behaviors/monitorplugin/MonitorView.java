package gregtech.common.items.behaviors.monitorplugin;

import net.minecraft.network.PacketBuffer;
import net.minecraft.util.math.BlockPos;

import io.netty.handler.codec.DecoderException;
import org.jetbrains.annotations.Nullable;

public final class MonitorView {

    public static final int WIDTH = 160;
    public static final int HEIGHT = 104;
    public static final int BUTTON_X = 8;
    public static final int BUTTON_Y = 78;
    public static final int BUTTON_WIDTH = 144;
    public static final int BUTTON_HEIGHT = 20;

    private static final int TITLE_LIMIT = 128;
    private static final int OPENABLE = 1;
    private static final int ACTIVE = 2;
    private static final int CONTROLLABLE = 4;
    private static final int ENABLED = 8;
    private static final int STATUS = 1;
    private static final int PROGRESS = 2;
    private static final int ENERGY = 4;
    private static final int ALL = STATUS | PROGRESS | ENERGY;

    public final long revision;
    public final @Nullable BlockPos pos;
    public final String title;
    public final int progress;
    public final int maxProgress;
    public final long energy;
    public final long capacity;
    private final int flags;

    static MonitorView unavailable(long revision) {
        return new MonitorView(revision, null, "", 0, 0, 0, 0, 0);
    }

    static MonitorView machine(long revision, BlockPos pos, String title, boolean openable, boolean active,
                               boolean controllable, boolean enabled, int progress, int maxProgress,
                               long energy, long capacity) {
        int flags = (openable ? OPENABLE : 0) | (active ? ACTIVE : 0) |
                (controllable ? CONTROLLABLE : 0) | (enabled ? ENABLED : 0);
        return new MonitorView(revision, pos, title, flags, progress, maxProgress, energy, capacity);
    }

    private MonitorView(long revision, @Nullable BlockPos pos, String title, int flags, int progress,
                        int maxProgress, long energy, long capacity) {
        this.revision = revision;
        this.pos = pos;
        this.title = title;
        this.flags = flags;
        this.progress = progress;
        this.maxProgress = maxProgress;
        this.energy = energy;
        this.capacity = capacity;
    }

    public boolean available() {
        return pos != null;
    }

    public boolean active() {
        return (flags & ACTIVE) != 0;
    }

    public boolean controllable() {
        return (flags & CONTROLLABLE) != 0;
    }

    public boolean enabled() {
        return (flags & ENABLED) != 0;
    }

    public boolean overButton(double x, double y) {
        int px = MonitorPluginMath.computeFakeGuiMouse(x, WIDTH, HEIGHT);
        int py = MonitorPluginMath.computeFakeGuiMouse(y, HEIGHT, WIDTH);
        return controllable() && px >= BUTTON_X && px < BUTTON_X + BUTTON_WIDTH &&
                py >= BUTTON_Y && py < BUTTON_Y + BUTTON_HEIGHT;
    }

    enum Action {
        OPEN, ENABLE, DISABLE;

        @Nullable
        static Action fromWire(int id) {
            return switch (id) {
                case 0 -> OPEN;
                case 1 -> ENABLE;
                case 2 -> DISABLE;
                default -> null;
            };
        }
    }

    @Nullable
    Action hit(boolean sneaking, boolean right, double x, double y) {
        if (!available() || !(x >= 0 && x < 1 && y * WIDTH >= (WIDTH - HEIGHT) / 2.0 &&
                y * WIDTH < (WIDTH + HEIGHT) / 2.0)) return null;
        if (!sneaking) return right && (flags & OPENABLE) != 0 ? Action.OPEN : null;
        return overButton(x, y) ? enabled() ? Action.DISABLE : Action.ENABLE : null;
    }

    boolean accepts(long expected, @Nullable Action requested, @Nullable Action hit, boolean spectator,
                    boolean inReach, boolean screenAllowed, boolean hostAllowed, boolean targetAllowed) {
        if (!available() || revision != expected || requested == null || requested != hit || spectator ||
                !inReach || !screenAllowed || !hostAllowed || !targetAllowed) return false;
        if (requested == Action.OPEN) return (flags & OPENABLE) != 0;
        return controllable() && enabled() == (requested == Action.DISABLE);
    }

    int changes(MonitorView previous) {
        if (revision != previous.revision) return ALL;
        int mask = flags != previous.flags ? STATUS : 0;
        if (progress != previous.progress || maxProgress != previous.maxProgress) mask |= PROGRESS;
        if (energy != previous.energy || capacity != previous.capacity) mask |= ENERGY;
        return mask;
    }

    void write(PacketBuffer buf, @Nullable MonitorView previous) {
        boolean full = previous == null || revision != previous.revision;
        buf.writeBoolean(full);
        buf.writeLong(revision);
        if (full) {
            buf.writeBoolean(available());
            if (!available()) return;
            buf.writeBlockPos(pos);
            buf.writeString(title.substring(0, Math.min(title.length(), TITLE_LIMIT)));
        }
        int mask = full ? ALL : changes(previous);
        buf.writeByte(mask);
        if ((mask & STATUS) != 0) buf.writeByte(flags);
        if ((mask & PROGRESS) != 0) {
            buf.writeInt(progress);
            buf.writeInt(maxProgress);
        }
        if ((mask & ENERGY) != 0) {
            buf.writeLong(energy);
            buf.writeLong(capacity);
        }
    }

    static MonitorView read(PacketBuffer buf, MonitorView previous) {
        boolean full = buf.readBoolean();
        long revision = buf.readLong();
        if (full && !buf.readBoolean()) return revision < previous.revision ? previous : unavailable(revision);
        BlockPos pos = full ? buf.readBlockPos() : previous.pos;
        String title = full ? buf.readString(TITLE_LIMIT) : previous.title;
        int mask = buf.readUnsignedByte();
        if (mask > ALL || (full && mask != ALL)) throw new DecoderException("Invalid monitor fields " + mask);
        int flags = (mask & STATUS) != 0 ? buf.readUnsignedByte() : previous.flags;
        int progress = (mask & PROGRESS) != 0 ? buf.readInt() : previous.progress;
        int maxProgress = (mask & PROGRESS) != 0 ? buf.readInt() : previous.maxProgress;
        long energy = (mask & ENERGY) != 0 ? buf.readLong() : previous.energy;
        long capacity = (mask & ENERGY) != 0 ? buf.readLong() : previous.capacity;
        if (revision < previous.revision || !full && revision != previous.revision) return previous;
        return new MonitorView(revision, pos, title, flags, progress, maxProgress, energy, capacity);
    }
}
