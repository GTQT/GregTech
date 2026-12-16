package gregtech.common.pipelike.itempipe.longdistance;

import gregtech.api.GTValues;
import gregtech.api.capability.impl.ItemHandlerDelegate;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.util.GTUtility;
import gregtech.client.renderer.texture.Textures;
import gregtech.common.metatileentities.storage.MetaTileEntityLongDistanceEndpoint;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.ColourMultiplier;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.NotNull;

import java.util.function.Function;

public class MetaTileEntityLDItemEndpoint extends MetaTileEntityLongDistanceEndpoint {

    private final LinkedItemHandler[] linkedHandlers = new LinkedItemHandler[EnumFacing.VALUES.length];

    private static final ItemStackHandler DEFAULT_INVENTORY = new ItemStackHandler(1) {

        @NotNull
        @Override
        public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return stack;
        }

        @NotNull
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }
    };

    public MetaTileEntityLDItemEndpoint(ResourceLocation metaTileEntityId) {
        super(metaTileEntityId, LDItemPipeType.INSTANCE);
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
        return new MetaTileEntityLDItemEndpoint(this.metaTileEntityId);
    }

    @Override
    public <T> T getCapability(Capability<T> capability, EnumFacing side) {
        if (capability != null && capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
            IItemHandler handler = isEndpointOnline() && side != null && side == getFrontFacing() && isInput()
                    ? getLinkedHandler(side)
                    : DEFAULT_INVENTORY;
            return CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(handler);
        }
        return super.getCapability(capability, side);
    }

    private LinkedItemHandler getLinkedHandler(EnumFacing side) {
        int index = side.getIndex();
        LinkedItemHandler handler = this.linkedHandlers[index];
        if (handler == null) {
            handler = new LinkedItemHandler(side);
            this.linkedHandlers[index] = handler;
        }
        return handler;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {
        IVertexOperation[] colouredPipeline = ArrayUtils.add(pipeline,
                new ColourMultiplier(GTUtility.convertRGBtoOpaqueRGBA_CL(getPaintingColorForRendering())));
        Textures.VOLTAGE_CASINGS[GTValues.LV].render(renderState, translation, colouredPipeline);
        Textures.LD_ITEM_PIPE.renderOrientedState(renderState, translation, pipeline, frontFacing, false, false);
        Textures.PIPE_IN_OVERLAY.renderSided(getFrontFacing(), renderState, translation, pipeline);
        Textures.ITEM_HATCH_INPUT_OVERLAY.renderSided(getFrontFacing(), renderState, translation, pipeline);
        Textures.PIPE_OUT_OVERLAY.renderSided(getFrontFacing().getOpposite(), renderState, translation, pipeline);
        Textures.PIPE_ITEM_OVERLAY.renderSided(getFrontFacing(), renderState, translation, pipeline);
        Textures.ITEM_HATCH_OUTPUT_OVERLAY.renderSided(getFrontFacing().getOpposite(), renderState, translation,
                pipeline);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Pair<TextureAtlasSprite, Integer> getParticleTexture() {
        return Pair.of(Textures.VOLTAGE_CASINGS[GTValues.LV].getParticleSprite(), 0xFFFFFF);
    }

    public static class ItemHandlerWrapper extends ItemHandlerDelegate {

        public ItemHandlerWrapper(IItemHandler delegate) {
            super(delegate);
        }

        @NotNull
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }
    }

    private final class LinkedItemHandler implements IItemHandler {

        private final EnumFacing side;

        private LinkedItemHandler(EnumFacing side) {
            this.side = side;
        }

        private <R> R access(Function<IItemHandler, R> operation) {
            return withLinkedHandler(this.side, CapabilityItemHandler.ITEM_HANDLER_CAPABILITY,
                    DEFAULT_INVENTORY, operation);
        }

        private boolean hasSlot(IItemHandler handler, int slot) {
            return handler != DEFAULT_INVENTORY && slot >= 0 && slot < handler.getSlots();
        }

        @Override
        public int getSlots() {
            return access(handler -> handler == DEFAULT_INVENTORY ? 0 : handler.getSlots());
        }

        @NotNull
        @Override
        public ItemStack getStackInSlot(int slot) {
            return access(handler -> hasSlot(handler, slot) ? handler.getStackInSlot(slot) : ItemStack.EMPTY);
        }

        @NotNull
        @Override
        public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return access(handler -> hasSlot(handler, slot) ? handler.insertItem(slot, stack, simulate) : stack);
        }

        @NotNull
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return access(handler -> hasSlot(handler, slot) ? handler.getSlotLimit(slot) : 0);
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return access(handler -> hasSlot(handler, slot) && handler.isItemValid(slot, stack));
        }
    }
}
