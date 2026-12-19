package gregtech.api.capability;

import gregtech.api.capability.impl.PropertyFluidFilter;
import gregtech.api.fluids.FluidState;
import gregtech.api.fluids.attribute.AttributedFluid;
import gregtech.api.fluids.attribute.FluidAttribute;
import gregtech.api.fluids.attribute.FluidAttributes;

import net.minecraft.init.Bootstrap;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IPropertyFluidFilterTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void nonAttributedGasPassesGasOnlyFilterAndUsesStackTemperature() {
        IPropertyFluidFilter<PropertyFluidFilter> gasOnly = new PropertyFluidFilter(500, true, false, false, false) {
            @Override
            public boolean canContain(@NotNull FluidState state) {
                return state == FluidState.GAS;
            }
        };
        Fluid gas = registerFluid(new Fluid("prop_filter_gas", null, null) {
            @Override
            public int getTemperature(FluidStack stack) {
                return stack.amount > 10 ? 600 : 300;
            }
        }.setGaseous(true));
        Fluid liquid = registerFluid(new Fluid("prop_filter_liquid", null, null));

        assertTrue(gasOnly.test(new FluidStack(gas, 5)));
        assertFalse(gasOnly.test(new FluidStack(gas, 20)));
        assertFalse(gasOnly.test(new FluidStack(liquid, 5)));
    }

    @Test
    void cryogenicAndNonGasProofFiltersRejectDisallowedFluids() {
        PropertyFluidFilter basic = new PropertyFluidFilter(400, false, false, false, false);
        PropertyFluidFilter cryo = new PropertyFluidFilter(400, true, false, true, false);
        Fluid cold = registerFluid(new Fluid("prop_filter_cold", null, null).setTemperature(50));
        Fluid gas = registerFluid(new Fluid("prop_filter_hot_gas", null, null).setGaseous(true).setTemperature(300));

        assertFalse(basic.test(new FluidStack(cold, 1)));
        assertTrue(cryo.test(new FluidStack(cold, 1)));
        assertFalse(basic.test(new FluidStack(gas, 1)));
        assertTrue(cryo.test(new FluidStack(gas, 1)));
    }

    @Test
    void attributedFluidChecksStateAttributesAndPlasmaIgnoresTemperature() {
        PropertyFluidFilter plasmaFilter = new PropertyFluidFilter(300, false, false, false, true);
        PropertyFluidFilter acidFilter = new PropertyFluidFilter(500, false, true, false, false);
        AttributedTestFluid plasma = (AttributedTestFluid) registerFluid(
                new AttributedTestFluid("prop_plasma", 50_000, FluidState.PLASMA, Collections.emptyList()));
        AttributedTestFluid acid = (AttributedTestFluid) registerFluid(
                new AttributedTestFluid("prop_acid", 300, FluidState.LIQUID,
                        Collections.singletonList(FluidAttributes.ACID)));

        assertTrue(plasmaFilter.test(new FluidStack(plasma, 1)));
        assertFalse(acidFilter.test(new FluidStack(plasma, 1)));
        assertTrue(acidFilter.test(new FluidStack(acid, 1)));
        assertFalse(plasmaFilter.test(new FluidStack(acid, 1)));
        assertEquals(IFilter.blacklistLikePriority(), acidFilter.getPriority());
    }

    @Test
    void propertyFluidFilterTracksOnlyTrueAttributesAndReturnsUnmodifiableView() {
        PropertyFluidFilter filter = new PropertyFluidFilter(800, true, true, false, true, true);
        Collection<FluidAttribute> view = filter.getContainedAttributes();

        assertEquals(2, view.size());
        assertTrue(filter.canContain(FluidAttributes.ACID));
        assertTrue(filter.canContain(FluidAttributes.BASE));
        assertThrows(UnsupportedOperationException.class, view::clear);

        filter.setCanContain(FluidAttributes.ACID, false);
        assertFalse(filter.canContain(FluidAttributes.ACID));
        assertEquals(1, view.size());
        assertTrue(filter.isGasProof());
        assertFalse(filter.isCryoProof());
        assertTrue(filter.isPlasmaProof());
        assertEquals(800, filter.getMaxFluidTemperature());
        assertTrue(filter.toString().contains("SimplePropertyFluidFilter"));
    }

    private static Fluid registerFluid(Fluid fluid) {
        if (FluidRegistry.getFluid(fluid.getName()) == null) {
            FluidRegistry.registerFluid(fluid);
        }
        return FluidRegistry.getFluid(fluid.getName());
    }

    private static final class AttributedTestFluid extends Fluid implements AttributedFluid {

        private final FluidState state;
        private final Collection<FluidAttribute> attributes;

        AttributedTestFluid(String name, int temp, FluidState state, Collection<FluidAttribute> attributes) {
            super(name, new ResourceLocation("gregtech", name), new ResourceLocation("gregtech", name));
            setTemperature(temp);
            this.state = state;
            this.attributes = attributes;
        }

        @Override
        public @NotNull FluidState getState() {
            return state;
        }

        @Override
        public @NotNull Collection<FluidAttribute> getAttributes() {
            return attributes;
        }

        @Override
        public void addAttribute(@NotNull FluidAttribute attribute) {}
    }
}
