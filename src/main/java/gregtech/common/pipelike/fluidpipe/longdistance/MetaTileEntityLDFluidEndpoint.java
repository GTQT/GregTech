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
            return access(handler -> {
                if (handler == DEFAULT_TANK) {
                    return NO_TANKS;
                }
                IFluidTankProperties[] remote = handler.getTankProperties();
                if (remote == null || remote.length == 0) {
                    return NO_TANKS;
                }
                IFluidTankProperties[] snapshots = new IFluidTankProperties[remote.length];
                for (int tank = 0; tank < remote.length; tank++) {
                    IFluidTankProperties prop = remote[tank];
                    if (prop == null) {
                        snapshots[tank] = EMPTY_TANK_PROPERTIES;
                        continue;
                    }
                    FluidStack contents = prop.getContents();
                    FluidStack contentsCopy = contents == null ? null : contents.copy();
                    int capacity = prop.getCapacity();
                    snapshots[tank] = prop.canFill()
                            ? new LinkedTankPropertiesSnapshot(tank, contentsCopy, capacity)
                            : new FluidTankProperties(contentsCopy, capacity, false, false);
                }
                return snapshots;
            });
        }

        @Override
        public int fill(FluidStack resource, boolean doFill) {
            return access(handler -> handler.fill(resource, doFill));
        }

        private final class LinkedTankPropertiesSnapshot implements IFluidTankProperties {

            private final int tank;
            @Nullable
            private final FluidStack contents;
            private final int capacity;

            private LinkedTankPropertiesSnapshot(int tank, @Nullable FluidStack contents, int capacity) {
                this.tank = tank;
                this.contents = contents;
                this.capacity = capacity;
            }

            @Nullable
            @Override
            public FluidStack getContents() {
                return this.contents == null ? null : this.contents.copy();
            }

            @Override
            public int getCapacity() {
                return this.capacity;
            }

            @Override
            public boolean canFill() {
                return true;
            }

            @Override
            public boolean canDrain() {
                return false;
            }

            @Override
            public boolean canFillFluidType(FluidStack fluidStack) {
                return access(handler -> {
                    if (handler == DEFAULT_TANK) {
                        return false;
                    }
                    IFluidTankProperties[] properties = handler.getTankProperties();
                    if (properties == null || this.tank >= properties.length || properties[this.tank] == null) {
                        return false;
                    }
                    return properties[this.tank].canFill() && properties[this.tank].canFillFluidType(fluidStack);
                });
            }

            @Override
            public boolean canDrainFluidType(FluidStack fluidStack) {
                return false;
            }
        }
    }
}
