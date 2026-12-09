package gregtech.common.pipelike.fluidpipe.longdistance;

import gregtech.api.GTValues;
import gregtech.api.capability.impl.FluidHandlerDelegate;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.util.GTUtility;
import gregtech.client.renderer.texture.Textures;
import gregtech.common.metatileentities.storage.MetaTileEntityLongDistanceEndpoint;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.FluidTankProperties;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.ColourMultiplier;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

public class MetaTileEntityLDFluidEndpoint extends MetaTileEntityLongDistanceEndpoint {

    private static final IFluidTankProperties[] NO_TANKS = new IFluidTankProperties[0];
    private static final IFluidTankProperties EMPTY_TANK_PROPERTIES = new FluidTankProperties(null, 0, false, false);

    private final LinkedFluidHandler[] linkedHandlers = new LinkedFluidHandler[EnumFacing.VALUES.length];

    private static final FluidTank DEFAULT_TANK = new FluidTank(10000) {

        @Override
        public int fill(FluidStack resource, boolean doFill) {
            return 0;
        }

        @Nullable
        @Override
        public FluidStack drainInternal(int maxDrain, boolean doDrain) {
            return null;
        }
    };

    public MetaTileEntityLDFluidEndpoint(ResourceLocation metaTileEntityId) {
        super(metaTileEntityId, LDFluidPipeType.INSTANCE);
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
        return new MetaTileEntityLDFluidEndpoint(this.metaTileEntityId);
    }

    @Override
    public <T> T getCapability(Capability<T> capability, EnumFacing side) {
        if (capability != null && capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) {
            IFluidHandler handler = isEndpointOnline() && side != null && side == getFrontFacing() && isInput()
                    ? getLinkedHandler(side)
                    : DEFAULT_TANK;
            return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(handler);
        }
        return super.getCapability(capability, side);
    }

    private LinkedFluidHandler getLinkedHandler(EnumFacing side) {
        int index = side.getIndex();
        LinkedFluidHandler handler = this.linkedHandlers[index];
        if (handler == null) {
            handler = new LinkedFluidHandler(side);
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
        Textures.LD_FLUID_PIPE.renderOrientedState(renderState, translation, pipeline, frontFacing, false, false);
        Textures.PIPE_IN_OVERLAY.renderSided(getFrontFacing(), renderState, translation, pipeline);
        Textures.FLUID_HATCH_INPUT_OVERLAY.renderSided(getFrontFacing(), renderState, translation, pipeline);
        Textures.PIPE_OUT_OVERLAY.renderSided(getOutputFacing(), renderState, translation, pipeline);
        Textures.PIPE_FLUID_OVERLAY.renderSided(getFrontFacing(), renderState, translation, pipeline);
        Textures.FLUID_HATCH_OUTPUT_OVERLAY.renderSided(getOutputFacing(), renderState, translation, pipeline);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Pair<TextureAtlasSprite, Integer> getParticleTexture() {
        return Pair.of(Textures.VOLTAGE_CASINGS[GTValues.LV].getParticleSprite(), 0xFFFFFF);
    }

    public static class FluidHandlerWrapper extends FluidHandlerDelegate {

        public FluidHandlerWrapper(@NotNull IFluidHandler delegate) {
            super(delegate);
        }

        @Nullable
        @Override
        public FluidStack drain(FluidStack resource, boolean doDrain) {
            return null;
        }

        @Nullable
        @Override
        public FluidStack drain(int maxDrain, boolean doDrain) {
            return null;
        }
    }

    private final class LinkedFluidHandler extends FluidHandlerWrapper {

        private final EnumFacing side;

        private LinkedFluidHandler(EnumFacing side) {
            super(DEFAULT_TANK);
            this.side = side;
        }

        private <R> R access(Function<IFluidHandler, R> operation) {
            return withLinkedHandler(this.side, CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, DEFAULT_TANK,
                    operation);
        }

        @Override
        public IFluidTankProperties[] getTankProperties() {
            int tankCount = access(handler -> {
                if (handler == DEFAULT_TANK) {
                    return 0;
                }
                IFluidTankProperties[] properties = handler.getTankProperties();
                return properties == null ? 0 : properties.length;
            });
            if (tankCount == 0) {
                return NO_TANKS;
            }
            IFluidTankProperties[] properties = new IFluidTankProperties[tankCount];
            for (int tank = 0; tank < tankCount; tank++) {
                properties[tank] = new LinkedTankProperties(tank);
            }
            return properties;
        }

        @Override
        public int fill(FluidStack resource, boolean doFill) {
            return access(handler -> handler.fill(resource, doFill));
        }

        private final class LinkedTankProperties implements IFluidTankProperties {

            private final int tank;

            private LinkedTankProperties(int tank) {
                this.tank = tank;
            }

            private <R> R query(Function<IFluidTankProperties, R> operation) {
                return access(handler -> {
                    IFluidTankProperties[] properties = handler == DEFAULT_TANK ? NO_TANKS :
                            handler.getTankProperties();
                    if (properties == null || this.tank >= properties.length || properties[this.tank] == null) {
                        return operation.apply(EMPTY_TANK_PROPERTIES);
                    }
                    return operation.apply(properties[this.tank]);
                });
            }

            @Nullable
            @Override
            public FluidStack getContents() {
                return query(IFluidTankProperties::getContents);
            }

            @Override
            public int getCapacity() {
                return query(IFluidTankProperties::getCapacity);
            }

            @Override
            public boolean canFill() {
                return query(IFluidTankProperties::canFill);
            }

            @Override
            public boolean canDrain() {
                return false;
            }

            @Override
            public boolean canFillFluidType(FluidStack fluidStack) {
                return query(properties -> properties.canFillFluidType(fluidStack));
            }

            @Override
            public boolean canDrainFluidType(FluidStack fluidStack) {
                return false;
            }
        }
    }
}
