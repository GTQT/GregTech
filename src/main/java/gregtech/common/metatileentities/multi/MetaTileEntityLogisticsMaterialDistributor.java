package gregtech.common.metatileentities.multi;

import gregtech.api.capability.DualHandler;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.capability.impl.GhostCircuitItemStackHandler;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.MultiblockWithDisplayBase;
import gregtech.api.pattern.FormedStructureView;
import gregtech.api.pattern.casing.DeclarativePatternBuilder;
import gregtech.api.pattern.casing.GTStructureChannels;
import gregtech.api.pattern.element.Elements;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.unification.material.Materials;
import gregtech.api.util.GTLog;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.client.renderer.texture.Textures;
import gregtech.common.blocks.BlockMetalCasing;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.core.sound.GTSoundEvents;

import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

import static gregtech.api.util.RelativeDirection.*;

/**
 * Distributes items and fluids by slot index: the x-th slot of the concatenated input item inventory is sent to the
 * x-th item export port, and the x-th input fluid tank is sent to the x-th fluid export tank. Slots without a
 * corresponding output port stay in the input instead of being redirected to another port.
 * <p>
 * Ghost circuit slots exposed by item buses and fluid hatches are configuration, not storage, and are therefore
 * excluded from the input slot sequence.
 */
public class MetaTileEntityLogisticsMaterialDistributor extends MultiblockWithDisplayBase {

    protected IItemHandlerModifiable inputInventory;
    protected IMultipleTankHandler inputFluidInventory;

    List<IFluidTank> outputFluidTanks = Collections.emptyList();
    List<IItemHandlerModifiable> outputItemHandlers = Collections.emptyList();

    public MetaTileEntityLogisticsMaterialDistributor(ResourceLocation metaTileEntityId) {
        super(metaTileEntityId);
    }

    public static IBlockState getCasingState() {
        return MetaBlocks.METAL_CASING.getState(BlockMetalCasing.MetalCasingType.STAINLESS_CLEAN);
    }

    @Override
    protected void updateFormedValid() {
        distributeItems();
        distributeFluids();
    }

    /**
     * The x-th input slot is only ever sent to the x-th export item port. Slots past the last export port are left
     * untouched.
     */
    private void distributeItems() {
        if (inputInventory == null || outputItemHandlers.isEmpty()) return;
        int slotLimit = Math.min(inputInventory.getSlots(), outputItemHandlers.size());
        for (int slot = 0; slot < slotLimit; slot++) {
            ItemStack source = inputInventory.getStackInSlot(slot);
            if (source.isEmpty()) continue;

            IItemHandler target = outputItemHandlers.get(slot);
            ItemStack simulatedRemainder = insertItem(target, source.copy(), true);
            int movable = source.getCount() - simulatedRemainder.getCount();
            if (movable <= 0) continue;

            ItemStack extracted = inputInventory.extractItem(slot, movable, false);
            if (extracted.isEmpty()) continue;
            ItemStack leftover = insertItem(target, extracted, false);
            if (!leftover.isEmpty()) {
                // The simulation promised room, so returning the remainder keeps the items in the input slot.
                inputInventory.insertItem(slot, leftover, false);
            }
        }
    }

    /**
     * The x-th input fluid tank is only ever sent to the x-th export fluid tank.
     */
    private void distributeFluids() {
        if (inputFluidInventory == null || outputFluidTanks.isEmpty()) return;
        int tankLimit = Math.min(inputFluidInventory.getTanks(), outputFluidTanks.size());
        for (int index = 0; index < tankLimit; index++) {
            IMultipleTankHandler.ITankEntry sourceTank = inputFluidInventory.getTankAt(index);
            FluidStack source = sourceTank.getFluid();
            if (source == null || source.amount <= 0) continue;

            IFluidTank targetTank = outputFluidTanks.get(index);
            int capacity = targetTank.getCapacity() - targetTank.getFluidAmount();
            if (capacity <= 0) continue;
            FluidStack targetContents = targetTank.getFluid();
            if (targetContents != null && !targetContents.isFluidEqual(source)) continue;

            int amount = Math.min(source.amount, capacity);
            if (amount <= 0) continue;

            FluidStack drained = sourceTank.drain(amount, true);
            if (drained == null || drained.amount <= 0) continue;
            int filled = targetTank.fill(drained, true);
            if (filled < drained.amount) {
                sourceTank.fill(new FluidStack(drained.getFluid(), drained.amount - filled), true);
            }
        }
    }

    @Override
    protected void formStructure(@NotNull FormedStructureView formed) {
        formStructureWithDisplay(formed);
        outputFluidTanks = getAbilities(MultiblockAbility.EXPORT_FLUIDS);
        outputItemHandlers = getAbilities(MultiblockAbility.EXPORT_ITEMS);

        List<IItemHandlerModifiable> importItemHandlers = getAbilities(MultiblockAbility.IMPORT_ITEMS);
        this.inputInventory = new ItemHandlerList(collectItemStorageHandlers(importItemHandlers));
        this.inputFluidInventory = createInputFluidHandler();

        if (this.inputInventory.getSlots() > outputItemHandlers.size()) {
            GTLog.logger.warn(
                    "Logistics Material Distributor at {} has {} input item slots but only {} export item ports; " +
                            "input slots beyond the last port will not be transferred",
                    getPos(), this.inputInventory.getSlots(), outputItemHandlers.size());
        }
        if (inputFluidInventory.getTanks() > outputFluidTanks.size()) {
            GTLog.logger.warn(
                    "Logistics Material Distributor at {} has {} input fluid tanks but only {} export fluid tanks; " +
                            "input tanks beyond the last tank will not be transferred",
                    getPos(), inputFluidInventory.getTanks(), outputFluidTanks.size());
        }
    }

