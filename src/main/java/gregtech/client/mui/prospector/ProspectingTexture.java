package gregtech.client.mui.prospector;

import gregtech.common.mui.prospector.ProspectorGrid;
import gregtech.common.mui.prospector.ProspectorMode;
import gregtech.common.mui.prospector.ProspectorResults;
import gregtech.core.network.packets.PacketProspecting;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.cleanroommc.modularui.drawable.GuiDraw;
import com.cleanroommc.modularui.utils.Platform;

import java.util.Map;

import static gregtech.common.mui.prospector.ProspectorGrid.VIEWPORT;

@SideOnly(Side.CLIENT)
final class ProspectingTexture {

    private final ProspectorResults results;
    private final ProspectorGrid grid;
    private final Map<String, ProspectorResource> resources;
    private DynamicTexture image;
    private boolean dirty;
    private boolean dark;

    ProspectingTexture(ProspectorResults results, Map<String, ProspectorResource> resources) {
        this.results = results;
        this.grid = results.grid;
        this.resources = resources;
    }

    void dispose() {
        if (image != null) image.deleteGlTexture();
        image = null;
    }

    void refresh(boolean dark) {
        this.dark = dark;
        for (int i = 0; i < grid.side * grid.side; i++) update(i);
    }

    void update(int index) {
        if (image == null) return;
        PacketProspecting packet = results.chunk(index);
        int baseX = index % grid.side * 16;
        int baseZ = index / grid.side * 16;
        int background = packet == null ? (dark ? 0x555D66 : 0x626973) : (dark ? 0x181D24 : 0xFAFAFA);
        int fill = background;
        if (packet != null && results.mode.isChunkMode() && packet.map[0][0] != null) {
            String key = packet.map[0][0].get(1);
            if (results.matches(key)) {
                if (results.mode == ProspectorMode.POLLUTION) {
                    int flux = Integer.parseInt(key);
                    if (flux > 0) fill = pollutionColor(background, flux);
                } else {
                    fill = resources.get(key).color;
                }
            }
        }
        int[] data = image.getTextureData();
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int rgb = fill;
                if (packet != null && results.mode.isOreMode() && packet.map[x][z] != null) {
                    for (String key : packet.map[x][z].values()) {
                        if (results.matches(key)) {
                            rgb = resources.get(key).color;
                            break;
                        }
                    }
                }
                if (x == 0 || z == 0) rgb = (rgb & 0xFEFEFE) >> 1;
                data[(baseZ + z) * grid.pixels + baseX + x] = 0xFF000000 | rgb;
            }
        }
        dirty = true;
    }

    private static int pollutionColor(int background, int flux) {
        int alpha = 24 + Math.min(19, flux) * 8;
        int shade = 256 - alpha;
        int red = ((background >> 16) * shade + 255 * alpha) >> 8;
        int green = ((background >> 8 & 255) * shade) >> 8;
        return red << 16 | green << 8 | (background & 255) * shade >> 8;
    }

    void draw(int hovered, int depth) {
        if (image == null) {
            image = new DynamicTexture(grid.pixels, grid.pixels);
            refresh(dark);
        }
        if (dirty) {
            image.updateDynamicTexture();
            dirty = false;
        }
        Platform.setupDrawTex(image.getGlTextureId());
        GlStateManager.color(1, 1, 1, 1);
        Gui.drawScaledCustomSizeModalRect(0, 0, 0, 0, grid.pixels, grid.pixels,
                VIEWPORT, VIEWPORT, grid.pixels, grid.pixels);

        float scale = (float) VIEWPORT / grid.pixels;
        if (results.mode == ProspectorMode.BEDROCK_FLUID) {
            for (int i = 0; i < grid.side * grid.side; i++) {
                PacketProspecting packet = results.chunk(i);
                if (packet == null || packet.map[0][0] == null) continue;
                String key = packet.map[0][0].get(1);
                if (results.matches(key)) {
                    GuiDraw.drawFluidTexture(resources.get(key).fluid, (i % grid.side * 16 + 1) * scale,
                            (i / grid.side * 16 + 1) * scale, 14 * scale, 14 * scale, depth);
                }
            }
        }
        GuiDraw.drawRect(grid.pixelX(grid.blockX) * scale, 0, 1, VIEWPORT, 0xD0FF3030);
        GuiDraw.drawRect(0, grid.pixelZ(grid.blockZ) * scale, VIEWPORT, 1, 0xD0FF3030);
        if (hovered >= 0) {
            GuiDraw.drawRect(hovered % grid.side * 16 * scale, hovered / grid.side * 16 * scale,
                    16 * scale, 16 * scale, 0x604CA8EC);
        }
        Platform.setupDrawTex();
        GlStateManager.color(1, 1, 1, 1);
    }
}
