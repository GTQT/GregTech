package gregtech.common.items.behaviors.monitorplugin;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.items.behavior.MonitorPluginBaseBehavior;
import gregtech.api.util.GTLog;
import gregtech.client.utils.RenderUtil;
import gregtech.common.mui.monitor.PluginEditor;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.math.RayTraceResult;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.Arrays;
import java.util.Objects;

public class TextPluginBehavior extends MonitorPluginBaseBehavior {

    private static final int DEFAULT_LINE_COUNT = 16;
    private static final int MAX_LENGTH = 100;
    private static final int MIN_BYTES_PER_LINE = 5;

    public String[] texts;
    public int[] colors;

    public void setText(int line, String text, int color) {
        if (texts == null || colors == null || !MonitorPluginMath.isValidTextLine(line, texts.length) ||
                !MonitorPluginMath.isValidTextLine(line, colors.length)) {
            return;
        }
        String safeText = text == null ? "" : text;
        if (safeText.length() > MAX_LENGTH || Objects.equals(texts[line], safeText) && colors[line] == color) return;
        this.texts[line] = safeText;
        this.colors[line] = color;
        writePluginData(GregtechDataCodes.UPDATE_PLUGIN_CONFIG, packetBuffer -> {
            packetBuffer.writeInt(texts.length);
            for (int i = 0; i < texts.length; i++) {
                packetBuffer.writeString(bounded(texts[i]));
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
            if (count > DEFAULT_LINE_COUNT ||
                    !MonitorPluginMath.isValidPacketArrayLength(count, buf.readableBytes(), MIN_BYTES_PER_LINE)) {
                GTLog.logger.error("Rejected invalid text plugin line count {} ({} bytes readable)",
                        count, buf.readableBytes());
                return;
            }
            String[] nextTexts = new String[count];
            int[] nextColors = new int[count];
            for (int i = 0; i < count; i++) {
                nextTexts[i] = buf.readString(MAX_LENGTH);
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
            data.setString("t" + i, bounded(texts[i]));
        }
        data.setIntArray("color", colors);
    }

    @Override
    public void readFromNBT(NBTTagCompound data) {
        super.readFromNBT(data);
        if (texts == null || texts.length != DEFAULT_LINE_COUNT) {
            texts = new String[DEFAULT_LINE_COUNT];
        }
        for (int i = 0; i < texts.length; i++) {
            texts[i] = bounded(data.getString("t" + i));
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
    public void buildConfig(PluginEditor editor) {
        for (int i = 0; i < DEFAULT_LINE_COUNT; i++) {
            int row = i;
            editor.line(row, MAX_LENGTH, () -> texts[row], text -> setText(row, text, colors[row]),
                    () -> colors[row], color -> setText(row, texts[row], color));
        }
    }

    @Override
    public void applyConfig(int field, PacketBuffer buffer) {
        if (field < 0 || field >= 2 * DEFAULT_LINE_COUNT) return;
        int row = field / 2;
        if (texts == null || colors == null || row >= texts.length || row >= colors.length) return;
        if ((field & 1) == 0) {
            String text = readConfigText(buffer, MAX_LENGTH);
            if (text != null) setText(row, text, colors[row]);
        } else if (buffer.readableBytes() == Integer.BYTES) {
            setText(row, texts[row], buffer.readInt());
        }
    }

    private static String bounded(String text) {
        if (text == null) return "";
        return text.length() <= MAX_LENGTH ? text : text.substring(0, MAX_LENGTH);
    }
}
