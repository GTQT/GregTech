package gregtech.common.items.behaviors;

import gregtech.api.GregTechAPI;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.material.properties.RotorProperty;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MaterialPartAndRotorTest {

    private static IModuleManager prevModuleManager;
    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;
    private static IMaterialRegistryManager prevMaterialManager;
    private static Material prevNeutronium;
    private static Material neutronium;
    private static Material ingotMat;
    private static Material fluidOnlyMat;
    private static StandardMetaItem metaItem;
    private static TurbineRotorBehavior rotorBehavior;
    private static ItemStack rotorStack;

    private static Material material(String name, boolean ingot, RotorProperty rotor) {
        Material mat = Mockito.mock(Material.class);
        Mockito.when(mat.getRegistryName()).thenReturn(name);
        Mockito.when(mat.hasProperty(PropertyKey.INGOT)).thenReturn(ingot);
        Mockito.when(mat.getProperty(PropertyKey.ROTOR)).thenReturn(rotor);
        return mat;
    }

    @BeforeAll
    static void init() {
        Bootstrap.register();
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) Materials.Stone = MarkerMaterials.Empty;
        prevMaterialManager = GregTechAPI.materialManager;
        prevNeutronium = Materials.Neutronium;
        neutronium = material("gregtech:neutronium", true, null);
        ingotMat = material("gregtech:test_iron", true, new RotorProperty(5.0F, 2.0F, 100));
        fluidOnlyMat = material("gregtech:test_water", false, null);
        IMaterialRegistryManager manager = Mockito.mock(IMaterialRegistryManager.class);
        Mockito.when(manager.getMaterial("gregtech:test_iron")).thenReturn(ingotMat);
        Mockito.when(manager.getMaterial("gregtech:test_water")).thenReturn(fluidOnlyMat);
        GregTechAPI.materialManager = manager;
        Materials.Neutronium = neutronium;
        rotorBehavior = new TurbineRotorBehavior();
        metaItem = new StandardMetaItem((short) 0);
        metaItem.setRegistryName("gregtech", "test_material_part_rotor_item");
        rotorStack = metaItem.addItem(1, "test_rotor").addComponents(rotorBehavior).getStackForm();
        metaItem.addItem(2, "test_rotor_plain");
    }

    @AfterAll
    static void cleanup() {
        Materials.Neutronium = prevNeutronium;
        GregTechAPI.materialManager = prevMaterialManager;
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    @Test
    void partMaterial_defaultsOnMissingUnknownAndNonIngot() {
        ItemStack plain = new ItemStack(Items.IRON_INGOT);
        assertSame(neutronium, AbstractMaterialPartBehavior.getPartMaterial(plain));

        NBTTagCompound stats = plain.getOrCreateSubCompound("GT.PartStats");
        stats.setString("Material", "gregtech:nonexistent_material_14e");
        assertSame(neutronium, AbstractMaterialPartBehavior.getPartMaterial(plain));
        stats.setString("Material", "gregtech:test_water");
        assertSame(neutronium, AbstractMaterialPartBehavior.getPartMaterial(plain));

        AbstractMaterialPartBehavior.setPartMaterial(plain, ingotMat);
        assertSame(ingotMat, AbstractMaterialPartBehavior.getPartMaterial(plain));
        assertThrows(IllegalArgumentException.class,
                () -> AbstractMaterialPartBehavior.setPartMaterial(plain, fluidOnlyMat));
    }

    @Test
    void setPartDamage_clampsToZeroAndMaxWithoutOverflow() {
        AbstractMaterialPartBehavior part = new AbstractMaterialPartBehavior() {
            @Override
            public int getPartMaxDurability(ItemStack itemStack) {
                return 100;
            }
        };
        ItemStack stack = new ItemStack(Items.IRON_INGOT);
        assertEquals(0, AbstractMaterialPartBehavior.getPartDamage(stack));
        part.setPartDamage(stack, -10);
        assertEquals(0, AbstractMaterialPartBehavior.getPartDamage(stack));
        part.setPartDamage(stack, 250);
        assertEquals(100, AbstractMaterialPartBehavior.getPartDamage(stack));
        assertEquals(1.0D, part.getDurabilityForDisplay(stack));
    }

    @Test
    void getDurabilityForDisplay_returnsZeroWhenMaxDurabilityNonPositive() {
        AbstractMaterialPartBehavior zeroMax = new AbstractMaterialPartBehavior() {
            @Override
            public int getPartMaxDurability(ItemStack itemStack) {
                return 0;
            }
        };
        ItemStack stack = new ItemStack(Items.IRON_INGOT);
        assertEquals(0.0D, zeroMax.getDurabilityForDisplay(stack));
    }

    @Test
    void rotorBehavior_computesStatsFromRotorPropertyAndDefaultsWithoutIt() {
        ItemStack withRotor = new ItemStack(Items.IRON_INGOT);
        AbstractMaterialPartBehavior.setPartMaterial(withRotor, ingotMat);
        assertEquals(ItemBehaviorMath.rotorMaxDurability(100), rotorBehavior.getPartMaxDurability(withRotor));
        assertEquals(ItemBehaviorMath.rotorEfficiency(5.0F), TurbineRotorBehavior.getRotorEfficiency(withRotor));
        assertEquals(ItemBehaviorMath.rotorPower(2.0F), TurbineRotorBehavior.getRotorPower(withRotor));
        assertEquals(1, rotorBehavior.getMaxStackSize(withRotor, 64));

        ItemStack noRotor = new ItemStack(Items.IRON_INGOT);
        assertEquals(-1, rotorBehavior.getPartMaxDurability(noRotor));
        assertEquals(-1, TurbineRotorBehavior.getRotorEfficiency(noRotor));
        assertEquals(-1, TurbineRotorBehavior.getRotorPower(noRotor));
    }

    @Test
    void applyRotorDamage_shrinksOnExhaustionAndPreventsOverflow() {
        TurbineRotorBehavior fixed = new TurbineRotorBehavior() {
            @Override
            public int getPartMaxDurability(ItemStack itemStack) {
                return 100;
            }
        };
        ItemStack stack = new ItemStack(Items.IRON_INGOT);
        fixed.applyRotorDamage(stack, 40);
        assertEquals(40, AbstractMaterialPartBehavior.getPartDamage(stack));
        assertEquals(60, fixed.getRotorDurabilityPercent(stack));
        assertEquals(1, stack.getCount());

        fixed.applyRotorDamage(stack, Integer.MAX_VALUE);
        assertTrue(stack.isEmpty());
    }

    @Test
    void getInstanceFor_findsRotorBehaviorAndReturnsNullOtherwise() {
        assertNotNull(TurbineRotorBehavior.getInstanceFor(rotorStack));
        assertSame(rotorBehavior, TurbineRotorBehavior.getInstanceFor(rotorStack));
        assertNull(TurbineRotorBehavior.getInstanceFor(new ItemStack(Items.IRON_INGOT)));
        assertNull(TurbineRotorBehavior.getInstanceFor(ItemStack.EMPTY));
        assertNull(TurbineRotorBehavior.getInstanceFor(new ItemStack(metaItem, 1, 2)));
        assertNull(TurbineRotorBehavior.getInstanceFor(new ItemStack(metaItem, 1, 999)));
    }

    @Test
    void partBehavior_readsColorAndDefaultsOnMissingSubKeys() {
        Mockito.when(neutronium.getMaterialRGB()).thenReturn(0x112233);
        Mockito.when(ingotMat.getMaterialRGB()).thenReturn(0x445566);
        ItemStack stack = new ItemStack(Items.IRON_INGOT);
        NBTTagCompound stats = stack.getOrCreateSubCompound("GT.PartStats");
        stats.setString("Damage", "not-a-number");

        assertSame(neutronium, AbstractMaterialPartBehavior.getPartMaterial(stack));
        assertEquals(0, AbstractMaterialPartBehavior.getPartDamage(stack));
        assertEquals(0x112233, rotorBehavior.getItemStackColor(stack, 0));

        AbstractMaterialPartBehavior.setPartMaterial(stack, ingotMat);
        assertEquals(0x445566, rotorBehavior.getItemStackColor(stack, 1));
    }
}
