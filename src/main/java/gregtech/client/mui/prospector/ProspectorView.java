package gregtech.client.mui.prospector;

import gregtech.common.mui.prospector.ProspectorGrid;
import gregtech.common.mui.prospector.ProspectorMode;
import gregtech.common.mui.prospector.ProspectorResults;
import gregtech.core.network.packets.PacketProspecting;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.widget.Interactable;
import com.cleanroommc.modularui.drawable.GuiDraw;
import com.cleanroommc.modularui.drawable.GuiTextures;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.RichTooltip;
import com.cleanroommc.modularui.screen.viewport.GuiContext;
import com.cleanroommc.modularui.screen.viewport.ModularGuiContext;
import com.cleanroommc.modularui.theme.WidgetThemeEntry;
import com.cleanroommc.modularui.utils.Alignment;
import com.cleanroommc.modularui.utils.Platform;
import com.cleanroommc.modularui.value.StringValue;
import com.cleanroommc.modularui.widget.Widget;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.cleanroommc.modularui.widgets.textfield.TextFieldWidget;

import java.util.HashMap;
import java.util.Map;

@SideOnly(Side.CLIENT)
public final class ProspectorView extends Widget<ProspectorView> implements Interactable {

    private static final int ROWS = 8;
    private static final int LIST_X = 205;
    private static final int WIDTH = 104;

    private final int radius;
    private final Map<String, ProspectorResource> resources = new HashMap<>();
    private ProspectorResults results;
    private ProspectingTexture texture;
    private String query = "";
    private boolean dark;
    private int offset;
    private int hovered = -1;

    public ProspectorView(ModularPanel panel, ItemStack stack, int radius) {
        this.radius = radius;
        panel.child(IKey.str(stack.getDisplayName()).asWidget().pos(6, 5).size(192, 10)
                .alignment(Alignment.Center).scale(0.9f));
        direction(panel, "N", 96, 16);
        direction(panel, "S", 96, 203);
        direction(panel, "W", 3, 109);
        direction(panel, "E", 191, 109);
        panel.child(pos(14, 26).size(ProspectorGrid.VIEWPORT)
                .disableThemeBackground(true).disableHoverThemeBackground(true)
                .tooltipDynamic(this::describe).tooltipPos(RichTooltip.Pos.NEXT_TO_MOUSE).tooltipShowUpTimer(0));

        panel.child(GuiTextures.SEARCH.asWidget().pos(LIST_X, 6).size(16));
        panel.child(new TextFieldWidget().pos(LIST_X + 18, 6).size(WIDTH - 18, 16).padding(3, 0)
                .background((context, x, y, w, h, theme) -> GuiDraw.drawRect(x, y, w, h, 0xFF222D38))
                .disableHoverThemeBackground(true).setTextColor(0xFFFFFFFF).setMaxLength(64)
                .value(new StringValue.Dynamic(() -> query, this::filter)).autoUpdateOnChange(true));
        for (int i = 0; i <= ROWS; i++) panel.child(row(i));
        panel.child(pageButton(LIST_X, -1));
        panel.child(pageButton(LIST_X + WIDTH - 18, 1));
        panel.child(new ButtonWidget<>().pos(LIST_X + 20, 193).size(WIDTH - 40, 18)
                .overlay(IKey.lang("terminal.prospector.dark_mode").alignment(Alignment.Center))
                .disableHoverThemeBackground(true).onMousePressed(button -> {
                    if (button != 0) return false;
                    dark = !dark;
                    if (texture != null) texture.refresh(dark);
                    return true;
                }));
    }

    private static void direction(ModularPanel panel, String name, int x, int y) {
        panel.child(IKey.str(name).asWidget().pos(x, y).size(11, 10).alignment(Alignment.Center));
    }

    public void receive(PacketProspecting packet) {
        if (results == null) {
            results = new ProspectorResults(radius, packet);
            results.filter(query);
            texture = new ProspectingTexture(results, resources);
            texture.refresh(dark);
        }
        int index = results.add(packet, key -> {
            ProspectorResource resource = new ProspectorResource(packet.mode, key);
            resources.put(key, resource);
            return resource.name;
        });
        if (index < 0) return;
        texture.update(index);
        if (index == hovered) markTooltipDirty();
    }

    private void filter(String text) {
        if (query.equals(text)) return;
        query = text;
        offset = 0;
        if (results != null) results.filter(text);
    }

    private boolean scroll(int by) {
        if (results == null) return false;
        offset = Math.max(0, Math.min(offset + by, results.size() - 1 - ROWS));
        return true;
    }

    private ButtonWidget<?> pageButton(int x, int step) {
        return new ButtonWidget<>().pos(x, 193).size(18)
                .overlay(step < 0 ? GuiTextures.MOVE_UP : GuiTextures.MOVE_DOWN)
                .disableHoverThemeBackground(true)
                .onMousePressed(button -> button == 0 && scroll(step * ROWS));
    }

