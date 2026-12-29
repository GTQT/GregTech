package gregtech.client.mui.prospector;

import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.stack.MaterialStack;
import gregtech.api.util.ColorUtil;
import gregtech.api.worldgen.bedrockOres.VeinHelper;
import gregtech.common.mui.prospector.ProspectorMode;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.cleanroommc.modularui.drawable.GuiDraw;
import com.cleanroommc.modularui.screen.ClientScreenHandler;
import com.cleanroommc.modularui.screen.viewport.GuiContext;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.StringJoiner;

@SideOnly(Side.CLIENT)
final class ProspectorResource {

    final String name;
    final int color;
    final FluidStack fluid;
    private final List<ItemStack> icons;

    ProspectorResource(ProspectorMode mode, String key) {
        fluid = mode == ProspectorMode.BEDROCK_FLUID ? FluidRegistry.getFluidStack(key, 1) : null;
        if (mode.isOreMode()) {
            icons = OreDictUnifier.getAllWithOreDictionaryName(key);
            ItemStack stack = icons.isEmpty() ? ItemStack.EMPTY : icons.get(0);
            MaterialStack material = OreDictUnifier.getMaterial(stack);
            color = material == null ? key.hashCode() : material.material.getMaterialRGB();
            name = stack.isEmpty() ? key : stack.getDisplayName();
        } else if (mode == ProspectorMode.BEDROCK_ORE) {
            icons = new ArrayList<>();
            StringJoiner names = new StringJoiner(", ");
            for (String ore : key.split(",")) {
                ItemStack stack = VeinHelper.oreNameToItemStack(ore.trim());
                if (stack.isEmpty()) {
                    names.add(ore);
                } else {
                    icons.add(stack);
                    MaterialStack material = OreDictUnifier.getMaterial(stack);
                    names.add(material == null ? stack.getDisplayName() : material.material.getLocalizedName());
                }
            }
            name = names.toString();
            color = key.hashCode();
        } else {
            icons = Collections.emptyList();
            name = fluid == null ? key : fluid.getLocalizedName();
            color = fluid == null ? key.hashCode() : ColorUtil.getFluidColor(fluid.getFluid());
        }
    }

    void drawIcon(GuiContext context, int x, int y) {
        if (fluid != null) {
            GuiDraw.drawFluidTexture(fluid, x, y, 16, 16, context.getCurrentDrawingZ());
        } else if (!icons.isEmpty()) {
            ItemStack icon = icons.get((int) (ClientScreenHandler.getTicks() / 20 % icons.size()));
            GuiDraw.drawItem(icon, x, y, 16, 16, context.getCurrentDrawingZ());
        } else {
            GuiDraw.drawRect(x + 2, y + 2, 12, 12, color | 0xFF000000);
        }
    }
}
