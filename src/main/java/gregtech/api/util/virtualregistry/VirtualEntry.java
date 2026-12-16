package gregtech.api.util.virtualregistry;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.common.util.INBTSerializable;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;

public abstract class VirtualEntry implements INBTSerializable<NBTTagCompound> {

    public static final int DEFAULT_COLOR_INT = 0xFFFFFFFF;
    public static final String DEFAULT_COLOR = "FFFFFFFF";
    public static final int MAX_DESCRIPTION_LENGTH = 128;
    public static final int MAX_DESCRIPTION_UTF8_BYTES = 512;
    protected static final String COLOR_KEY = "color";
    protected static final String DESC_KEY = "description";

    private int color = DEFAULT_COLOR_INT;
    private String colorStr = DEFAULT_COLOR;
    private @NotNull String description = "";
    private long entryId;
    private int descriptionRevision;
    private boolean invalidated;
    private @Nullable Runnable contentChangeListener;
    private @Nullable Runnable metadataChangeListener;

    public abstract EntryTypes<? extends VirtualEntry> getType();

    public static String formatColor(int color) {
        return String.format(Locale.ROOT, "%08X", color);
    }

    public static boolean isDisabledColor(int color) {
        return color == DEFAULT_COLOR_INT;
    }

    public static boolean isDisabledColor(@Nullable String color) {
        return color != null && DEFAULT_COLOR.equalsIgnoreCase(color);
    }

    public static boolean isValidHexColor(@Nullable String color) {
        if (color == null || color.length() != 8) return false;
        for (int i = 0; i < 8; i++) {
            char c = color.charAt(i);
            boolean hex = (c >= '0' && c <= '9') || (c >= 'A' && c <= 'F') || (c >= 'a' && c <= 'f');
            if (!hex) return false;
        }
        return true;
    }

    public static boolean isCanonicalHexColor(@Nullable String color) {
        if (color == null || color.length() != 8) return false;
        for (int i = 0; i < 8; i++) {
            char c = color.charAt(i);
            boolean upperHex = (c >= '0' && c <= '9') || (c >= 'A' && c <= 'F');
            if (!upperHex) return false;
        }
        return true;
    }

    public static int parseColorStrict(@NotNull String color) {
        if (!isValidHexColor(color)) {
            throw new IllegalArgumentException("Color must be 8 hexadecimal digits: " + color);
        }
        return (int) Long.parseLong(color, 16);
    }

    public static boolean isDisabledChannelName(@Nullable String name) {
        if (name == null || name.isEmpty()) return true;
        if (isDisabledColor(name)) return true;
        int sep = name.lastIndexOf('#');
        return sep >= 0 && isDisabledColor(name.substring(sep + 1));
    }

    public static @Nullable String canonicalizeChannelName(@Nullable String name) {
        if (name == null || name.isEmpty()) return null;
        int sep = name.lastIndexOf('#');
        if (sep < 0) {
            return isDisabledColor(name) ? null : name;
        }
        String suffix = name.substring(sep + 1);
        if (!isValidHexColor(suffix)) {
            return null;
        }
        String upper = suffix.toUpperCase(Locale.ROOT);
        if (isDisabledColor(upper)) {
            return null;
        }
        return name.substring(0, sep + 1) + upper;
    }

    public static boolean isValidDescription(@Nullable String description) {
        if (description == null) return false;
        return description.length() <= MAX_DESCRIPTION_LENGTH &&
                description.getBytes(StandardCharsets.UTF_8).length <= MAX_DESCRIPTION_UTF8_BYTES;
    }

    public String getColorStr() {
        return colorStr;
    }

    public int getColor() {
        return this.color;
    }

    public void setColor(String color) {
        if (this.invalidated) return;
        this.color = parseColorFlexible(color);
        this.colorStr = formatColor(this.color);
    }

    public void setColor(int color) {
        if (this.invalidated) return;
        this.color = color;
        this.colorStr = formatColor(color);
    }

    private static int parseColorFlexible(String s) {
        if (s == null || s.isEmpty() || s.length() > 8) {
            throw new IllegalArgumentException("Invalid hexadecimal color: " + s);
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean hex = (c >= '0' && c <= '9') || (c >= 'A' && c <= 'F') || (c >= 'a' && c <= 'f');
            if (!hex) {
                throw new IllegalArgumentException("Invalid hexadecimal color: " + s);
            }
        }
        return (int) Long.parseLong(s, 16);
    }

    public @NotNull String getDescription() {
        return this.description;
    }

    public void setDescription(@NotNull String desc) {
        if (this.invalidated) return;
        String next = desc == null ? "" : desc;
        if (!isValidDescription(next)) {
            throw new IllegalArgumentException("Description exceeds limit");
        }
        if (!this.description.equals(next)) {
            this.description = next;
            this.descriptionRevision++;
            Runnable listener = this.metadataChangeListener;
            if (listener != null) {
                listener.run();
            }
        }
    }

    public long getEntryId() {
        return this.entryId;
    }

    void assignEntryId(long entryId) {
        this.entryId = entryId;
    }

    public int getDescriptionRevision() {
        return this.descriptionRevision;
    }

    public boolean isInvalidated() {
        return this.invalidated;
    }

    void invalidate() {
        this.invalidated = true;
        this.contentChangeListener = null;
        this.metadataChangeListener = null;
    }

    void setContentChangeListener(@Nullable Runnable listener) {
        this.contentChangeListener = listener;
    }

    void setMetadataChangeListener(@Nullable Runnable listener) {
        this.metadataChangeListener = listener;
    }

    protected void notifyContentChanged() {
        Runnable listener = this.contentChangeListener;
        if (!this.invalidated && listener != null) {
            listener.run();
        }
    }

    public boolean isEmpty() {
        return true;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        VirtualEntry other = (VirtualEntry) o;
        return this.getType() == other.getType() &&
                this.color == other.color;
    }

    @Override
    public int hashCode() {
        return 31 * Objects.hashCode(this.getType()) + this.color;
    }

    @Override
    public NBTTagCompound serializeNBT() {
        var tag = new NBTTagCompound();
        tag.setString(COLOR_KEY, this.colorStr);

        if (!this.description.isEmpty()) {
            tag.setString(DESC_KEY, this.description);
        }

        return tag;
    }

    @Override
    public void deserializeNBT(NBTTagCompound nbt) {
        if (this.invalidated) return;
        if (nbt.hasKey(COLOR_KEY, Constants.NBT.TAG_STRING)) {
            setColor(nbt.getString(COLOR_KEY));
        } else {
            setColor(DEFAULT_COLOR_INT);
        }

        if (nbt.hasKey(DESC_KEY, Constants.NBT.TAG_STRING)) {
            this.description = nbt.getString(DESC_KEY);
        } else {
            this.description = "";
        }
    }
}
