package gregtech.common.mui.monitor;

import gregtech.api.util.FacingPos;
import gregtech.common.covers.CoverDigitalInterface;
import gregtech.common.metatileentities.multi.electric.centralmonitor.MetaTileEntityCentralMonitor;
import gregtech.common.metatileentities.multi.electric.centralmonitor.MetaTileEntityMonitorScreen;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.SyncHandler;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

final class MonitorScreenSync extends SyncHandler {

    static final int ROWS = 4;
    private static final int COVERS = 0;
    private static final int PAGE = 1;
    private static final int SELECT = 2;
    private static final int CLEAR = 3;
    private static final int MODE = 4;
    private static final int SCALE = 5;
    private static final int SLOT = 6;
    private static final int COLOR = 7;
    private static final int BACK = 8;

    private final MetaTileEntityMonitorScreen screen;
    private List<FacingPos> visible = Collections.emptyList();
    private int page;
    private int pages = 1;
    private int ticks;

    MonitorScreenSync(MetaTileEntityMonitorScreen screen) {
        this.screen = screen;
    }

    FacingPos row(int index) {
        return index < visible.size() ? visible.get(index) : null;
    }

    String pageLabel() {
        return (page + 1) + "/" + pages;
    }

    @Override
    public void detectAndSendChanges(boolean init) {
        if ((init || ++ticks % 10 == 0) && screen.peekActiveController() instanceof MetaTileEntityCentralMonitor monitor) {
            publish(monitor, 0, init);
        }
    }

    private void publish(MetaTileEntityCentralMonitor monitor, int delta, boolean init) {
        List<FacingPos> covers = new ArrayList<>(monitor.getAllCovers());
        covers.removeIf(key -> !isProxy(key));
        covers.sort(Comparator.comparingLong((FacingPos key) -> key.getPos().toLong())
                .thenComparingInt(key -> key.getFacing().getIndex()));
        int count = Math.max(1, (covers.size() + ROWS - 1) / ROWS);
        int next = init ? Math.max(0, covers.indexOf(screen.coverPos)) / ROWS :
                Math.max(0, Math.min(count - 1, page + delta));
        List<FacingPos> rows = covers.subList(next * ROWS, Math.min(covers.size(), (next + 1) * ROWS));
        if (!init && pages == count && page == next && rows.equals(visible)) return;
        visible = new ArrayList<>(rows);
        pages = count;
        page = next;
        syncToClient(COVERS, buf -> {
            buf.writeInt(page).writeInt(pages).writeByte(visible.size());
            for (FacingPos key : visible) writeKey(buf, key);
        });
    }

    private boolean isProxy(FacingPos key) {
        CoverDigitalInterface cover = screen.getCoverFromPosSide(key);
        return cover != null && cover.isProxy();
    }

    static void writeKey(PacketBuffer buf, FacingPos key) {
        buf.writeBlockPos(key.getPos());
        buf.writeByte(key.getFacing().getIndex());
    }

    static FacingPos readKey(PacketBuffer buf) {
        if (buf.readableBytes() < 9) return null;
        BlockPos pos = buf.readBlockPos();
        int side = buf.readUnsignedByte();
        return side < 6 ? new FacingPos(pos, EnumFacing.byIndex(side)) : null;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void readOnClient(int id, PacketBuffer buf) {
        if (id != COVERS || buf.readableBytes() < 9) return;
        int next = buf.readInt();
        int count = buf.readInt();
        int size = buf.readUnsignedByte();
        if (next < 0 || next >= count || size > ROWS || buf.readableBytes() != size * 9) return;
        List<FacingPos> keys = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            FacingPos key = readKey(buf);
            if (key == null) return;
            keys.add(key);
        }
        page = next;
        pages = count;
        visible = keys;
    }

    @SideOnly(Side.CLIENT)
    void select(int index) {
        FacingPos key = row(index);
        if (key != null) syncToServer(SELECT, buf -> writeKey(buf, key));
    }

    @SideOnly(Side.CLIENT)
    void turn(int delta) {
        syncToServer(PAGE, buf -> buf.writeByte(delta));
    }

    @SideOnly(Side.CLIENT)
    void mode(CoverDigitalInterface.MODE mode) {
        syncToServer(MODE, buf -> buf.writeByte(mode.ordinal()));
    }

    @SideOnly(Side.CLIENT)
    void scale(int direction, boolean shift) {
        syncToServer(SCALE, buf -> buf.writeByte(direction * (shift ? 10 : 1)));
    }

    @SideOnly(Side.CLIENT)
    void slot(int delta) {
        syncToServer(SLOT, buf -> buf.writeByte(delta));
    }

    @SideOnly(Side.CLIENT)
    void color(int value) {
        syncToServer(COLOR, buf -> buf.writeInt(value));
    }

    @SideOnly(Side.CLIENT)
    void back() {
        syncToServer(BACK);
    }

    @SideOnly(Side.CLIENT)
    void clear() {
        syncToServer(CLEAR);
    }

    @Override
    public void readOnServer(int id, PacketBuffer buf) {
        if (!isValid()) return;
        PanelSyncManager manager = getSyncManager();
        EntityPlayer player = manager.getPlayer();
        if (manager.isClient() || player == null || player.openContainer != manager.getContainer() ||
                !manager.getContainer().canInteractWith(player) || !screen.canEditScreen(player) ||
                !(screen.peekActiveController() instanceof MetaTileEntityCentralMonitor monitor)) return;
        if (id == BACK && !buf.isReadable()) {
            monitor.tryOpenMachineUI(player);
        } else if (id == CLEAR && !buf.isReadable()) {
            screen.setMode(null, screen.mode);
        } else if (id == SELECT && buf.readableBytes() == 9) {
            FacingPos key = readKey(buf);
            if (key != null && visible.contains(key) && monitor.hasMonitorCover(key) && isProxy(key)) {
                screen.setMode(key.equals(screen.coverPos) ? null : key, screen.mode);
            }
        } else if (id == COLOR && buf.readableBytes() == Integer.BYTES) {
            screen.setConfig(screen.slot, screen.scale, buf.readInt());
        } else if (buf.readableBytes() == 1) {
            int value = buf.readByte();
            boolean step = Math.abs(value) == 1;
            if (id == MODE && value >= 0 && value < CoverDigitalInterface.MODE.VALUES.length) {
                screen.setMode(CoverDigitalInterface.MODE.VALUES[value]);
            } else if (id == PAGE && step) {
                publish(monitor, value, false);
            } else if (id == SLOT && step) {
                screen.setConfig(screen.slot + value, screen.scale, screen.frameColor);
            } else if (id == SCALE && (step || Math.abs(value) == 10)) {
                float scale = Math.max(10, Math.min(80, Math.round(screen.scale * 10) + value)) / 10f;
                screen.setConfig(screen.slot, scale, screen.frameColor);
            }
        }
    }
}
