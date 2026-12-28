package gregtech.integration.jei.recipe;

import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.gui.BlankUIHolder;
import gregtech.api.gui.IRenderContext;
import gregtech.api.gui.ModularUI;
import gregtech.api.gui.Widget;
import gregtech.api.gui.widgets.ProgressWidget;
import gregtech.api.gui.widgets.SlotWidget;
import gregtech.api.gui.widgets.TankWidget;
import gregtech.api.recipes.RecipeMap;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.SlotItemHandler;

import java.util.function.Supplier;

@SideOnly(Side.CLIENT)
@Deprecated
final class LegacyJeiRecipeLayout {

    @FunctionalInterface
    interface SlotConsumer {

        void accept(boolean output, int index, int id, int x, int y, int width, int height);
    }

    private final ModularUI modularUI;
    private final ItemStackHandler importItems, exportItems;
    private final FluidTankList importFluids, exportFluids;
    private final int width, height;

    LegacyJeiRecipeLayout(RecipeMap<?> recipeMap, Supplier<EntityPlayer> player) {
        importFluids = createTanks(recipeMap.getMaxFluidInputs());
        exportFluids = createTanks(recipeMap.getMaxFluidOutputs());
        importItems = new ItemStackHandler(recipeMap.getMaxInputs() + recipeMap.getExtraInput());
        exportItems = new ItemStackHandler(recipeMap.getMaxOutputs());
        modularUI = recipeMap.getRecipeMapUI()
                .createJeiUITemplate(importItems, exportItems, importFluids, exportFluids, 0)
                .build(new BlankUIHolder(), player.get());
        modularUI.initWidgets();
        width = modularUI.getWidth();
        height = modularUI.getHeight() * 2 / 3 + recipeMap.getRecipeMapUI().getPropertyHeightShift();
    }

    private static FluidTankList createTanks(int count) {
        FluidTank[] tanks = new FluidTank[count];
        for (int i = 0; i < count; i++) {
            tanks[i] = new FluidTank(16000);
        }
        return new FluidTankList(false, tanks);
    }

    int width() {
        return width;
    }

    int height() {
        return height;
    }

    void forEachSlot(SlotConsumer items, SlotConsumer fluids) {
        for (Widget widget : modularUI.guiWidgets.values()) {
            if (widget instanceof SlotWidget slot && slot.getHandle() instanceof SlotItemHandler handle) {
                boolean output = handle.getItemHandler() == exportItems;
                if (!output && handle.getItemHandler() != importItems) continue;
                int index = handle.getSlotIndex();
                items.accept(output, index, output ? importItems.getSlots() + index : index,
                        slot.getPosition().x + 1, slot.getPosition().y + 1,
                        slot.getSize().width - 2, slot.getSize().height - 2);
            } else if (widget instanceof TankWidget tank) {
                int index = RecipeMapCategory.indexOfTank(importFluids, tank.fluidTank);
                boolean output = index < 0;
                if (output) index = RecipeMapCategory.indexOfTank(exportFluids, tank.fluidTank);
                if (index < 0) continue;
                int offset = tank.fluidRenderOffset;
                fluids.accept(output, index, output ? importFluids.getFluidTanks().size() + index : index,
                        tank.getPosition().x + offset, tank.getPosition().y + offset,
                        tank.getSize().width - 2 * offset, tank.getSize().height - 2 * offset);
            }
        }
    }

    void drawExtras(Minecraft minecraft) {
        for (Widget widget : modularUI.guiWidgets.values()) {
            if (widget instanceof ProgressWidget) widget.detectAndSendChanges();
            widget.drawInBackground(0, 0, minecraft.getRenderPartialTicks(), new IRenderContext() {});
            widget.drawInForeground(0, 0);
        }
    }
}