    /**
     * Orders parts from the bottom of the structure upwards, so the x-th export port is a stable physical position
     * instead of depending on {@link BlockPos#hashCode()}.
     */
    @Override
    protected Function<BlockPos, Integer> multiblockPartSorter() {
        return UP.getSorter(getFrontFacing(), getUpwardsFacing(), isFlipped());
    }

    /**
     * Collects the storage handlers behind the import item abilities in port order. Ghost circuit handlers are
     * dropped so that configuring a circuit never shifts the slot index or ships the circuit item.
     */
    @NotNull
    private static List<IItemHandlerModifiable> collectItemStorageHandlers(
                                                      @NotNull List<IItemHandlerModifiable> importPorts) {
        List<IItemHandlerModifiable> storageHandlers = new ArrayList<>(importPorts.size());
        for (IItemHandlerModifiable port : importPorts) {
            collectItemStorageHandlers(port, storageHandlers);
        }
        return storageHandlers;
    }

    private static void collectItemStorageHandlers(@NotNull IItemHandler handler,
                                                   @NotNull List<IItemHandlerModifiable> storageHandlers) {
        if (handler instanceof GhostCircuitItemStackHandler) {
            return;
        }
        if (handler instanceof ItemHandlerList handlerList) {
            for (IItemHandler backingHandler : handlerList.getBackingHandlers()) {
                collectItemStorageHandlers(backingHandler, storageHandlers);
            }
            return;
        }
        if (handler instanceof DualHandler dualHandler) {
            collectItemStorageHandlers(dualHandler.getItemDelegate(), storageHandlers);
            return;
        }
        if (handler instanceof IItemHandlerModifiable modifiable) {
            storageHandlers.add(modifiable);
        }
    }

    /**
     * Combines plain fluid import hatches with the fluid tanks exposed by dual import ports.
     */
    @NotNull
    private IMultipleTankHandler createInputFluidHandler() {
        List<IFluidTank> inputTanks = new ArrayList<>(getAbilities(MultiblockAbility.IMPORT_FLUIDS));
        for (IItemHandlerModifiable handler : getAbilities(MultiblockAbility.IMPORT_ITEMS)) {
            if (handler instanceof IMultipleTankHandler tankHandler) {
                inputTanks.addAll(tankHandler.getFluidTanks());
            }
        }
        return new FluidTankList(false, inputTanks);
    }

    private ItemStack insertItem(IItemHandler handler, ItemStack stack, boolean simulate) {
        if (handler == null || stack.isEmpty()) return stack;

        ItemStack remaining = stack.copy();

        for (int i = 0; i < handler.getSlots() && !remaining.isEmpty(); i++) {
            remaining = handler.insertItem(i, remaining, simulate);
        }

        return remaining;
    }

    @Override
    protected StructureDefinition<?> createStructureDefinition() {
        return DeclarativePatternBuilder.start(RIGHT, BACK, UP)
                .piece("header")
                .aisle("ISI", "OEO")
                .aisle("XXX", "OEO")
                .aisle("XXX", "OEO")
                .aisle("XXX", "OEO")
                .repeatablePiece("body", 6, 12)
                .aisle(" F ", "XEX")
                .withAisleChannel(GTStructureChannels.STRUCTURE_HEIGHT.getName())
                .self('S', MetaTileEntityLogisticsMaterialDistributor.class)
                .where('I', Elements.chain(
                        Elements.withDefaultCandidate(
                                Elements.abilities(MultiblockAbility.IMPORT_ITEMS, MultiblockAbility.IMPORT_FLUIDS),
                                () -> MetaTileEntities.ITEM_IMPORT_BUS[0]),
                        Elements.block(getCasingState())))
                .where('O', Elements.chain(
                        Elements.withDefaultCandidate(
                                Elements.abilities(MultiblockAbility.EXPORT_FLUIDS),
                                () -> MetaTileEntities.FLUID_EXPORT_HATCH[0]),
                        Elements.block(getCasingState())))
                .where('E', Elements.chain(
                        Elements.withDefaultCandidate(
                                Elements.abilities(MultiblockAbility.EXPORT_ITEMS),
                                () -> MetaTileEntities.ITEM_EXPORT_BUS[0]),
                        Elements.block(getCasingState())))
                .frames('F', Materials.StainlessSteel)
                .any(' ')
                .casing('X', getCasingState())
                .buildStructureDefinition();
    }

    @Override
    @NotNull
    public EnumFacing getPreviewFrontFacing() {
        return EnumFacing.SOUTH;
    }

    @Override
    public boolean hasMaintenanceMechanics() {
        return false;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public ICubeRenderer getBaseTexture(IMultiblockPart sourcePart) {
        return Textures.CLEAN_STAINLESS_STEEL_CASING;
    }

    @Override
    public SoundEvent getBreakdownSound() {
        return GTSoundEvents.BREAKDOWN_ELECTRICAL;
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
        return new MetaTileEntityLogisticsMaterialDistributor(metaTileEntityId);
    }

    @SideOnly(Side.CLIENT)
    @Override
    protected @NotNull ICubeRenderer getFrontOverlay() {
        return Textures.HPCA_OVERLAY;
    }

    @Override
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {
        super.renderMetaTileEntity(renderState, translation, pipeline);
        getFrontOverlay().renderOrientedState(renderState, translation, pipeline, getFrontFacing(), this.isActive(),
                false);
    }
}