    private String key(int row) {
        if (row == 0) return ProspectorResults.ALL;
        return results == null ? null : results.row(row + offset);
    }

    private String label(String key) {
        return ProspectorResults.ALL.equals(key) ? I18n.format("terminal.prospector.list") : results.name(key);
    }

    private ButtonWidget<?> row(int row) {
        return new ButtonWidget<>().pos(LIST_X, 26 + row * 18).size(WIDTH, 18)
                .background((context, x, y, w, h, theme) -> drawRow(context, x, y, key(row)))
                .disableHoverThemeBackground(true)
                .hoverOverlay((context, x, y, w, h, theme) -> GuiDraw.drawRect(x, y, w, h, 0x26FFFFFF))
                .tooltipDynamic(tip -> {
                    String key = key(row);
                    if (key != null) tip.addLine(label(key));
                }).tooltipAutoUpdate(true)
                .onMouseScrolled((direction, amount) -> scroll(direction.isUp() ? -1 : 1))
                .onMousePressed(button -> {
                    String key = key(row);
                    if (button != 0 || results == null || key == null || !results.select(key)) return false;
                    texture.refresh(dark);
                    markTooltipDirty();
                    return true;
                });
    }

    private void drawRow(GuiContext context, int x, int y, String key) {
        boolean selected = results != null && results.selected().equals(key);
        GuiDraw.drawRect(x, y, WIDTH, 18, selected ? 0xFF265D78 : 0xFF283440);
        if (key == null) return;
        ProspectorResource resource = resources.get(key);
        if (resource != null) {
            resource.drawIcon(context, x + 2, y + 1);
            GuiDraw.drawRect(x + WIDTH - 3, y + 1, 2, 16, resource.color | 0xFF000000);
        }
        int left = resource == null ? 5 : 21;
        FontRenderer font = context.getFontRenderer();
        String text = font.trimStringToWidth(label(key), WIDTH - left - 5);
        Platform.setupDrawFont();
        font.drawString(text, x + left, y + 5, 0xFFFFFFFF);
    }

    private int mouseIndex() {
        return results == null ? -1 : results.grid.indexAt(getContext().getMouseX(), getContext().getMouseY());
    }

    @Override
    public void draw(ModularGuiContext context, WidgetThemeEntry<?> theme) {
        if (texture == null) return;
        int index = isHovering() ? mouseIndex() : -1;
        if (hovered != index) {
            hovered = index;
            markTooltipDirty();
        }
        texture.draw(hovered, context.getCurrentDrawingZ());
    }

    private void describe(RichTooltip tip) {
        if (results == null || results.chunk(hovered) == null) return;
        PacketProspecting packet = results.chunk(hovered);
        boolean waypoint = false;
        if (results.mode.isOreMode()) {
            tip.addLine(IKey.lang("terminal.prospector.ore"));
            ProspectorResults.Sample sample = results.sample(hovered);
            sample.ores().forEach((key, heights) -> tip.addLine(
                    results.name(key) + " --- " + heights.count() + ", Y " + heights.average()));
            waypoint = sample.height().isPresent();
        } else {
            Map<Integer, String> data = packet.map[0][0];
            String key = data == null ? null : data.get(1);
            if (results.mode == ProspectorMode.POLLUTION) {
                tip.addLine(IKey.lang("terminal.prospector.pollution"));
                if (key != null) tip.addLine(IKey.lang("terminal.prospector.pollution.info", key));
            } else {
                boolean fluid = results.mode == ProspectorMode.BEDROCK_FLUID;
                tip.addLine(IKey.lang(fluid ? "terminal.prospector.fluid" : "terminal.prospector.bedrock_ore"));
                if (results.matches(key)) {
                    tip.addLine(IKey.lang(fluid ? "terminal.prospector.fluid.info" :
                            "terminal.prospector.bedrock_ore.info", results.name(key), data.get(2), data.get(3)));
                    waypoint = true;
                }
            }
        }
        if (waypoint && XaeroWaypoints.available()) tip.addLine(IKey.lang("terminal.prospector.waypoint.add"));
    }

    @Override
    public Result onMousePressed(int mouseButton) {
        if (mouseButton != 0 || results == null || !XaeroWaypoints.available()) return Result.IGNORE;
        int index = mouseIndex();
        if (results.doubleClick(index, Minecraft.getSystemTime()) && XaeroWaypoints.add(results, index, resources)) {
            Minecraft.getMinecraft().player.sendStatusMessage(
                    new TextComponentTranslation("behavior.prospector.added_waypoint"), true);
        }
        return Result.SUCCESS;
    }

    @Override
    public void dispose() {
        if (texture != null) texture.dispose();
        super.dispose();
    }

    public void close() {
        if (texture != null) texture.dispose();
        texture = null;
        results = null;
        resources.clear();
    }
}
