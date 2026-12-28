package gregtech.common.mui.monitor;

import gregtech.api.util.world.ChunkUnloadChecks;
import gregtech.client.renderer.monitor.MonitorScreenRenderer;
import gregtech.common.metatileentities.multi.electric.centralmonitor.MetaTileEntityCentralMonitor;
import gregtech.common.metatileentities.multi.electric.centralmonitor.MetaTileEntityMonitorScreen;
import gregtech.common.mui.widget.ScrollableTextWidget;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.PacketBuffer;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.drawable.GuiDraw;
import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.screen.viewport.GuiContext;
import com.cleanroommc.modularui.utils.Platform;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.SyncHandler;
import com.cleanroommc.modularui.widget.ParentWidget;
import com.cleanroommc.modularui.widgets.ButtonWidget;

public final class CentralMonitorGridSync extends SyncHandler {

    private static final int SNAPSHOT = 0;
    private static final int OPEN = 1;

    private final MetaTileEntityCentralMonitor monitor;
    private final CentralMonitorGrid grid = new CentralMonitorGrid();

    private CentralMonitorGridSync(MetaTileEntityCentralMonitor monitor) {
        this.monitor = monitor;
    }

    public static void attach(MetaTileEntityCentralMonitor monitor, ParentWidget<?> parent, PanelSyncManager manager) {
        CentralMonitorGridSync sync = new CentralMonitorGridSync(monitor);
        manager.syncValue("central_monitor_grid", sync);
        for (IWidget child : parent.getChildren()) {
            if (child instanceof ScrollableTextWidget text) text.setEnabledIf(widget -> !sync.grid.active());
        }
        ButtonWidget<?> grid = new ButtonWidget<>().pos(5, 5)
                .size(CentralMonitorGrid.VIEW_WIDTH, CentralMonitorGrid.VIEW_HEIGHT)
                .disableThemeBackground(true).disableHoverThemeBackground(true)
                .setEnabledIf(widget -> sync.grid.active());
        if (manager.isClient()) sync.bindClient(grid);
        parent.child(grid);
    }

    @SideOnly(Side.CLIENT)
    private void bindClient(ButtonWidget<?> view) {
        view.overlay((context, x, y, w, h, theme) -> draw(context, view.isHovering()));
        view.onMousePressed(button -> (button == 0 || button == 1) && open(view.getContext()));
    }

    @SideOnly(Side.CLIENT)
    private void draw(GuiContext context, boolean hovering) {
        if (!grid.active()) return;
        int size = grid.cellSize();
        int hovered = hovering ? grid.cellAt(context.getMouseX(), context.getMouseY()) : -1;
        for (int i = 0; i < grid.size(); i++) {
            int x = grid.left() + grid.column(i) * size;
            int y = grid.top() + grid.row(i) * size;
            GuiDraw.drawRect(x, y, size - 1, size - 1, grid.occupied(i) ? 0xFF637482 : 0xFF181E24);
            if (!grid.occupied(i)) continue;
            GuiDraw.drawRect(x + 1, y + 1, size - 3, size - 3, grid.color(i));
        }
        if (grid.occupied(hovered)) {
            int x = grid.left() + grid.column(hovered) * size;
            int y = grid.top() + grid.row(hovered) * size;
            GuiDraw.drawRect(x, y, size - 1, size - 1, 0x65FFFFFF);
            MetaTileEntityMonitorScreen screen = currentScreen(hovered);
            if (screen != null) {
                MonitorScreenRenderer.preview(screen, x + 1, y + 1, size - 3, context);
            }
        }
        Platform.setupDrawTex();
    }

    @SideOnly(Side.CLIENT)
    private boolean open(GuiContext context) {
        int cell = grid.cellAt(context.getMouseX(), context.getMouseY());
        if (!isValid() || !grid.occupied(cell)) return false;
        syncToServer(OPEN, buf -> {
            buf.writeLong(grid.generation());
            buf.writeByte(cell);
        });
        return true;
    }

    @Override
    public void detectAndSendChanges(boolean init) {
        boolean formed = monitor.isStructureFormed();
        boolean changed = grid.resize(formed ? monitor.width : 0, formed ? monitor.height : 0,
                monitor.isActive(), monitor.getScreenGeneration());
        for (int i = 0; i < grid.size(); i++) {
            MetaTileEntityMonitorScreen screen = currentScreen(i);
            changed |= grid.set(i, screen != null, screen == null ? 0 : screen.frameColor);
        }
        if (init || changed) syncToClient(SNAPSHOT, grid::write);
    }

    private MetaTileEntityMonitorScreen currentScreen(int index) {
        MetaTileEntityMonitorScreen screen = CentralMonitorGrid.cell(monitor.screens,
                grid.column(index), grid.row(index));
        World world = monitor.getWorld();
        if (screen == null || !screen.isValid() || screen.getWorld() != world ||
                !ChunkUnloadChecks.isBlockActiveAndLoaded(world, screen.getPos()) ||
                world.getTileEntity(screen.getPos()) != screen.getHolder()) return null;
        return screen;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void readOnClient(int id, PacketBuffer buf) {
        if (id == SNAPSHOT) grid.read(buf);
    }

    @Override
    public void readOnServer(int id, PacketBuffer buf) {
        if (id != OPEN || !isValid() || buf.readableBytes() != 9) return;
        PanelSyncManager manager = getSyncManager();
        ModularContainer container = manager.getContainer();
        if (manager.isClient() || container == null) return;
        if (!(manager.getPlayer() instanceof EntityPlayerMP player) || player.openContainer != container ||
                !container.canInteractWith(player)) return;
        long generation = buf.readLong();
        int cell = buf.readUnsignedByte();
        if (!monitor.isActive() || generation != monitor.getScreenGeneration() ||
                !grid.accepts(cell, generation, monitor.width, monitor.height)) return;
        MetaTileEntityMonitorScreen screen = currentScreen(cell);
        if (screen == null || screen.peekActiveController() != monitor ||
                screen.getX() != grid.column(cell) || screen.getY() != grid.row(cell)) return;
        if (player.getServerWorld().getPlayerChunkMap().isPlayerWatchingChunk(player,
                screen.getPos().getX() >> 4, screen.getPos().getZ() >> 4) && screen.canEditScreen(player)) {
            screen.tryOpenMachineUI(player);
        }
    }
}
