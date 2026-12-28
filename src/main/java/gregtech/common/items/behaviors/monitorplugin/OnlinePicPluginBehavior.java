package gregtech.common.items.behaviors.monitorplugin;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.items.behavior.MonitorPluginBaseBehavior;
import gregtech.client.renderer.monitor.picture.OnlinePicture;
import gregtech.common.mui.monitor.PluginEditor;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.math.RayTraceResult;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.Objects;

public class OnlinePicPluginBehavior extends MonitorPluginBaseBehavior {

    public String url = "";
    public float scaleX = 1.0F;
    public float scaleY = 1.0F;
    public float rotation;
    public boolean flippedX;
    public boolean flippedY;

    @SideOnly(Side.CLIENT)
    private OnlinePicture picture;

    private static boolean validScale(float value) {
        return value >= 0 && value <= 1;
    }

    private static boolean validRotation(float value) {
        return value >= -180 && value <= 180;
    }

    public void setConfig(String url, float rotation, float scaleX, float scaleY, boolean flippedX, boolean flippedY) {
        if (url == null || url.length() > 200 || !validRotation(rotation) || !validScale(scaleX) || !validScale(scaleY)) {
            return;
        }
        if (Objects.equals(this.url, url) && this.rotation == rotation && this.scaleX == scaleX &&
                this.scaleY == scaleY && this.flippedX == flippedX && this.flippedY == flippedY)
            return;
        this.url = url;
        this.rotation = rotation;
        this.scaleX = scaleX;
        this.scaleY = scaleY;
        this.flippedX = flippedX;
        this.flippedY = flippedY;
        writePluginData(GregtechDataCodes.UPDATE_PLUGIN_CONFIG, packetBuffer -> {
            packetBuffer.writeString(url);
            packetBuffer.writeFloat(rotation);
            packetBuffer.writeFloat(scaleX);
            packetBuffer.writeFloat(scaleY);
            packetBuffer.writeBoolean(flippedX);
            packetBuffer.writeBoolean(flippedY);
        });
        markAsDirty();
    }

    @Override
    public void readPluginData(int id, PacketBuffer buf) {
        if (id == GregtechDataCodes.UPDATE_PLUGIN_CONFIG) {
            String _url = buf.readString(200);
            float newRotation = buf.readFloat();
            float newScaleX = buf.readFloat();
            float newScaleY = buf.readFloat();
            boolean newFlippedX = buf.readBoolean();
            boolean newFlippedY = buf.readBoolean();
            if (!Objects.equals(this.url, _url)) {
                this.url = _url;
                if (this.screen != null && this.screen.getWorld() != null && this.screen.getWorld().isRemote) {
                    releaseClientResources();
                }
            }
            if (validRotation(newRotation)) this.rotation = newRotation;
            if (validScale(newScaleX)) this.scaleX = newScaleX;
            if (validScale(newScaleY)) this.scaleY = newScaleY;
            this.flippedX = newFlippedX;
            this.flippedY = newFlippedY;
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound data) {
        super.writeToNBT(data);
        data.setString("url", url == null || url.length() > 200 ? "" : url);
        data.setFloat("rotation", rotation);
        data.setFloat("scaleX", scaleX);
        data.setFloat("scaleY", scaleY);
        data.setBoolean("flippedX", flippedX);
        data.setBoolean("flippedY", flippedY);
    }

    @Override
    public void readFromNBT(NBTTagCompound data) {
        super.readFromNBT(data);
        String savedUrl = data.getString("url");
        this.url = savedUrl.length() <= 200 ? savedUrl : "";
        float rawRot = data.hasKey("rotation") ? data.getFloat("rotation") : 0;
        float rawScaleX = data.hasKey("scaleX") ? data.getFloat("scaleX") : 1;
        float rawScaleY = data.hasKey("scaleY") ? data.getFloat("scaleY") : 1;
        this.rotation = validRotation(rawRot) ? rawRot : 0;
        this.scaleX = validScale(rawScaleX) ? rawScaleX : 1;
        this.scaleY = validScale(rawScaleY) ? rawScaleY : 1;
        this.flippedX = data.hasKey("flippedX") && data.getBoolean("flippedX");
        this.flippedY = data.hasKey("flippedY") && data.getBoolean("flippedY");
    }

    @Override
    public MonitorPluginBaseBehavior createPlugin() {
        return new OnlinePicPluginBehavior();
    }

    @Override
    public void buildConfig(PluginEditor editor) {
        editor.url(url, value -> setConfig(value, rotation, scaleX, scaleY, flippedX, flippedY));
        editor.slider(1, "monitor.gui.rotation", -180, 180, 1, () -> rotation,
                value -> setConfig(url, (float) value, scaleX, scaleY, flippedX, flippedY));
        editor.slider(2, "monitor.gui.scale_x", 0, 1, 0.05, () -> scaleX,
                value -> setConfig(url, rotation, (float) value, scaleY, flippedX, flippedY));
        editor.slider(3, "monitor.gui.scale_y", 0, 1, 0.05, () -> scaleY,
                value -> setConfig(url, rotation, scaleX, (float) value, flippedX, flippedY));
        editor.toggle(4, "monitor.gui.flip_x", () -> flippedX,
                value -> setConfig(url, rotation, scaleX, scaleY, value, flippedY));
        editor.toggle(5, "monitor.gui.flip_y", () -> flippedY,
                value -> setConfig(url, rotation, scaleX, scaleY, flippedX, value));
    }

    @Override
    public void applyConfig(int field, PacketBuffer buffer) {
        if (field == 0) {
            String value = readConfigText(buffer, 200);
            if (value != null) setConfig(value, rotation, scaleX, scaleY, flippedX, flippedY);
        } else if (field >= 1 && field <= 3 && buffer.readableBytes() == Float.BYTES) {
            float value = buffer.readFloat();
            setConfig(url, field == 1 ? value : rotation, field == 2 ? value : scaleX, field == 3 ? value : scaleY,
                    flippedX, flippedY);
        } else if ((field == 4 || field == 5) && buffer.readableBytes() == 1) {
            int value = buffer.readUnsignedByte();
            if (value > 1) return;
            setConfig(url, rotation, scaleX, scaleY, field == 4 ? value == 1 : flippedX,
                    field == 5 ? value == 1 : flippedY);
        }
    }

    @Override
    public void update() {
        if (screen != null && screen.getWorld() != null && screen.getWorld().isRemote) tickPicture();
    }

    @SideOnly(Side.CLIENT)
    private void tickPicture() {
        if (picture != null) picture.tick();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderPlugin(float partialTicks, RayTraceResult rayTraceResult) {
        if (picture == null) picture = new OnlinePicture();
        picture.render(url, rotation, scaleX, scaleY, flippedX, flippedY);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void releaseClientResources() {
        if (picture != null) picture.close();
        picture = null;
    }
}
