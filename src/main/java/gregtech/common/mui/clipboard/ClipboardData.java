package gregtech.common.mui.clipboard;

import gregtech.common.items.behaviors.ItemBehaviorMath;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.Constants;

import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Objects;

public final class ClipboardData {

    public static final int MAX_PAGES = 25;
    public static final int TASK_COUNT = 8;
    public static final int TITLE_LIMIT = 25;
    public static final int TASK_LIMIT = 23;

    private ClipboardData() {}

    public static boolean initialize(ItemStack stack) {
        if (stack.isEmpty() || stack.hasTagCompound()) return false;
        NBTTagCompound root = new NBTTagCompound();
        root.setShort("PageIndex", (short) 0);
        root.setShort("TotalPages", (short) 0);
        NBTTagCompound blank = new NBTTagCompound();
        blank.setShort("ButStat", (short) 0);
        blank.setString("Title", "");
        for (int row = 0; row < TASK_COUNT; row++) blank.setString("Task" + row, "");
        for (int i = 0; i < MAX_PAGES; i++) root.setTag("Page" + i, blank.copy());
        stack.setTagCompound(root);
        return true;
    }

    public static int pageIndex(ItemStack stack) {
        NBTTagCompound root = stack.getTagCompound();
        return root == null ? 0 : ItemBehaviorMath.clampPage(root.getInteger("PageIndex"), 0, MAX_PAGES);
    }

    public static Page page(ItemStack stack) {
        int index = pageIndex(stack);
        NBTTagCompound data = stack.getSubCompound("Page" + index);
        String[] tasks = new String[TASK_COUNT];
        for (int row = 0; row < TASK_COUNT; row++) {
            tasks[row] = data == null ? "" : bounded(data.getString("Task" + row), TASK_LIMIT);
        }
        return new Page(index, data == null ? "" : bounded(data.getString("Title"), TITLE_LIMIT), tasks,
                data == null ? (short) 0 : data.getShort("ButStat"));
    }

    public static boolean setTitle(ItemStack stack, int expectedPage, String text) {
        return setText(stack, expectedPage, "Title", text, TITLE_LIMIT);
    }

    public static boolean setTask(ItemStack stack, int expectedPage, int row, String text) {
        return row >= 0 && row < TASK_COUNT && setText(stack, expectedPage, "Task" + row, text, TASK_LIMIT);
    }

    private static boolean setText(ItemStack stack, int expectedPage, String key, String text, int limit) {
        if (text == null || text.length() > limit || stack.isEmpty() || pageIndex(stack) != expectedPage) return false;
        String pageKey = "Page" + expectedPage;
        NBTTagCompound data = stack.getSubCompound(pageKey);
        if (text.equals(data == null ? "" : data.getString(key))) return false;
        initialize(stack);
        stack.getOrCreateSubCompound(pageKey).setString(key, text);
        return true;
    }

    public static boolean setButton(ItemStack stack, int expectedPage, int row, int state) {
        if (row < 0 || row >= TASK_COUNT || state < 0 || state > 3) return false;
        if (stack.isEmpty() || pageIndex(stack) != expectedPage) return false;
        String key = "Page" + expectedPage;
        NBTTagCompound data = stack.getSubCompound(key);
        short old = data == null ? 0 : data.getShort("ButStat");
        short next = ItemBehaviorMath.setButtonBits(old, row, state);
        if (old == next) return false;
        initialize(stack);
        stack.getOrCreateSubCompound(key).setShort("ButStat", next);
        return true;
    }

    public static boolean changePage(ItemStack stack, int expectedPage, int delta) {
        if (delta != 1 && delta != -1 && delta != 10 && delta != -10) return false;
        if (stack.isEmpty() || pageIndex(stack) != expectedPage) return false;
        int next = ItemBehaviorMath.clampPage(expectedPage, delta, MAX_PAGES);
        if (next == expectedPage) return false;
        initialize(stack);
        stack.getTagCompound().setInteger("PageIndex", next);
        return true;
    }

    public static void writeClipboardNBT(NBTTagCompound data, ItemStack stack) {
        NBTTagCompound root = stack.getTagCompound();
        if (root == null) data.setInteger("clipboardNBT", 0);
        else data.setTag("clipboardNBT", root.copy());
    }

    public static @Nullable NBTTagCompound readClipboardNBT(NBTTagCompound data) {
        return data.getTag("clipboardNBT") instanceof NBTTagCompound root ? root.copy() : null;
    }

    public static void applyClipboardNBT(ItemStack clipboard, @Nullable NBTTagCompound source) {
        NBTTagCompound clean = sanitizeClipboardNBT(source);
        NBTTagCompound target = clipboard.getTagCompound();
        if (target == null) {
            clipboard.setTagCompound(clean);
            return;
        }
        target.removeTag("PageIndex");
        target.removeTag("TotalPages");
        for (int i = 0; i < MAX_PAGES; i++) target.removeTag("Page" + i);
        target.merge(clean);
    }

    public static NBTTagCompound sanitizeClipboardNBT(@Nullable NBTTagCompound source) {
        NBTTagCompound clean = new NBTTagCompound();
        if (source == null) return clean;
        clean.setShort("PageIndex", (short) ItemBehaviorMath.clampPage(source.getInteger("PageIndex"), 0, MAX_PAGES));
        clean.setShort("TotalPages", (short) Math.max(0, Math.min(MAX_PAGES, source.getInteger("TotalPages"))));
        for (int i = 0; i < MAX_PAGES; i++) {
            String key = "Page" + i;
            if (!source.hasKey(key, Constants.NBT.TAG_COMPOUND)) continue;
            NBTTagCompound input = source.getCompoundTag(key);
            NBTTagCompound page = new NBTTagCompound();
            page.setShort("ButStat", input.getShort("ButStat"));
            page.setString("Title", bounded(input.getString("Title"), TITLE_LIMIT));
            for (int row = 0; row < TASK_COUNT; row++) {
                String task = "Task" + row;
                page.setString(task, bounded(input.getString(task), TASK_LIMIT));
            }
            clean.setTag(key, page);
        }
        return clean;
    }

    private static String bounded(String text, int limit) {
        if (text.length() <= limit) return text;
        return text.substring(0, Character.isHighSurrogate(text.charAt(limit - 1)) ? limit - 1 : limit);
    }

    public static final class Page {

        private final int index;
        private final String title;
        private final String[] tasks;
        private final short buttons;

        public Page(int index, String title, String[] tasks, short buttons) {
            if (index < 0 || index >= MAX_PAGES || title.length() > TITLE_LIMIT || tasks.length != TASK_COUNT) {
                throw new IllegalArgumentException("Invalid clipboard page");
            }
            this.index = index;
            this.title = title;
            this.tasks = tasks.clone();
            for (String task : this.tasks) {
                if (task == null || task.length() > TASK_LIMIT) throw new IllegalArgumentException("Invalid task");
            }
            this.buttons = buttons;
        }

        public int index() { return index; }

        public String title() { return title; }

        public String task(int row) { return tasks[row]; }

        public short buttons() { return buttons; }

        public int button(int row) { return ItemBehaviorMath.getButtonBits(buttons, row); }

        @Override
        public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof Page page)) return false;
            return index == page.index && buttons == page.buttons && title.equals(page.title) &&
                    Arrays.equals(tasks, page.tasks);
        }

        @Override
        public int hashCode() {
            return 31 * Objects.hash(index, title, buttons) + Arrays.hashCode(tasks);
        }
    }
}
