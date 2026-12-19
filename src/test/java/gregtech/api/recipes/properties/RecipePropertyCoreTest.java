package gregtech.api.recipes.properties;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.properties.impl.ComputationProperty;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagInt;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipePropertyCoreTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    private static RecipeProperty<Integer> intProp(String key) {
        return new RecipeProperty<Integer>(key, Integer.class) {
            @Override
            public @NotNull NBTBase serialize(@NotNull Object value) {
                return new NBTTagInt(castValue(value));
            }

            @Override
            public @NotNull Object deserialize(@NotNull NBTBase nbt) {
                return ((NBTTagInt) nbt).getInt();
            }

            @Override
            @SideOnly(Side.CLIENT)
            public void drawInfo(Minecraft minecraft, int x, int y, int color, Object value) {}
        };
    }

    private static RecipeProperty<String> strProp(String key) {
        return new RecipeProperty<String>(key, String.class) {
            @Override
            public @NotNull NBTBase serialize(@NotNull Object value) {
                return new NBTTagCompound();
            }

            @Override
            public @NotNull Object deserialize(@NotNull NBTBase nbt) {
                return "";
            }

            @Override
            @SideOnly(Side.CLIENT)
            public void drawInfo(Minecraft minecraft, int x, int y, int color, Object value) {}
        };
    }

    @Test
    void recipePropertyDefaultsEqualsHashCodeAndToString() {
        RecipeProperty<Integer> a = intProp("s2_prop_a");
        RecipeProperty<Integer> sameKeyAndType = intProp("s2_prop_a");
        RecipeProperty<Integer> diffKey = intProp("s2_prop_b");
        RecipeProperty<String> diffType = strProp("s2_prop_a");

        assertEquals("s2_prop_a", a.getKey());
        assertEquals(10, a.getInfoHeight(5));
        assertEquals(5, a.copyValue(5));
        assertFalse(a.isHidden());
        assertFalse(a.hideTotalEU());
        assertFalse(a.hideEUt());
        assertFalse(a.hideDuration());
        assertFalse(a.hideMufflerDust());

        assertEquals(a, a);
        assertEquals(a, sameKeyAndType);
        assertEquals(a.hashCode(), sameKeyAndType.hashCode());
        assertNotEquals(a, diffKey);
        assertNotEquals(a, diffType);
        assertNotEquals(a, "not_a_property");
        assertEquals("RecipeProperty{key='s2_prop_a'}", a.toString());
    }

    @Test
    void recipePropertyRegistryRegisterGetAndRejectDuplicate() {
        RecipePropertyRegistry registry = new RecipePropertyRegistry();
        RecipeProperty<Integer> prop = intProp("s2_reg_prop");
        assertNull(registry.get("s2_reg_prop"));
        registry.register("s2_reg_prop", prop);
        assertSame(prop, registry.get("s2_reg_prop"));
        assertThrows(IllegalArgumentException.class, () -> registry.register("s2_reg_prop", prop));
    }

    @Test
    void emptyPropertyStorageContracts() {
        RecipePropertyStorage empty = RecipePropertyStorage.EMPTY;
        RecipeProperty<Integer> prop = intProp("s2_empty_prop");

        assertThrows(UnsupportedOperationException.class, () -> empty.store(prop, 1));
        assertSame(empty, empty.copy());
        assertEquals(0, empty.size());
        assertTrue(empty.entrySet().isEmpty());
        assertEquals(99, empty.get(prop, 99));
        assertFalse(empty.contains(prop));
        assertTrue(empty.values().isEmpty());
        assertTrue(empty.serializeNBT().isEmpty());

        empty.deserializeNBT(new NBTTagCompound());
        NBTTagCompound nonEmpty = new NBTTagCompound();
        nonEmpty.setInteger("ignored", 1);
        empty.deserializeNBT(nonEmpty);
        assertEquals(0, empty.size());
    }

    @Test
    void storageImplStoreDuplicateWrongTypeAndRoundTripWithUnknownKey() {
        RecipePropertyStorageImpl storage = new RecipePropertyStorageImpl();
        ComputationProperty comp = ComputationProperty.getInstance();
        RecipeProperty<Integer> extra = intProp("s2_unregistered_prop");

        assertTrue(storage.store(comp, 12));
        assertFalse(storage.store(comp, 99));
        assertFalse(storage.store(extra, "wrong_type"));
        assertEquals(1, storage.size());
        assertTrue(storage.contains(comp));
        assertFalse(storage.contains(extra));
        assertEquals(12, storage.get(comp, 0));
        assertEquals(7, storage.get(extra, 7));
        assertTrue(storage.values().contains(comp));
        assertEquals(1, storage.entrySet().size());
        assertTrue(storage.toString().startsWith("RecipePropertyStorage{"));

        NBTTagCompound tag = storage.serializeNBT();
        tag.setInteger("s2_unknown_key_never_registered", 5);
        RecipePropertyStorageImpl loaded = new RecipePropertyStorageImpl();
        loaded.deserializeNBT(tag);
        assertEquals(1, loaded.size());
        assertEquals(12, loaded.get(comp, 0));
    }
}
