package gregtech.integration.jei.utils.render;

import gregtech.api.recipes.chance.boost.BoostableChanceEntry;
import gregtech.api.recipes.chance.output.ChancedOutputLogic;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import mezz.jei.plugins.vanilla.ingredients.item.ItemStackRenderer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

@SideOnly(Side.CLIENT)
public class ItemStackTextRenderer extends ItemStackRenderer {

    private final int chanceBase;
    private final int chanceBoost;
    private final ChancedOutputLogic chanceLogic;
    private final boolean notConsumed;

    public ItemStackTextRenderer(BoostableChanceEntry<ItemStack> chance, ChancedOutputLogic chanceLogic) {
        if (chance != null && chanceLogic != null) {
            this.chanceBase = chance.getChance();
            this.chanceBoost = chance.getChanceBoost();
            this.chanceLogic = chanceLogic;
        } else {
            this.chanceBase = -1;
            this.chanceBoost = -1;
            this.chanceLogic = null;
        }
        this.notConsumed = false;
    }

    public ItemStackTextRenderer(int chanceBase, int chanceBoost) {
        this.chanceBase = chanceBase;
        this.chanceBoost = chanceBoost;
        this.chanceLogic = null;
        this.notConsumed = false;
    }

    public ItemStackTextRenderer(boolean notConsumed) {
        this.chanceBase = -1;
        this.chanceBoost = -1;
        this.chanceLogic = null;
        this.notConsumed = notConsumed;
    }

    public boolean isNotConsumed() {
        return notConsumed;
    }

    @Override
    public void render(@NotNull Minecraft minecraft, int xPosition, int yPosition, @Nullable ItemStack ingredient) {
        super.render(minecraft, xPosition, yPosition, ingredient);
        if (ingredient == null || ingredient.isEmpty()) {
            return;
        }

        String badge = ChanceOverlayHelper.formatOverlayBadge(
                this.chanceBase, this.chanceBoost, this.chanceLogic, this.notConsumed);
        if (badge != null) {
            GlStateManager.disableBlend();
            GlStateManager.pushMatrix();
            GlStateManager.scale(0.5, 0.5, 1);
            // z hackery to render the text above the item
            GlStateManager.translate(0, 0, 160);

            FontRenderer fontRenderer = Minecraft.getMinecraft().fontRenderer;
            fontRenderer.drawStringWithShadow(badge,
                    ChanceOverlayHelper.computeOverlayRightX(xPosition, fontRenderer.getStringWidth(badge)),
                    ChanceOverlayHelper.computeTopOverlayY(yPosition), 0xFFFF00);

            GlStateManager.popMatrix();
            GlStateManager.enableBlend();
        }
    }
}
