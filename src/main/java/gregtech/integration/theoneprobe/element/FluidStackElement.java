package gregtech.integration.theoneprobe.element;

import gregtech.api.util.FluidStackHelper;
import gregtech.api.util.TextFormattingUtil;
import gregtech.client.utils.RenderUtil;
import gregtech.integration.theoneprobe.TheOneProbeModule;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.fluids.FluidStack;

import io.netty.buffer.ByteBuf;
import mcjty.theoneprobe.api.IElement;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * New TOP Element for Fluid stacks.
 *
 * @author Gate Guardian (original author)
 *
 * <p>
 *     This class is port from Gate Guardian's work for 1.20.1,
 *      <a href="https://github.com/EpimorphismMC/Monazite">Monazite</a>.
 * </p>
 */

public class FluidStackElement implements IElement {

    private final @Nullable FluidStack fluidStack;
    private final int width;
    private final int height;

    public FluidStackElement(@Nullable FluidStack fluidStack) {
        this(fluidStack, 16, 16);
    }

    public FluidStackElement(@Nullable FluidStack fluidStack, int width, int height) {
        this.fluidStack = fluidStack;
        this.width = width;
        this.height = height;
    }

    public FluidStackElement(@NotNull ByteBuf buf) {
        this.fluidStack = buf.readBoolean() ? FluidStackHelper.readFromBuf(buf) : null;
        this.width = buf.readInt();
        this.height = buf.readInt();
    }

    @Override
    public void render(int x, int y) {
        if (this.fluidStack != null && this.fluidStack.getFluid() != null) {
            GlStateManager.disableBlend();
            RenderUtil.drawFluidForGui(fluidStack, fluidStack.amount,
                    x,
                    y,
                    16, 16);

            GlStateManager.pushMatrix();
            GlStateManager.scale(0.5, 0.5, 1);

            String fluidAmount = TextFormattingUtil.formatLongToCompactString(fluidStack.amount, 4) + "L";

            FontRenderer fontRenderer = Minecraft.getMinecraft().fontRenderer;
            fontRenderer.drawStringWithShadow(fluidAmount,
                    (x + 7) * 2 - fontRenderer.getStringWidth(fluidAmount) + 19,
                    (y + 11) * 2,
                    0xFFFFFF);

            GlStateManager.popMatrix();
            GlStateManager.enableBlend();
        }
    }

    @Override
    public int getWidth() {
        return this.width;
    }

    @Override
    public int getHeight() {
        return this.height;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        if (this.fluidStack != null && this.fluidStack.getFluid() != null) {
            buf.writeBoolean(true);
            FluidStackHelper.writeToBuf(buf, this.fluidStack);
        } else {
            buf.writeBoolean(false);
        }
        buf.writeInt(width);
        buf.writeInt(height);
    }

    @Override
    public int getID() {
        return TheOneProbeModule.FLUID_STACK_ELEMENT;
    }

}
