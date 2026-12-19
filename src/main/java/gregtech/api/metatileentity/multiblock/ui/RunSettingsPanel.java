package gregtech.api.metatileentity.multiblock.ui;

import gregtech.api.GTValues;
import gregtech.api.capability.IAccelerateHatch;
import gregtech.api.capability.IOverclockHatch;
import gregtech.api.capability.IParallelHatch;
import gregtech.api.capability.IThreadHatch;
import gregtech.api.capability.impl.GCYMHeatCoilRecipeLogic;
import gregtech.api.capability.impl.MultiblockRecipeLogic;
import gregtech.api.metatileentity.GCYMRecipeMapMultiblockController;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.RecipeMapMultiblockController;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.mui.GTGuis;
import gregtech.api.util.GTUtility;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.utils.MouseData;
import com.cleanroommc.modularui.value.sync.BooleanSyncValue;
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.ButtonWidget;

import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.ObjIntConsumer;
import java.util.function.ToIntFunction;

final class RunSettingsPanel {

    private static final String NAME = "run_settings";
    private final RecipeMapMultiblockController controller;
    private final PanelSyncManager manager;
    private final ModularPanel panel;
    private int top = 24;

    static IWidget button(RecipeMapMultiblockController controller, PanelSyncManager manager) {
        BooleanSyncValue formed = new BooleanSyncValue(controller::isStructureFormed);
        manager.syncValue("run_settings_formed", formed);
        var handler = manager.syncedPanel(NAME, true,
                (sync, opener) -> new RunSettingsPanel(controller, sync).panel);
        return new ButtonWidget<>()
                .size(18)
                .overlay(GTGuiTextures.OVERLAY_PARALLEL.asIcon().size(16))
                .addTooltipLine(IKey.dynamicKey(() -> IKey.lang(formed.getBoolValue() ?
                        "gregtech.run.title" : "gregtech.multiblock.invalid_structure")))
                .onMousePressed(button -> {
                    if (button != 0 || !formed.getBoolValue()) return false;
                    if (handler.isPanelOpen()) handler.closePanel();
                    else handler.openPanel();
                    return true;
                });
    }

    private RunSettingsPanel(RecipeMapMultiblockController controller, PanelSyncManager manager) {
        this.controller = controller;
        this.manager = manager;
        MultiblockRecipeLogic logic = controller.getRecipeMapWorkable();
        boolean gcym = controller instanceof GCYMRecipeMapMultiblockController;
        panel = GTGuis.createPopupPanel(NAME, 222, gcym ? 158 : 92)
                .child(IKey.lang("gregtech.run.title").asWidget().pos(8, 7));
        row("oc", logic::getUserOverclockTier, logic::setUserOverclockTier, () -> -1,
                () -> GTValues.MAX_TRUE, () -> -1);
        if (gcym) {
            hatch("parallel_hatch", MultiblockAbility.PARALLEL_HATCH, IParallelHatch::getCurrentParallel,
                    IParallelHatch::setCurrentParallel, h -> 1, IParallelHatch::getMaxParallel, false);
            hatch("threads", MultiblockAbility.THREAD_HATCH, IThreadHatch::getCurrentThread,
                    IThreadHatch::setCurrentThread, h -> 1, IThreadHatch::getMaxThread, false);
            hatch("divisor", MultiblockAbility.OVERCLOCK_HATCH, IOverclockHatch::getCurrentDivisor,
                    IOverclockHatch::setCurrentDivisor, h -> 2, IOverclockHatch::getMaxDivisor, false);
            hatch("duration", MultiblockAbility.ACCELERATE_HATCH, IAccelerateHatch::getCurrentPercentage,
                    IAccelerateHatch::setCurrentPercentage, IAccelerateHatch::getMinPercentage, h -> 100, true);
        } else {
            row("limit", logic::getUserParallelLimit, logic::setUserParallelLimit, () -> 0,
                    logic::getParallelLimit, () -> 0);
        }
        panel.child(IKey.lang("gregtech.run.next").asWidget().pos(8, top + 3));
    }

    private <T> void hatch(String name, MultiblockAbility<T> ability, ToIntFunction<T> current,
                           ObjIntConsumer<T> setter, ToIntFunction<T> min, ToIntFunction<T> max, boolean resetToMin) {
        IntSupplier low = () -> readHatch(ability, min);
        IntSupplier high = () -> readHatch(ability, max);
        row(name, () -> readHatch(ability, current),
                value -> {
                    setter.accept(controller.getAbilities(ability).get(0), value);
                    controller.getRecipeMapWorkable().onRunSettingsChanged();
                },
                low, high, resetToMin ? low : high);
    }

    private <T> int readHatch(MultiblockAbility<T> ability, ToIntFunction<T> getter) {
        List<T> hatches = controller.getAbilities(ability);
        return hatches.isEmpty() ? 0 : getter.applyAsInt(hatches.get(0));
    }

