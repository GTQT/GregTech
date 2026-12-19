package gregtech.api.recipes.properties;

import gregtech.api.GregTechAPI;
import gregtech.api.metatileentity.multiblock.CleanroomType;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.properties.impl.CleanroomProperty;
import gregtech.api.recipes.properties.impl.ComputationProperty;
import gregtech.api.recipes.properties.impl.HeatProperty;
import gregtech.api.recipes.properties.impl.ImplosionExplosiveProperty;
import gregtech.api.recipes.properties.impl.PrimitiveProperty;
import gregtech.api.recipes.properties.impl.ScanProperty;
import gregtech.api.recipes.properties.impl.TotalComputationProperty;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagString;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipePropertiesImplTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void heatPropertyRegistersGloballyAndRoundTripsViaStorage() {
        HeatProperty prop = HeatProperty.getInstance();
        assertSame(prop, HeatProperty.getInstance());
        assertSame(prop, GregTechAPI.RECIPE_PROPERTIES.get(HeatProperty.KEY));
        assertTrue(prop.hideTotalEU());
        assertTrue(prop.hideEUt());
        assertEquals(1500, prop.deserialize(prop.serialize(1500)));

        RecipePropertyStorageImpl saved = new RecipePropertyStorageImpl();
        assertTrue(saved.store(prop, 2400));
        NBTTagCompound tag = saved.serializeNBT();

        RecipePropertyStorageImpl loaded = new RecipePropertyStorageImpl();
        loaded.deserializeNBT(tag);
        assertEquals(2400, loaded.get(prop, 0));
    }

    @Test
    void cleanroomPropertyRoundTripsAndRejectsUnknownName() {
        CleanroomProperty prop = CleanroomProperty.getInstance();
        assertSame(prop, GregTechAPI.RECIPE_PROPERTIES.get(CleanroomProperty.KEY));
        assertEquals(CleanroomType.CLEANROOM, prop.deserialize(prop.serialize(CleanroomType.CLEANROOM)));
        assertEquals(CleanroomType.STERILE_CLEANROOM,
                prop.deserialize(prop.serialize(CleanroomType.STERILE_CLEANROOM)));
        assertThrows(NullPointerException.class,
                () -> prop.deserialize(new NBTTagString("s2_unknown_cleanroom_name")));
    }

    @Test
    void computationAndTotalComputationProperties() {
        ComputationProperty comp = ComputationProperty.getInstance();
        assertSame(comp, GregTechAPI.RECIPE_PROPERTIES.get(ComputationProperty.KEY));
        assertEquals(42, comp.deserialize(comp.serialize(42)));
        assertEquals(0, comp.deserialize(comp.serialize(0)));
        assertFalse(comp.hideDuration());

        TotalComputationProperty total = TotalComputationProperty.getInstance();
        assertSame(total, GregTechAPI.RECIPE_PROPERTIES.get(TotalComputationProperty.KEY));
        assertEquals(1234, total.deserialize(total.serialize(1234)));
        assertTrue(total.hideDuration());
    }

    @Test
    void primitiveAndScanBooleanProperties() {
        PrimitiveProperty prim = PrimitiveProperty.getInstance();
        assertSame(prim, GregTechAPI.RECIPE_PROPERTIES.get(PrimitiveProperty.KEY));
        assertEquals(Boolean.TRUE, prim.deserialize(prim.serialize(true)));
        assertEquals(Boolean.FALSE, prim.deserialize(prim.serialize(false)));
        assertEquals(0, prim.getInfoHeight(true));
        assertTrue(prim.hideTotalEU());
        assertTrue(prim.hideEUt());

        ScanProperty scan = ScanProperty.getInstance();
        assertSame(scan, ScanProperty.getInstance());
        assertSame(scan, GregTechAPI.RECIPE_PROPERTIES.get(ScanProperty.KEY));
        assertEquals(Boolean.TRUE, scan.deserialize(scan.serialize(true)));
        assertEquals(Boolean.FALSE, scan.deserialize(scan.serialize(false)));
    }

    @Test
    void implosionExplosivePropertyRoundTripsCopiesAndIsHidden() {
        ImplosionExplosiveProperty prop = ImplosionExplosiveProperty.getInstance();
        assertSame(prop, GregTechAPI.RECIPE_PROPERTIES.get(ImplosionExplosiveProperty.KEY));
        assertTrue(prop.isHidden());

        ItemStack source = new ItemStack(Items.GUNPOWDER, 4);
        ItemStack restored = (ItemStack) prop.deserialize(prop.serialize(source));
        assertTrue(ItemStack.areItemStacksEqual(source, restored));

        ItemStack copied = prop.copyValue(source);
        assertNotSame(source, copied);
        copied.setCount(1);
        assertEquals(4, source.getCount());
    }
}
