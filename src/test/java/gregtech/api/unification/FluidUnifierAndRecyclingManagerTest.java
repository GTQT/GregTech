package gregtech.api.unification;

import gregtech.api.GregTechAPI;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.stack.ItemAndMetadata;
import gregtech.api.unification.stack.MaterialStack;
import gregtech.api.unification.stack.RecyclingData;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static gregtech.api.GTValues.W;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FluidUnifierAndRecyclingManagerTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void cleanup() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    private static Material stubMaterial(String name) {
        return new Material(new ResourceLocation("test", name)) {};
    }

    @Test
    void fluidUnifierMatchesByFluidNameAndSupportsOverwriteAndUnregister() {
        Fluid f1 = new Fluid("ut_unifier_fluid_alpha", null, null);
        Fluid f1SameName = new Fluid("ut_unifier_fluid_alpha", null, null);
        Material m1 = stubMaterial("fluid_alpha_a");
        Material m2 = stubMaterial("fluid_alpha_b");
        try {
            assertNull(FluidUnifier.getMaterialFromFluid(f1));
            FluidUnifier.registerFluid(f1, m1);
            assertSame(m1, FluidUnifier.getMaterialFromFluid(f1SameName));
            FluidUnifier.registerFluid(f1SameName, m2);
            assertSame(m2, FluidUnifier.getMaterialFromFluid(f1));
        } finally {
            FluidUnifier.unregisterFluid(f1);
        }
        assertNull(FluidUnifier.getMaterialFromFluid(f1));
    }

    @Test
    void recyclingManagerRegistersGetsAndRemovesByItemStack() {
        RecyclingManager manager = new RecyclingManager();
        ItemStack stack = new ItemStack(Items.IRON_INGOT, 2, 0);
        RecyclingData data = new RecyclingData(new MaterialStack(stubMaterial("rm_iron"), 1));
        manager.registerRecyclingData(stack, data);
        assertSame(data, manager.getRecyclingData(new ItemStack(Items.IRON_INGOT, 1, 0)));
        assertNull(manager.getRecyclingData(new ItemStack(Items.GOLD_INGOT)));
        manager.removeRecyclingData(stack);
        assertNull(manager.getRecyclingData(stack));
    }

    @Test
    void recyclingManagerFallsBackToWildcardMetadata() {
        RecyclingManager manager = new RecyclingManager();
        RecyclingData wildcardData = new RecyclingData(new MaterialStack(stubMaterial("rm_dye"), 1));
        RecyclingData exactData = new RecyclingData(new MaterialStack(stubMaterial("rm_dye_red"), 2));
        manager.registerRecyclingData(new ItemAndMetadata(Items.DYE, W), wildcardData);
        manager.registerRecyclingData(new ItemAndMetadata(Items.DYE, 1), exactData);
        assertSame(wildcardData, manager.getRecyclingData(new ItemStack(Items.DYE, 1, 5)));
        assertSame(exactData, manager.getRecyclingData(new ItemStack(Items.DYE, 1, 1)));
    }

    @Test
    void recyclingManagerIgnoresEmptyStacksAndIteratesEntries() {
        RecyclingManager manager = new RecyclingManager();
        RecyclingData data = new RecyclingData(new MaterialStack(stubMaterial("rm_empty"), 1));
        manager.registerRecyclingData(ItemStack.EMPTY, data);
        assertNull(manager.getRecyclingData(ItemStack.EMPTY));
        manager.removeRecyclingData(ItemStack.EMPTY);

        ItemAndMetadata key = new ItemAndMetadata(Items.COAL, 0);
        manager.registerRecyclingData(key, data);
        Map<ItemAndMetadata, RecyclingData> seen = new HashMap<>();
        manager.iterate(seen::put);
        assertEquals(1, seen.size());
        assertSame(data, seen.get(key));
        assertTrue(GregTechAPI.moduleManager != null);
    }
}