    private void row(String name, IntSupplier getter, IntConsumer setter, IntSupplier min, IntSupplier max,
                     IntSupplier reset) {
        IntSyncValue value = new IntSyncValue(getter);
        IntSyncValue maximum = new IntSyncValue(max);
        manager.syncValue(name, value);
        manager.syncValue(name + "_max", maximum);
        manager.registerSyncedAction(name, false, true, buffer -> {
            if (buffer.readableBytes() != Integer.BYTES || !canEdit()) return;
            int delta = buffer.readInt();
            int current = getter.getAsInt();
            int next = adjustRowValue(name, current, delta, min.getAsInt(), max.getAsInt(), reset.getAsInt());
            if (next == current) return;
            setter.accept(next);
        });
        panel.child(IKey.lang("gregtech.run." + name).asWidget().pos(8, top + 5))
                .child(adjustButton(name, false).pos(95, top))
                .child(new ButtonWidget<>().size(58, 18).pos(126, top)
                        .overlay(IKey.dynamicKey(() -> valueName(name, value.getIntValue(), maximum.getIntValue())))
                        .addTooltipLine(IKey.dynamicKey(() -> resetHint(name, maximum.getIntValue())))
                        .onMousePressed(button -> {
                            if (button != 0) return false;
                            manager.callSyncedAction(name, buf -> buf.writeInt(0));
                            return true;
                        }))
                .child(adjustButton(name, true).pos(187, top));
        top += 22;
    }

    static int adjustRowValue(String name, int current, int delta, int min, int max, int reset) {
        if (max <= 0 || delta < -4096 || delta > 4096) return current;
        if ("limit".equals(name) && max <= 1 && delta != 0) return current;
        return adjustedValue(current, delta, min, max, reset);
    }

    static int adjustedValue(int current, int delta, int min, int max, int reset) {
        if (delta == 0) return reset;
        long from = Math.min(current, max);
        if (min == 0 && current == 0 && delta < 0) from = (long) max + 1;
        return (int) Math.max(min, Math.min(max, from + delta));
    }

    private ButtonWidget<?> adjustButton(String name, boolean increase) {
        return new ButtonWidget<>().size(28, 18)
                .overlay(IKey.dynamicKey(() -> GTUtility.createAdjustOverlay(increase)))
                .addTooltipLine(IKey.lang("gregtech.run.step"))
                .onMousePressed(button -> {
                    if (button != 0) return false;
                    int step = GTUtility.getIncrementValue(MouseData.create(button));
                    manager.callSyncedAction(name, buf -> buf.writeInt(increase ? step : -step));
                    return true;
                });
    }

    static IKey overclockName(int tier) {
        if (tier < 0) return IKey.lang("gregtech.run.auto");
        if (tier == 0) return IKey.lang("gregtech.run.off");
        return IKey.lang("gregtech.run.cap", GTValues.VOCNF[tier]);
    }

    private IKey resetHint(String name, int max) {
        if (max <= 0) return IKey.lang("gregtech.run.absent");
        if ("divisor".equals(name) && controller.getRecipeMapWorkable() instanceof GCYMHeatCoilRecipeLogic) {
            return IKey.lang("gregtech.run.coil_oc");
        }
        return IKey.lang("gregtech.run.reset", "oc".equals(name) ? GTValues.VOCNF[max] : Integer.toString(max));
    }

    private static IKey valueName(String name, int value, int max) {
        if ("oc".equals(name)) return overclockName(value);
        if (max <= 0) return IKey.lang("gregtech.run.absent");
        if ("limit".equals(name) && value == 0) {
            return IKey.lang(max <= 1 ? "gregtech.run.serial" : "gregtech.run.auto");
        }
        if ("duration".equals(name)) return IKey.str(value + "%");
        return IKey.str(max > 9999 || value > 9999 ? Integer.toString(value) : value + "/" + max);
    }

    private boolean canEdit() {
        if (!(manager.getPlayer() instanceof EntityPlayerMP player) || !player.isEntityAlive() ||
                player.isSpectator() || !(player.openContainer instanceof ModularContainer container) ||
                container != manager.getContainer() || !NAME.equals(manager.getPanelName()) ||
                !(container.getGuiData() instanceof PosGuiData data)) return false;
        var sync = container.getSyncManager();
        if (!sync.isOpen() || sync.isClosed() || sync.isDisposed() || !sync.isOpen(NAME)) return false;
        World world = controller.getWorld();
        BlockPos pos = controller.getPos();
        return world != null && !world.isRemote && world == player.world && pos != null &&
                pos.equals(data.getBlockPos()) && world.isBlockLoaded(pos, false) && controller.isValid() &&
                world.getTileEntity(pos) == controller.getHolder() && data.getTileEntity() == controller.getHolder() &&
                player.getDistanceSq(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64 &&
                controller.isStructureFormed() && controller.supportsRunSettings();
    }
}
