package gregtech.common.metatileentities.storage;

import gregtech.api.capability.DualHandler;
import gregtech.api.capability.IFilter;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.IMultipleTankHandler.ITankEntry;
import gregtech.api.capability.IQuantumController;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.gui.ModularUI;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.util.GTUtility;
import gregtech.client.renderer.texture.Textures;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.ColourMultiplier;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class MetaTileEntityQuantumProxy extends MetaTileEntityQuantumStorage<DualHandler> {

    private static final IFluidTankProperties[] NO_PROPERTIES = new IFluidTankProperties[0];
    private static final IMultipleTankHandler EMPTY_TANKS = new FluidTankList(false);

    private ProxyConnection connection;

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

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getCapability(Capability<T> capability, EnumFacing side) {
        if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ||
                capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) {
            var controller = resolveLiveController();
            if (controller != null && controller.getCapability(capability, side) != null) {
                var views = viewsFor(controller);
                EnumFacing viewSide = controller.getClass() == MetaTileEntityQuantumStorageController.class ? null : side;
                int index = viewSide == null ? EnumFacing.VALUES.length : viewSide.getIndex();
                if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
                    if (views.items[index] == null) views.items[index] = new ProxyItemHandler(views, viewSide, true);
                    return (T) views.items[index];
                }
                if (views.fluids[index] == null) views.fluids[index] = new ProxyFluidHandler(views, viewSide, true);
                return (T) views.fluids[index];
            }
        }
        return super.getCapability(capability, side);
    }

    @Override
    public void setConnected(IQuantumController controller) {
        if (connection != null && connection.owner.get() != controller) connection = null;
        super.setConnected(controller);
    }

    @Override
    public void setDisconnected() {
        connection = null;
        super.setDisconnected();
        MetaTileEntityQuantumStorageController.notifyCapabilityNeighbors(getWorld(), getPos());
    }

    @Override
    public Type getType() {
        return Type.PROXY;
    }

    @Override
    public DualHandler getTypeValue() {
        var controller = resolveLiveController();
        var handler = controller == null ? null : controller.getHandler();
        if (handler == null) return null;
        var views = viewsFor(controller);
        if (views.dual == null) {
            views.dual = new ProxyDualHandler(new ProxyItemHandler(views, null, false),
                    new ProxyFluidHandler(views, null, false), handler.isExport());
        }
        return views.dual;
    }

    private ProxyConnection viewsFor(IQuantumController controller) {
        if (connection == null || connection.owner.get() != controller) connection = new ProxyConnection(controller);
        return connection;
    }

    @Nullable
    private IQuantumController resolveLiveController() {
        World world = getWorld();
        if (!isQuantumOnline() || world == null || world.isRemote || !GTUtility.isChunkOnline(world, getPos()) ||
                GTUtility.getOnlineMetaTileEntity(world, getPos()) != this) return null;
        var controller = getPoweredController();
        if (controller instanceof MetaTileEntityQuantumStorageController owner) {
            return owner.getStorage(getPos()) == this ? owner : null;
        }
        if (controller != null && !controller.isActiveStorage(getPos())) {
            return null;
        }
        return controller;
    }

    @Nullable
    private IQuantumController getPoweredController() {
        if (!isConnected() || !GTUtility.isChunkOnline(getWorld(), getControllerPos())) return null;
        var controller = getQuantumController();
        return controller != null && controller.isPowered() ? controller : null;
    }

    private final class ProxyConnection {

        private final WeakReference<IQuantumController> owner;
        private final ProxyItemHandler[] items = new ProxyItemHandler[EnumFacing.VALUES.length + 1];
        private final ProxyFluidHandler[] fluids = new ProxyFluidHandler[EnumFacing.VALUES.length + 1];
        private DualHandler dual;

        private ProxyConnection(IQuantumController owner) {
            this.owner = new WeakReference<>(owner);
        }

        @Nullable
        private IQuantumController resolve() {
            if (connection != this) return null;
            var live = resolveLiveController();
            return connection == this && live == owner.get() ? live : null;
        }
    }

    private static final class ProxyDualHandler extends DualHandler {

        private ProxyDualHandler(ProxyItemHandler items, ProxyFluidHandler fluids, boolean export) {
            super(items, EMPTY_TANKS, export);
            fluidDelegate = fluids;
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return itemDelegate.isItemValid(slot, stack);
        }

        @Override
        public @NotNull List<ITankEntry> getFluidTanks() {
            return fluidDelegate.getFluidTanks();
        }

        @Override
        public @NotNull ITankEntry getTankAt(int index) {
            return fluidDelegate.getTankAt(index);
        }
    }

    private static final class ProxyItemHandler implements IItemHandlerModifiable, IQuantumController.InventoryView {

        private final ProxyConnection connection;
        private final EnumFacing side;
        private final boolean fromCapability;
        private final Object fallbackIdentity = new Object();

        private ProxyItemHandler(ProxyConnection connection, EnumFacing side, boolean fromCapability) {
            this.connection = connection;
            this.side = side;
            this.fromCapability = fromCapability;
        }

        @Override
        public @Nullable Object getInventoryIdentity() {
            var controller = connection.resolve();
            if (controller == null) return null;
            Object identity = controller.getInventoryIdentity();
            return identity == null ? fallbackIdentity : identity;
        }

        @Override
        public boolean isDirectControllerView() {
            return false;
        }

        @Nullable
        private IItemHandler delegate() {
            var controller = connection.resolve();
            if (controller == null) return null;
            if (fromCapability) return controller.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, side);
            var handler = controller.getHandler();
            return handler == null ? null : handler.getItemDelegate();
        }

        @Override
        public int getSlots() {
            var delegate = delegate();
            return delegate == null ? 0 : delegate.getSlots();
        }

        @Override
        public @NotNull ItemStack getStackInSlot(int slot) {
            var delegate = delegate();
            return delegate == null ? ItemStack.EMPTY : delegate.getStackInSlot(slot);
        }

        @Override
        public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            var delegate = delegate();
            return delegate == null ? stack : delegate.insertItem(slot, stack, simulate);
        }

        @Override
        public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            var delegate = delegate();
            return delegate == null ? ItemStack.EMPTY : delegate.extractItem(slot, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            var delegate = delegate();
            return delegate == null ? 0 : delegate.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            var delegate = delegate();
            return delegate != null && delegate.isItemValid(slot, stack);
        }

        @Override
        public void setStackInSlot(int slot, @NotNull ItemStack stack) {
            if (delegate() instanceof IItemHandlerModifiable modifiable) modifiable.setStackInSlot(slot, stack);
        }
    }

    private static final class ProxyFluidHandler implements IMultipleTankHandler {

        private final ProxyConnection connection;
        private final EnumFacing side;
        private final boolean fromCapability;
        private final ITankEntry emptyEntry = new ProxyTankEntry(this, null);
        private List<ITankEntry> sourceTanks = Collections.emptyList();
        private List<ITankEntry> tanks = Collections.emptyList();
        private final ProxyTankProperties properties = new ProxyTankProperties();

        private ProxyFluidHandler(ProxyConnection connection, EnumFacing side, boolean fromCapability) {
            this.connection = connection;
            this.side = side;
            this.fromCapability = fromCapability;
        }

        @Nullable
        private IFluidHandler delegate() {
            var controller = connection.resolve();
            if (controller == null) return null;
            if (fromCapability) return controller.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, side);
            var handler = controller.getHandler();
            return handler == null ? null : handler.getFluidDelegate();
        }

        @Override
        public IFluidTankProperties[] getTankProperties() {
            var delegate = delegate();
            return delegate == null ? NO_PROPERTIES : properties.wrap(connection, delegate.getTankProperties());
        }

        @Override
        public int fill(FluidStack resource, boolean doFill) {
            var delegate = delegate();
            return delegate == null ? 0 : delegate.fill(resource, doFill);
        }

        @Override
        public FluidStack drain(FluidStack resource, boolean doDrain) {
            var delegate = delegate();
            return delegate == null ? null : delegate.drain(resource, doDrain);
        }

        @Override
        public FluidStack drain(int maxDrain, boolean doDrain) {
            var delegate = delegate();
            return delegate == null ? null : delegate.drain(maxDrain, doDrain);
        }

        @Override
        public @NotNull List<ITankEntry> getFluidTanks() {
            if (!(delegate() instanceof IMultipleTankHandler multiple)) return Collections.emptyList();
            List<ITankEntry> current = multiple.getFluidTanks();
            if (current != sourceTanks) {
                sourceTanks = current;
                List<ITankEntry> entries = new ArrayList<>(current.size());
                for (ITankEntry entry : current) {
                    entries.add(new ProxyTankEntry(this, entry));
                }
                tanks = Collections.unmodifiableList(entries);
            }
            return tanks;
        }

        @Override
        public int getTanks() {
            return getFluidTanks().size();
        }

        @Override
        public @NotNull ITankEntry getTankAt(int index) {
            List<ITankEntry> entries = getFluidTanks();
            return index >= 0 && index < entries.size() ? entries.get(index) : emptyEntry;
        }

        @Override
        public boolean allowSameFluidFill() {
            return delegate() instanceof IMultipleTankHandler multiple && multiple.allowSameFluidFill();
        }
    }

    private static final class ProxyTankEntry implements IMultipleTankHandler.ITankEntry, IFilter<FluidStack> {

        private final ProxyFluidHandler parent;
        private final ITankEntry entry;
        private final ProxyTankProperties properties = new ProxyTankProperties();

        private ProxyTankEntry(ProxyFluidHandler parent, @Nullable ITankEntry entry) {
            this.parent = parent;
            this.entry = entry;
        }

        @Nullable
        private ITankEntry delegate() {
            return parent.connection.resolve() == null ? null : entry;
        }

        @Override
        public @NotNull IMultipleTankHandler getParent() {
            return parent;
        }

        @Override
        public @NotNull IFluidTank getDelegate() {
            return this;
        }

        @Override
        public boolean allowSameFluidFill() {
            var delegate = delegate();
            return delegate != null && delegate.allowSameFluidFill();
        }

        @Override
        public IFilter<FluidStack> getFilter() {
            var delegate = delegate();
            return delegate != null && delegate.getFilter() != null ? this : null;
        }

        @Override
        public boolean test(@NotNull FluidStack stack) {
            var delegate = delegate();
            var filter = delegate == null ? null : delegate.getFilter();
            return filter != null && filter.test(stack);
        }

        @Override
        public int getPriority() {
            var delegate = delegate();
            var filter = delegate == null ? null : delegate.getFilter();
            return filter == null ? IFilter.noPriority() : filter.getPriority();
        }

        @Override
        public @NotNull NBTTagCompound serializeNBT() {
            var delegate = delegate();
            return delegate == null ? new NBTTagCompound() : delegate.serializeNBT().copy();
        }

        @Override
        public void deserializeNBT(NBTTagCompound nbt) {
            var delegate = delegate();
            if (delegate != null) delegate.deserializeNBT(nbt.copy());
        }

        @Override
        public FluidStack getFluid() {
            var delegate = delegate();
            return delegate == null ? null : copyFluid(delegate.getFluid());
        }

        @Override
        public int getFluidAmount() {
            var delegate = delegate();
            return delegate == null ? 0 : delegate.getFluidAmount();
        }

        @Override
        public int getCapacity() {
            var delegate = delegate();
            return delegate == null ? 0 : delegate.getCapacity();
        }

        @Override
        public FluidTankInfo getInfo() {
            return new FluidTankInfo(getFluid(), getCapacity());
        }

        @Override
        public IFluidTankProperties[] getTankProperties() {
            var delegate = delegate();
            return delegate == null ? NO_PROPERTIES : properties.wrap(parent.connection, delegate.getTankProperties());
        }

        @Override
        public int fill(FluidStack resource, boolean doFill) {
            var delegate = delegate();
            return delegate == null ? 0 : delegate.fill(resource, doFill);
        }

        @Override
        public FluidStack drain(FluidStack resource, boolean doDrain) {
            var delegate = delegate();
            return delegate == null ? null : delegate.drain(resource, doDrain);
        }

        @Override
        public FluidStack drain(int maxDrain, boolean doDrain) {
            var delegate = delegate();
            return delegate == null ? null : delegate.drain(maxDrain, doDrain);
        }
    }

    private static FluidStack copyFluid(@Nullable FluidStack stack) {
        return stack == null ? null : stack.copy();
    }

    private static final class ProxyTankProperties {

        private ProxyTankProperty[] views = new ProxyTankProperty[0];

        private IFluidTankProperties[] wrap(ProxyConnection connection, IFluidTankProperties[] properties) {
            if (properties.length != views.length) views = new ProxyTankProperty[properties.length];
            for (int i = 0; i < properties.length; i++) {
                if (views[i] == null || views[i].source != properties[i]) {
                    views[i] = new ProxyTankProperty(connection, properties[i]);
                }
            }
            return views.length == 0 ? NO_PROPERTIES : Arrays.copyOf(views, views.length, IFluidTankProperties[].class);
        }
    }

    private static final class ProxyTankProperty implements IFluidTankProperties {

        private final ProxyConnection connection;
        private final IFluidTankProperties source;

        private ProxyTankProperty(ProxyConnection connection, IFluidTankProperties source) {
            this.connection = connection;
            this.source = source;
        }

        @Nullable
        private IFluidTankProperties delegate() {
            return connection.resolve() == null ? null : source;
        }

        @Override
        public FluidStack getContents() {
            var property = delegate();
            return property == null ? null : copyFluid(property.getContents());
        }

        @Override
        public int getCapacity() {
            var property = delegate();
            return property == null ? 0 : property.getCapacity();
        }

        @Override
        public boolean canFill() {
            var property = delegate();
            return property != null && property.canFill();
        }

        @Override
        public boolean canDrain() {
            var property = delegate();
            return property != null && property.canDrain();
        }

        @Override
        public boolean canFillFluidType(FluidStack stack) {
            var property = delegate();
            return property != null && property.canFillFluidType(stack);
        }

        @Override
        public boolean canDrainFluidType(FluidStack stack) {
            var property = delegate();
            return property != null && property.canDrainFluidType(stack);
        }
    }
}
