package gregtech.common.items.behaviors.monitorplugin;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.gui.IUIHolder;
import gregtech.api.gui.widgets.TextFieldWidget;
import gregtech.api.items.behavior.MonitorPluginBaseBehavior;
import gregtech.api.util.GTLog;
import gregtech.client.utils.RenderUtil;
import gregtech.common.gui.widget.WidgetARGB;
import gregtech.common.gui.widget.monitor.WidgetPluginConfig;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.math.RayTraceResult;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.Arrays;
import java.util.Objects;

public class TextPluginBehavior extends MonitorPluginBaseBehavior {

    private static final int DEFAULT_LINE_COUNT = 16;
    private static final int MAX_LINE_COUNT = 256;
    private static final int MIN_BYTES_PER_LINE = 5;

    public String[] texts;
    public int[] colors;

    public void setText(int line, String text, int color) {
        if (texts == null || colors == null || !MonitorPluginMath.isValidTextLine(line, texts.length) ||
                !MonitorPluginMath.isValidTextLine(line, colors.length)) {
            return;
        }
        String safeText = text == null ? "" : text;
        if (Objects.equals(texts[line], safeText) && colors[line] == color) return;
        this.texts[line] = safeText;
        this.colors[line] = color;
        writePluginData(GregtechDataCodes.UPDATE_PLUGIN_CONFIG, packetBuffer -> {
            packetBuffer.writeInt(texts.length);
            for (int i = 0; i < texts.length; i++) {
                packetBuffer.writeString(texts[i] == null ? "" : texts[i]);
                packetBuffer.writeInt(colors[i]);
            }
        });
        markAsDirty();
    }

    @Override
    public void readPluginData(int id, PacketBuffer buf) {
        if (id == GregtechDataCodes.UPDATE_PLUGIN_CONFIG) {
            if (buf.readableBytes() < Integer.BYTES) {
                return;
            }
            int count = buf.readInt();
            if (count > MAX_LINE_COUNT ||
                    !MonitorPluginMath.isValidPacketArrayLength(count, buf.readableBytes(), MIN_BYTES_PER_LINE)) {
                GTLog.logger.error("Rejected invalid text plugin line count {} ({} bytes readable)",
                        count, buf.readableBytes());
                return;
            }
            String[] nextTexts = new String[count];
            int[] nextColors = new int[count];
            for (int i = 0; i < count; i++) {
                nextTexts[i] = buf.readString(100);
                nextColors[i] = buf.readInt();
            }
            texts = nextTexts;
            colors = nextColors;
        }
    }

    @Override
    public MonitorPluginBaseBehavior createPlugin() {
        TextPluginBehavior plugin = new TextPluginBehavior();
        plugin.texts = new String[DEFAULT_LINE_COUNT];
        plugin.colors = new int[DEFAULT_LINE_COUNT];
        Arrays.fill(plugin.texts, "");
        Arrays.fill(plugin.colors, 0XFFFFFFFF);
        return plugin;
    }

    @Override
    public void writeToNBT(NBTTagCompound data) {
        super.writeToNBT(data);
        if (texts == null || colors == null) {
            return;
        }
        for (int i = 0; i < texts.length; i++) {
            data.setString("t" + i, texts[i] == null ? "" : texts[i]);
        }
        data.setIntArray("color", colors);
    }

    @Override
    public void readFromNBT(NBTTagCompound data) {
        super.readFromNBT(data);
        if (texts == null) {
            texts = new String[DEFAULT_LINE_COUNT];
        }
        for (int i = 0; i < texts.length; i++) {
            texts[i] = data.hasKey("t" + i) ? data.getString("t" + i) : "";
        }
        int[] nextColors = new int[texts.length];
        Arrays.fill(nextColors, 0XFFFFFFFF);
        if (data.hasKey("color")) {
            int[] saved = data.getIntArray("color");
            System.arraycopy(saved, 0, nextColors, 0, Math.min(saved.length, nextColors.length));
        }
        colors = nextColors;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void renderPlugin(float partialTicks, RayTraceResult rayTraceResult) {
        if (texts == null || colors == null) {
            return;
        }
        int count = Math.min(texts.length, colors.length);
        for (int i = 0; i < count; i++) {
            RenderUtil.renderText(-0.5f, -0.4625f + i / 16f, 0.002f, 1 / 128f, colors[i], texts[i], false);
        }
    }

    @Override
    public boolean hasUI() {
        return true;
    }

    @Override
    public WidgetPluginConfig customUI(WidgetPluginConfig widgets, IUIHolder holder, EntityPlayer entityPlayer) {
        widgets.setSize(260, 210);
        for (int i = 0; i < texts.length; i++) {
            int finalI = i;
            widgets.addWidget(new TextFieldWidget(25, 25 + i * 10, 100, 10, true, () -> this.texts[finalI],
                    (text) -> setText(finalI, text, this.colors[finalI])).setValidator((data) -> true));
            widgets.addWidget(new WidgetARGB(135, 25 + i * 10, 10, colors[i],
                    color -> setText(finalI, this.texts[finalI], color)));
        }
        return widgets;
    }
}
