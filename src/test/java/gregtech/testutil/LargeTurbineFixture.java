package gregtech.testutil;

import gregtech.api.GTValues;
import gregtech.api.capability.IRotorHolder;
import gregtech.api.capability.impl.EnergyContainerHandler;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.SteamEnergy;
import gregtech.common.items.behaviors.ItemBehaviorMath;
import gregtech.common.metatileentities.multi.electric.generator.ILargeTurbineType;
import gregtech.common.metatileentities.multi.electric.generator.LargeTurbineWorkableHandler;
import gregtech.common.metatileentities.multi.electric.generator.MetaTileEntityLargeTurbine;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityRotorHolder;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Tuple;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public final class LargeTurbineFixture extends MetaTileEntityLargeTurbine {
    public final IRotorHolder rotor;
    public final FluidTank tank = new FluidTank(Integer.MAX_VALUE);
    public final LargeTurbineWorkableHandler logic;
    private final Runnable tick;
    private int speed;
    private int damage;

    public LargeTurbineFixture(RecipeMap<?> map, int tier, int holder, String name) {
        super(new ResourceLocation("gregtech", "test_steam_turbine"), turbineType(map, tier));
        inputFluidInventory = new FluidTankList(false, tank);
        energyContainer = EnergyContainerHandler.emitterContainer(this, 1L << 40, GTValues.V[GTValues.MAX], 1);
        rotor = new MetaTileEntityRotorHolder(new ResourceLocation("gregtech", "test_holder"), holder) {
            @Override public MetaTileEntityLargeTurbine getController() { return LargeTurbineFixture.this; }
            @Override public boolean hasRotor() { return true; }
            @Override public int getRotorSpeed() { return getMaxRotorHolderSpeed(); }
            @Override public int getRotorPower() { return ItemBehaviorMath.rotorPower(LargeTurbineFixture.this.damage); }
            @Override public int getRotorEfficiency() { return ItemBehaviorMath.rotorEfficiency(LargeTurbineFixture.this.speed); }
        };
        if (holder == GTValues.MAX) installRotor(576, 64);
        else installRotor(24, 12);
        // Use a registered carrier for tank operations without mutating Forge's global fluid registry.
        Fluid namedFuel = new Fluid(name, null, null);
        class Logic extends LargeTurbineWorkableHandler {
            Logic() { super(LargeTurbineFixture.this, tier); }
            @Override protected SteamEnergy getSteamEnergy(FluidStack fuel) { return SteamEnergy.forFluid(namedFuel); }
            @Override protected Tuple<Integer, Double> getMaintenanceValues() { return new Tuple<>(0, 0.90); }
            void step() { updateRecipeProgress(); }
        }
        Logic handler = new Logic();
        logic = handler;
        tick = handler::step;
    }

    public static FluidStack water(int amount) {
        return new FluidStack(FluidRegistry.WATER, amount);
    }

    private static ILargeTurbineType turbineType(RecipeMap<?> map, int tier) {
        ILargeTurbineType type = mock(ILargeTurbineType.class);
        doReturn(map).when(type).getRecipeMap();
        when(type.getTier()).thenReturn(tier);
        return type;
    }

    public void installRotor(int speed, int damage) {
        this.speed = speed;
        this.damage = damage;
    }

    public Recipe fuel(int amount, int eut, int ticks) {
        return recipeMap.recipeBuilder().fluidInputs(water(amount)).duration(ticks).EUt(eut).build().getResult();
    }

    public void finish() {
        for (int i = 0; i < 128 && logic.getProgress() > 0; i++) tick.run();
        assertEquals(0, logic.getProgress());
    }

    public long eu() { return energyContainer.getEnergyStored(); }
    @Override public IRotorHolder getRotorHolder() { return rotor; }
}
