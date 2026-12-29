package gregtech.client.renderer.monitor;

import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.client.utils.RenderUtil;
import gregtech.common.metatileentities.multi.electric.centralmonitor.CentralMonitorHelper;
import gregtech.common.metatileentities.multi.electric.centralmonitor.MetaTileEntityCentralMonitor;
import gregtech.common.metatileentities.multi.electric.centralmonitor.MetaTileEntityMonitorScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class CentralMonitorRenderer {

    private CentralMonitorRenderer() {}

    public static void render(MetaTileEntityCentralMonitor monitor, double x, double y, double z, float partialTicks) {
        World world = monitor.getWorld();
        if (world == null || !monitor.isStructureFormed() || monitor.screens == null) return;
        int width = monitor.width;
        int height = monitor.height;
        RenderUtil.useStencil(() -> {
            GlStateManager.pushMatrix();
            try {
                RenderUtil.moveToFace(x, y, z, monitor.getFrontFacing());
                RenderUtil.rotateToFace(monitor.getFrontFacing(), monitor.getUpwardsFacing());
                // Anchor the mask at the far edge because local -X points toward structure RIGHT.
                RenderUtil.renderRect(-0.5f - width, -0.5f - (height - 2), width, height, 0.001f, 0xFF000000);
            } finally {
                GlStateManager.popMatrix();
            }
        }, () -> {
            if (monitor.isActive()) {
                RenderUtil.useLightMap(240, 240, () -> renderScreens(monitor, world, x, y, z, partialTicks));
            }
        }, true);
    }

    private static void renderScreens(MetaTileEntityCentralMonitor monitor, World world,
                                      double x, double y, double z, float partialTicks) {
        MetaTileEntityMonitorScreen[][] screens = monitor.screens;
        int width = monitor.width;
        int height = monitor.height;
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.player;
        RayTraceResult lookedAt = player == null || mc.playerController == null ? null :
                player.rayTrace(mc.playerController.getBlockReachDistance(), partialTicks);
        BlockPos origin = monitor.getPos();
        if (monitor.parts != null) {
            for (BlockPos pos : monitor.parts) {
                if (!world.isBlockLoaded(pos, false) || !(world.getTileEntity(pos) instanceof IGregTechTileEntity holder) ||
                        !(holder.getMetaTileEntity() instanceof MetaTileEntityMonitorScreen part) ||
                        part.getController() != monitor) continue;
                int column = part.getX();
                int row = part.getY();
                if (CentralMonitorHelper.isScreenCoordInBounds(column, row, width, height)) {
                    screens[column][row] = part;
                }
            }
        }
        for (int column = 0; column < width; column++) {
            for (int row = 0; row < height; row++) {
                MetaTileEntityMonitorScreen screen = screens[column][row];
                if (screen == null) continue;
                if (!screen.isValid() || !world.isBlockLoaded(screen.getPos(), false) ||
                        screen.getController() != monitor) {
                    screens[column][row] = null;
                    continue;
                }
                if (!screen.isActive()) continue;
                BlockPos pos = screen.getPos();
                GlStateManager.pushMatrix();
                try {
                    RenderUtil.moveToFace(x + pos.getX() - origin.getX(), y + pos.getY() - origin.getY(),
                            z + pos.getZ() - origin.getZ(), monitor.getFrontFacing());
                    RenderUtil.rotateToFace(monitor.getFrontFacing(), monitor.getUpwardsFacing());
                    screen.renderScreen(partialTicks, lookedAt);
                } finally {
                    GlStateManager.popMatrix();
                }
            }
        }
    }
}
