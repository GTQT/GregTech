package gregtech.testutil;

import gregtech.api.capability.ICircuitRecipeInput;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.IGhostSlotConfigurable;
import gregtech.api.capability.impl.CircuitRecipeInput;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.capability.impl.GhostCircuitItemStackHandler;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.capability.impl.NotifiableFluidTank;
import gregtech.api.capability.impl.NotifiableItemStackHandler;
import gregtech.api.capability.impl.RecipeLogicEnergy;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;

import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public final class CircuitOrderMachine extends MetaTileEntity implements ICircuitRecipeInput, IGhostSlotConfigurable {

    public final GhostCircuitItemStackHandler ghost = new GhostCircuitItemStackHandler(this);
    public final ItemStackHandler items = (ItemStackHandler) importItems;
    private final ItemHandlerList view = new ItemHandlerList(items, ghost);
    private final CircuitRecipeInput input;

    @SuppressWarnings("unchecked")
    public static RecipeMap<SimpleRecipeBuilder> testMap(String name) {
        RecipeMap<?> existing = RecipeMap.getByName(name);
        return existing != null ? (RecipeMap<SimpleRecipeBuilder>) existing :
                new RecipeMap<>(name, new SimpleRecipeBuilder(), m -> null, 3, 2, 1, 1);
    }

    public CircuitOrderMachine(RecipeMap<?> map) {
        this(map, new NotifiableFluidTank(1000, null, false));
    }

    public CircuitOrderMachine(RecipeMap<?> map, FluidTank tank) {
        super(new ResourceLocation("gregtech", "test_order_machine"));
        importFluids = new FluidTankList(false, tank);
        IEnergyContainer energy = mock(IEnergyContainer.class);
        when(energy.getInputVoltage()).thenReturn(32L);
        when(energy.getEnergyStored()).thenReturn(10000L);
        when(energy.getEnergyCapacity()).thenReturn(10000L);
        new RecipeLogicEnergy(this, map == null ? testMap("test_circuit_delivery") : map, () -> energy);
        input = new CircuitRecipeInput(this, ghost, items, importFluids);
    }

    @Override
    public boolean hasGhostCircuitInventory() {
        return true;
    }

    @Override
    public void setGhostCircuitConfig(int config) {
        ghost.setCircuitValue(config);
    }

    @Override
    public int getGhostCircuitConfig() {
        return ghost.getCircuitValue();
    }

    @Override
    public void setGhostCustomStack(ItemStack stack) {
        ghost.setCustomStack(stack);
    }

    @Override
    public CircuitRecipeInput getCircuitInput() {
        return input;
    }

    @Override
    public IItemHandlerModifiable getImportItems() {
        return view;
    }

    @Override
    protected ItemStackHandler createImportItemHandler() {
        return new NotifiableItemStackHandler(this, 2, this, false);
    }

    @Override
    protected ItemStackHandler createExportItemHandler() {
        return new ItemStackHandler(2);
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
        return new CircuitOrderMachine(getRecipeLogic().getRecipeMap());
    }
}
