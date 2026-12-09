package gregtech.common.metatileentities.storage;

import gregtech.api.capability.DualHandler;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.IQuantumController;
import gregtech.api.gui.ModularUI;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.util.GTUtility;
import gregtech.client.renderer.texture.Textures;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.ColourMultiplier;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

public class MetaTileEntityQuantumProxy extends MetaTileEntityQuantumStorage<DualHandler> {

    private WeakReference<IQuantumController> cachedHandlerController = new WeakReference<>(null);
    private GuardedItemHandler cachedItemHandler;
    private GuardedMultipleTankHandler cachedFluidHandler;

    public MetaTileEntityQuantumProxy(ResourceLocation metaTileEntityId) {
        super(metaTileEntityId);
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
        return new MetaTileEntityQuantumProxy(metaTileEntityId);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {
        var newPipeline = ArrayUtils.add(pipeline,
                new ColourMultiplier(GTUtility.convertRGBtoOpaqueRGBA_CL(getPaintingColorForRendering())));
        if (isConnectedControllerPowered()) {
            Textures.QUANTUM_PROXY_ACTIVE.render(renderState, translation, newPipeline);
        } else {
            Textures.QUANTUM_PROXY_INACTIVE.render(renderState, translation, newPipeline);
        }
    }

    @SideOnly(Side.CLIENT)
    @Override
    public Pair<TextureAtlasSprite, Integer> getParticleTexture() {
        return Pair.of(Textures.QUANTUM_PROXY_INACTIVE.getParticleSprite(), getPaintingColorForRendering());
    }

    @Override
    protected ModularUI createUI(EntityPlayer entityPlayer) {
        return null;
    }

    @Override
    protected boolean openGUIOnRightClick() {
        return false;
    }

    @Override
    public boolean hasFrontFacing() {
        return false;
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T> T getCapability(Capability<T> capability, EnumFacing side) {
        if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ||
                capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) {
            IQuantumController controller = getPoweredController();
            if (controller != null) {
                ensureProxyHandlers(controller);
                if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY && cachedItemHandler.getSlots() > 0) {
                    return (T) cachedItemHandler;
                }
                if (capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY &&
                        cachedFluidHandler.getTanks() > 0) {
                    return (T) cachedFluidHandler;
                }
            }
        }
        return super.getCapability(capability, side);
    }

    @Override
    public void setDisconnected() {
        boolean wasConnected = isConnected();
        clearCachedProxyHandlers();
        super.setDisconnected();
        if (wasConnected && isQuantumOnline()) {
            MetaTileEntityQuantumStorageController.notifyCapabilityNeighbors(getWorld(), getPos());
        }
    }

    @Override
    public void onChunkUnloading() {
        clearCachedProxyHandlers();
        super.onChunkUnloading();
    }

    @Override
    public void invalidate() {
        clearCachedProxyHandlers();
        super.invalidate();
    }

    @Override
    protected void handleMemberDetached() {
        clearCachedProxyHandlers();
        super.handleMemberDetached();
    }

    @Override
    public Type getType() {
        return Type.PROXY;
    }

    @Override
    public DualHandler getTypeValue() {
        var controller = getPoweredController();
        if (controller == null) return null;
        return controller.getHandler();
    }

    @Nullable
    private IQuantumController getPoweredController() {
        if (!isQuantumOnline() || !isConnected()) return null;
        IQuantumController controller = getQuantumController();
        BlockPos pos = getPos();
        if (controller == null || !controller.isQuantumOnline() || !controller.isPowered() ||
                pos == null || !controller.isActiveMember(pos)) {
            return null;
        }
        return controller;
    }

    private boolean isProxyServing(@NotNull IQuantumController expected) {
        if (!isQuantumOnline() || !isConnected() || getCachedController() != expected) {
            return false;
        }
        if (!expected.isQuantumOnline() || !expected.isPowered()) {
            return false;
        }
        BlockPos pos = getPos();
        return pos != null && expected.isActiveMember(pos);
    }

    private void ensureProxyHandlers(@NotNull IQuantumController controller) {
        if (cachedHandlerController.get() == controller && cachedItemHandler != null && cachedFluidHandler != null) return;
        WeakReference<IQuantumController> ref = new WeakReference<>(controller);
        cachedHandlerController = ref;
        BooleanSupplier serving = () -> {
            IQuantumController current = ref.get();
            return current != null && isProxyServing(current);
        };
        IntSupplier gen = () -> {
            IQuantumController current = ref.get();
            return current instanceof MetaTileEntityQuantumStorageController c ? c.getHandlerGeneration() : 0;
        };
        Supplier<IItemHandler> items = () -> {
            IQuantumController current = ref.get();
            if (current == null) {
                return MetaTileEntityQuantumStorageController.EMPTY_ITEM;
            }
            return current instanceof MetaTileEntityQuantumStorageController c ?
                    c.getBackingItemHandler() : current.getHandler().getItemDelegate();
        };
        Supplier<IMultipleTankHandler> fluids = () -> {
            IQuantumController current = ref.get();
            if (current == null) {
                return MetaTileEntityQuantumStorageController.EMPTY_TANK;
            }
            return current instanceof MetaTileEntityQuantumStorageController c ?
                    c.getBackingFluidHandler() : current.getHandler().getFluidDelegate();
        };
        cachedItemHandler = new GuardedItemHandler(serving, items);
        cachedFluidHandler = new GuardedMultipleTankHandler(serving, gen, fluids);
    }

    private void clearCachedProxyHandlers() {
        cachedHandlerController.clear();
        cachedItemHandler = null;
        cachedFluidHandler = null;
    }
}
