package gregtech.integration.jei.utils.render;

import gregtech.api.recipes.chance.boost.BoostableChanceEntry;
import gregtech.api.recipes.chance.output.ChancedOutputLogic;
import gregtech.api.util.TextFormattingUtil;
import gregtech.client.utils.RenderUtil;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import mezz.jei.api.gui.IDrawable;
import mezz.jei.plugins.vanilla.ingredients.fluid.FluidStackRenderer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

@SideOnly(Side.CLIENT)
public class FluidStackTextRenderer extends FluidStackRenderer {

    private boolean notConsumed;
    private int chanceBase = -1;
    private int chanceBoost = -1;
    private ChancedOutputLogic chanceLogic;

    public FluidStackTextRenderer(int capacityMb, boolean showCapacity, int width, int height,
                                  @Nullable IDrawable overlay) {
        super(capacityMb, showCapacity, width, height, overlay);
        this.notConsumed = false;
    }

    public FluidStackTextRenderer setNotConsumed(boolean notConsumed) {
        this.notConsumed = notConsumed;
        return this;
    }

    public FluidStackTextRenderer(int capacityMb, boolean showCapacity, int width, int height,
                                  @Nullable IDrawable overlay,
                                  BoostableChanceEntry<FluidStack> chance, ChancedOutputLogic chanceLogic) {
        super(capacityMb, showCapacity, width, height, overlay);
        if (chance != null) {
            this.chanceBase = chance.getChance();
            this.chanceBoost = chance.getChanceBoost();
            this.chanceLogic = chanceLogic;
        }
        this.notConsumed = false;
    }

    @Override
    public void render(@NotNull Minecraft minecraft, final int xPosition, final int yPosition,
                       @Nullable FluidStack fluidStack) {
        if (fluidStack == null)
            return;

        GlStateManager.disableBlend();

        RenderUtil.drawFluidForGui(fluidStack, fluidStack.amount, xPosition, yPosition, 17, 17);

        GlStateManager.pushMatrix();
        GlStateManager.scale(0.5, 0.5, 1);

        String s = TextFormattingUtil.formatLongToCompactString(fluidStack.amount, 4) + "L";

        FontRenderer fontRenderer = Minecraft.getMinecraft().fontRenderer;
        fontRenderer.drawStringWithShadow(s,
                ChanceOverlayHelper.computeOverlayRightX(xPosition, fontRenderer.getStringWidth(s)),
                ChanceOverlayHelper.computeBottomOverlayY(yPosition), 0xFFFFFF);

        GlStateManager.popMatrix();

        String badge = ChanceOverlayHelper.formatOverlayBadge(
                this.chanceBase, this.chanceBoost, this.chanceLogic, this.notConsumed);
        if (badge != null) {
            GlStateManager.pushMatrix();
            GlStateManager.scale(0.5, 0.5, 1);
            if (this.chanceBase >= 0) {
                // z hackery to render the text above the item
                GlStateManager.translate(0, 0, 160);
            }

            fontRenderer.drawStringWithShadow(badge,
                    ChanceOverlayHelper.computeOverlayRightX(xPosition, fontRenderer.getStringWidth(badge)),
                    ChanceOverlayHelper.computeTopOverlayY(yPosition), 0xFFFF00);

            GlStateManager.popMatrix();
        }

        GlStateManager.enableBlend();
    }
}
