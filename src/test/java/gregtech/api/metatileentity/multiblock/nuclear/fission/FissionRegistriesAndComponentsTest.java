package gregtech.api.metatileentity.multiblock.nuclear.fission;

import gregtech.api.capability.ICoolantHandler;
import gregtech.api.metatileentity.multiblock.nuclear.fission.ModeratorRegistry.ModeratorInfo;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.ControlRod;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.CoolantChannel;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.FuelRod;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.Moderator;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.ReactorComponent;
import gregtech.api.unification.material.properties.IFissionFuelStats;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class FissionRegistriesAndComponentsTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void coolantRegistry_mapsForwardInverseAndAllCoolants() {
        ResourceLocation tex = new ResourceLocation("gregtech", "test_reg_coolant");
        Fluid fluid = new Fluid("fission_reg_test_fluid", tex, tex);
        ICoolantStats stats = Mockito.mock(ICoolantStats.class);
        CoolantRegistry.registerCoolant(fluid, stats);
        assertSame(stats, CoolantRegistry.getCoolant(fluid));
        assertSame(fluid, CoolantRegistry.originalFluid(stats));
        assertTrue(CoolantRegistry.getAllCoolants().contains(fluid));
        assertNull(CoolantRegistry.getCoolant(new Fluid("fission_unreg_fluid", tex, tex)));
    }

    @Test
    void fissionFuelRegistry_copiesItemKeyAndResolvesById() {
        IFissionFuelStats fuel = Mockito.mock(IFissionFuelStats.class);
        when(fuel.getId()).thenReturn("test_fission_fuel_id");
        ItemStack source = new ItemStack(Items.BLAZE_ROD, 3, 2);
        FissionFuelRegistry.registerFuel(source, fuel);
        source.setItemDamage(9);
        assertSame(fuel, FissionFuelRegistry.getFissionFuel("test_fission_fuel_id"));
        assertSame(fuel, FissionFuelRegistry.getFissionFuel(new ItemStack(Items.BLAZE_ROD, 1, 2)));
        assertNull(FissionFuelRegistry.getFissionFuel(new ItemStack(Items.BLAZE_ROD, 1, 9)));
        assertTrue(FissionFuelRegistry.getAllFissionableRods().stream()
                .anyMatch(s -> s.getItem() == Items.BLAZE_ROD && s.getItemDamage() == 2));
    }

    @Test
    void moderatorRegistryAndStats_registerAndSupportNullSafeEquality() {
        Block block = new Block(Material.ROCK).setRegistryName("gregtech", "test_mod_reg_block");
        ItemBlock itemBlock = new ItemBlock(block);
        ModeratorStats stats = ModeratorStats.builder()
                .maxTemperature(1900).moderationFactor(1.4).absorptionFactor(0.2).build();
        ModeratorRegistry.registerModerator(new ItemStack(itemBlock), stats);
        assertSame(stats, ModeratorRegistry.getModerator(block.getDefaultState()));
        ModeratorRegistry.registerModerator(block.getDefaultState(), stats);
        assertEquals(1900, stats.getMaxTemperature());
        assertEquals(1.4, stats.getModerationFactor(), 1e-9);
        assertEquals(0.2, stats.getAbsorptionFactor(), 1e-9);

        ModeratorInfo nullA = new ModeratorInfo(null, 0);
        ModeratorInfo nullB = new ModeratorInfo(null, 0);
        ModeratorInfo diffMeta = new ModeratorInfo(null, 1);
        ModeratorInfo diffReg = new ModeratorInfo(block.getRegistryName(), 0);
        ModeratorInfo otherReg = new ModeratorInfo(new ResourceLocation("gregtech", "other_mod_block"), 0);
        assertTrue(nullA.equals(nullA));
        assertEquals(nullA, nullB);
        assertEquals(nullA.hashCode(), nullB.hashCode());
        assertNotEquals(nullA, diffMeta);
        assertNotEquals(diffReg, otherReg);
        assertFalse(nullA.equals("other"));
        assertTrue(ModeratorRegistry.getAllModerators().contains(diffReg));
    }

    @Test
    void controlRod_guardsZeroOrNonFiniteWeightsAndComputesTippedFactor() {
        ControlRod normal = new ControlRod(5000, false, 1.0, 800);
        ControlRod tipped = new ControlRod(5000, true, 1.0, 800);
        normal.setWeight(4.0);
        tipped.setWeight(4.0);
        ControlRod.normalizeWeights(Collections.singletonList(normal), 0.0, 2.0);
        assertEquals(0.0, normal.getWeight(), 1e-9);
        normal.setWeight(4.0);
        ControlRod.normalizeWeights(Collections.singletonList(normal), 4.0, Double.NaN);
        assertEquals(0.0, normal.getWeight(), 1e-9);

        normal.addFuelRodPair();
        normal.computeWeightFromFuelRodMap();
        assertEquals(4.0, normal.getWeight(), 1e-9);
        ControlRod.normalizeWeights(Arrays.asList(normal, tipped), 8.0, 4.0);
        assertEquals(2.0, normal.getWeight(), 1e-9);
        assertEquals(2.0, tipped.getWeight(), 1e-9);
        assertEquals(4.0, normal.getAbsorptionFactor(true, true), 1e-9);
        assertEquals(0.0, normal.getAbsorptionFactor(false, false), 1e-9);
        assertEquals(-0.2, ControlRod.controlRodFactor(Collections.singletonList(tipped), 0.3), 1e-9);
        assertTrue(ControlRod.controlRodFactor(Collections.singletonList(tipped), 0.9) > 0.0);
        assertEquals(1.0, ControlRod.controlRodFactor(Collections.singletonList(normal), 0.5), 1e-9);
    }

    @Test
    void coolantChannelAndFuelRod_exposeStatsAndDepletion() {
        ICoolantStats coolant = Mockito.mock(ICoolantStats.class);
        when(coolant.getModeratorFactor()).thenReturn(0.5);
        when(coolant.getSlowAbsorptionFactor()).thenReturn(0.3);
        when(coolant.getFastAbsorptionFactor()).thenReturn(0.1);
        ICoolantHandler handler = Mockito.mock(ICoolantHandler.class);
        CoolantChannel channel = new CoolantChannel(1500, 1.0, coolant, 100, handler, handler);
        channel.addWeight(2.5);
        assertEquals(2.5, channel.getWeight(), 1e-9);
        assertEquals(0.3, channel.getAbsorptionFactor(false, true), 1e-9);
        assertEquals(0.1, channel.getAbsorptionFactor(false, false), 1e-9);

        IFissionFuelStats fuel = Mockito.mock(IFissionFuelStats.class);
        ItemStack depleted = new ItemStack(Items.COAL);
        when(fuel.getDuration()).thenReturn(500);
        when(fuel.getNeutronGenerationTime()).thenReturn(1.8);
        when(fuel.getMaxTemperature()).thenReturn(1700);
        when(fuel.getDepletedFuel(0.25)).thenReturn(depleted);
        FuelRod rod = new FuelRod(1600, 1.0, fuel, 650);
        rod.setFuel(fuel);
        rod.setThermalProportion(0.25);
        assertEquals(500.0, rod.getDuration(), 1e-9);
        assertEquals(1.8, rod.getNeutronGenerationTime(), 1e-9);
        assertEquals(1700.0, rod.getMaxTemperature(), 1e-9);
        assertSame(depleted, rod.getDepletedFuel());
    }

    @Test
    void moderatorAndBaseComponent_exposeAbsorptionAndDistance() {
        Moderator mod = new Moderator(ModeratorStats.builder()
                .maxTemperature(1800).moderationFactor(1.2).absorptionFactor(0.4).build(), 0.5, 300);
        ReactorComponent base = new ReactorComponent(0, 1, 1, 1, true);
        assertEquals(0.0, base.getAbsorptionFactor(true, true), 1e-9);
        assertEquals(0.4, mod.getAbsorptionFactor(false, false), 1e-9);
        base.setPos(1, 2);
        mod.setPos(4, 6);
        assertEquals(5.0, base.getDistance(mod), 1e-9);
        assertTrue(base.isValid());
        assertFalse(base.samePositionAs(mod));
        mod.setPos(1, 6);
        assertFalse(base.samePositionAs(mod));
        mod.setPos(1, 2);
        assertTrue(base.samePositionAs(mod));
    }
}
