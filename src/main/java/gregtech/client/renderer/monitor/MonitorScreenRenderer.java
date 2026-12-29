package gregtech.client.renderer.monitor;

import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.client.utils.RenderUtil;
import gregtech.common.covers.CoverDigitalInterface;
import gregtech.common.metatileentities.multi.electric.centralmonitor.MetaTileEntityMonitorScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.cleanroommc.modularui.drawable.Stencil;
import com.cleanroommc.modularui.screen.viewport.GuiContext;
import com.cleanroommc.modularui.utils.Platform;

@SideOnly(Side.CLIENT)
public final class MonitorScreenRenderer {

    private MonitorScreenRenderer() {}

    public static void preview(MetaTileEntityMonitorScreen screen, int x, int y, int size, GuiContext context) {
        if (!screen.isActive()) return;
        Stencil.apply(x, y, size, size, context);
        Platform.setupDrawTex(true);
        GlStateManager.pushMatrix();
        try {
            GlStateManager.translate(x + size / 2.0, y + size / 2.0, 0);
            GlStateManager.scale(size, size, 1);
            render(screen, context.getPartialTicks(), null, true);
        } finally {
            GlStateManager.popMatrix();
            GlStateManager.color(1, 1, 1, 1);
            GlStateManager.enableTexture2D();
            Stencil.remove();
            Platform.setupDrawTex();
        }
    }

    public static void render(MetaTileEntityMonitorScreen screen, float partialTicks, RayTraceResult rayTraceResult,
                              boolean preview) {
        if (!preview) {
            GlStateManager.translate((screen.scale - 1) * 0.5, (screen.scale - 1) * 0.5, 0);
            GlStateManager.scale(screen.scale, screen.scale, 1);
        }

        if (screen.plugin != null) {
            screen.plugin.renderPlugin(partialTicks, rayTraceResult);
        }

        if (screen.coverTMP != null) {
            MultiblockControllerBase controller = screen.getController();
            if (controller == null) return;
            EnumFacing side = controller.getFrontFacing();
            boolean flag = true;
            if (!preview && screen.checkLookingAt(rayTraceResult) != null && screen.plugin == null &&
                    screen.mode != CoverDigitalInterface.MODE.PROXY) {
                if (screen.coverTMP.renderSneakingLookAt(rayTraceResult.getBlockPos(), side, screen.slot, partialTicks)) {
                    flag = false;
                }
            }
            if (screen.mode == CoverDigitalInterface.MODE.PROXY) return;
            if (flag) {
                screen.coverTMP.renderMode(screen.mode, screen.slot, partialTicks);

                TileEntity te = screen.coverTMP.getCoveredTE();
                if (te != null) {
                    ItemStack itemStack;
                    if (te instanceof IGregTechTileEntity) {
                        itemStack = ((IGregTechTileEntity) te).getMetaTileEntity().getStackForm();
                    } else {
                        BlockPos pos = te.getPos();
                        itemStack = te.getBlockType().getPickBlock(te.getWorld().getBlockState(pos),
                                new RayTraceResult(new Vec3d(0.5, 0.5, 0.5), screen.coverTMP.getCoveredFacing(), pos),
                                te.getWorld(), pos, Minecraft.getMinecraft().player);
                    }
                    String name = itemStack.getDisplayName();
                    RenderUtil.renderItemOverLay(-2.6f, -2.65f, 0.003f, 1 / 100f, itemStack);
                    RenderUtil.renderText(0, -3.5f / 16, 0, 1.0f / 200, 0XFFFFFFFF, name, true);
                }

            }
            RenderUtil.renderRect(-7f / 16, -7f / 16, 14f / 16, 0.01f, 0.003f, screen.frameColor);
            RenderUtil.renderRect(-7f / 16, -4f / 16 - 0.01f, 14f / 16, 0.01f, 0.003f, screen.frameColor);
            RenderUtil.renderRect(-7f / 16, -7f / 16 + 0.01f, 0.01f, 3f / 16 - 0.02f, 0.003f, screen.frameColor);
            RenderUtil.renderRect(7f / 16 - 0.01f, -7f / 16 + 0.01f, 0.01f, 3f / 16 - 0.02f, 0.003f, screen.frameColor);

            RenderUtil.renderRect(-7f / 16, -3f / 16, 14f / 16, 0.01f, 0.003f, screen.frameColor);
            RenderUtil.renderRect(-7f / 16, 7f / 16 - 0.01f, 14f / 16, 0.01f, 0.003f, screen.frameColor);
            RenderUtil.renderRect(-7f / 16, -3f / 16 + 0.01f, 0.01f, 10f / 16 - 0.02f, 0.003f, screen.frameColor);
            RenderUtil.renderRect(7f / 16 - 0.01f, -3f / 16 + 0.01f, 0.01f, 10f / 16 - 0.02f, 0.003f, screen.frameColor);
        }
    }
}
