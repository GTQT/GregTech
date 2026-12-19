package gregtech.common.items.armor;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.items.armor.ArmorMetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.items.MetaItems;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.IEventListener;
import net.minecraftforge.fml.common.eventhandler.ListenerList;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.IdentityHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class NanoAndQuarkTechLogicTest {

    private static final ResourceLocation CAP_KEY = new ResourceLocation("gregtech", "test_nano_quark_electric");
    private static final Map<ItemStack, IElectricItem> ELECTRIC = new IdentityHashMap<>();
    private static IModuleManager prevModule;
    private static Capability<IElectricItem> prevElectricCap;
    private static ArmorMetaItem<?>.ArmorMetaValueItem prevNanoAdv;
    private static ArmorMetaItem<?>.ArmorMetaValueItem prevQuarkAdv;
    private static MarkerMaterialRegistry prevRegistry;
    private static Material prevStone;
    private static int busId;
    private static IEventListener listener;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void setUp() {
        prevModule = RecipeUnitTestFixtures.initHeadless();
        prevRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) Materials.Stone = MarkerMaterials.Empty;
        prevElectricCap = GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM;
        if (GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM == null) {
            GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM =
                    Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        }
        prevNanoAdv = MetaItems.NANO_CHESTPLATE_ADVANCED;
        prevQuarkAdv = MetaItems.QUANTUM_CHESTPLATE_ADVANCED;
        MetaItems.NANO_CHESTPLATE_ADVANCED = mockMetaValue(new ItemStack(Items.DIAMOND_CHESTPLATE));
        MetaItems.QUANTUM_CHESTPLATE_ADVANCED = mockMetaValue(new ItemStack(Items.GOLDEN_CHESTPLATE));
        busId = findMainBusId();
        listener = event -> {
            if (event instanceof AttachCapabilitiesEvent<?> attach && attach.getObject() instanceof ItemStack stack) {
                attach.addCapability(CAP_KEY, new ICapabilityProvider() {
                    @Override public boolean hasCapability(Capability<?> c, EnumFacing f) {
                        return c == GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM && ELECTRIC.containsKey(stack);
                    }
                    @Override public <T> T getCapability(Capability<T> c, EnumFacing f) {
                        return hasCapability(c, f) ? (T) ELECTRIC.get(stack) : null;
                    }
                });
            }
        };
        new AttachCapabilitiesEvent<>(ItemStack.class, ItemStack.EMPTY).getListenerList()
                .register(busId, EventPriority.NORMAL, listener);
    }

    @AfterEach
    void clearStacks() {
        ELECTRIC.clear();
    }

    @AfterAll
    static void tearDown() {
        new AttachCapabilitiesEvent<>(ItemStack.class, ItemStack.EMPTY).getListenerList().unregister(busId, listener);
        MetaItems.NANO_CHESTPLATE_ADVANCED = prevNanoAdv;
        MetaItems.QUANTUM_CHESTPLATE_ADVANCED = prevQuarkAdv;
        GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = prevElectricCap;
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevRegistry;
        RecipeUnitTestFixtures.restoreModuleManager(prevModule);
    }

    @Test
    void nanoAndPistonBootsReturnZeroDamageLimitWithoutContainer() {
        NanoMuscleSuite nanoBoots = new NanoMuscleSuite(EntityEquipmentSlot.FEET, 512, 6_400_000L, 3);
        PistonBoots pistonBoots = new PistonBoots(EntityEquipmentSlot.FEET, 100, 100_000L, 1);
        ItemStack stack = new ItemStack(Items.IRON_BOOTS);
        assertEquals(0, nanoBoots.getProperties(null, stack, DamageSource.FALL, 10.0D, EntityEquipmentSlot.FEET).AbsorbMax);
        assertEquals(0, pistonBoots.getProperties(null, stack, DamageSource.FALL, 10.0D, EntityEquipmentSlot.FEET).AbsorbMax);
        assertEquals(5.0D, pistonBoots.getProperties(null, stack, DamageSource.FALL, 10.0D, EntityEquipmentSlot.FEET).AbsorbRatio);
    }

    @Test
    void quarkTechAndAdvancedReturnZeroDamageLimitWithoutContainer() {
        QuarkTechSuite qts = new QuarkTechSuite(EntityEquipmentSlot.CHEST, 8192, 100_000_000L, 5);
        AdvancedQuarkTechSuite advQts = new AdvancedQuarkTechSuite(8192, 1_000_000_000L, 6);
        ItemStack stack = new ItemStack(Items.IRON_CHESTPLATE);
        assertEquals(0, qts.getProperties(null, stack, DamageSource.ANVIL, 10.0D, EntityEquipmentSlot.CHEST).AbsorbMax);
        assertEquals(0, advQts.getProperties(null, stack, DamageSource.ANVIL, 10.0D, EntityEquipmentSlot.CHEST).AbsorbMax);
        assertTrue(qts.handleUnblockableDamage(null, stack, DamageSource.MAGIC, 5.0D, EntityEquipmentSlot.CHEST));
        assertFalse(qts.handleUnblockableDamage(null, stack, DamageSource.FALL, 5.0D, EntityEquipmentSlot.CHEST));
        assertFalse(qts.handleUnblockableDamage(null, stack, DamageSource.OUT_OF_WORLD, 5.0D, EntityEquipmentSlot.CHEST));
    }

    @Test
    void getArmorTextureReadsWearerEntityWithoutClientMinecraft() {
        NanoMuscleSuite nanoLegs = new NanoMuscleSuite(EntityEquipmentSlot.LEGS, 512, 6_400_000L, 3);
        QuarkTechSuite quarkHead = new QuarkTechSuite(EntityEquipmentSlot.HEAD, 8192, 100_000_000L, 5);
        EntityPlayer player = FluidSyncTestFixtures.newPlayer(false);
        assertEquals("gregtech:textures/armor/nano_muscule_suite_2.png",
                nanoLegs.getArmorTexture(ItemStack.EMPTY, null, EntityEquipmentSlot.LEGS, null));
        assertEquals("gregtech:textures/armor/quark_tech_suite_1.png",
                quarkHead.getArmorTexture(ItemStack.EMPTY, player, EntityEquipmentSlot.HEAD, null));
        player.setItemStackToSlot(EntityEquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
        assertEquals("gregtech:textures/armor/advanced_nano_muscle_suite_2.png",
                nanoLegs.getArmorTexture(ItemStack.EMPTY, player, EntityEquipmentSlot.LEGS, null));
        player.setItemStackToSlot(EntityEquipmentSlot.CHEST, new ItemStack(Items.GOLDEN_CHESTPLATE));
        assertEquals("gregtech:textures/armor/advanced_quark_tech_suite_1.png",
                quarkHead.getArmorTexture(ItemStack.EMPTY, player, EntityEquipmentSlot.HEAD, null));
    }

    @SuppressWarnings("unchecked")
    private static ArmorMetaItem<?>.ArmorMetaValueItem mockMetaValue(ItemStack form) {
        ArmorMetaItem<?>.ArmorMetaValueItem mock = Mockito.mock(ArmorMetaItem.ArmorMetaValueItem.class);
        when(mock.getStackForm()).thenReturn(form);
        return mock;
    }

    private static int findMainBusId() {
        Event probe = new Event();
        ListenerList list = probe.getListenerList();
        for (int id = 0; id < 16; id++) {
            boolean[] hit = new boolean[1];
            IEventListener marker = e -> hit[0] = true;
            list.register(id, EventPriority.NORMAL, marker);
            MinecraftForge.EVENT_BUS.post(probe);
            list.unregister(id, marker);
            if (hit[0]) return id;
        }
        throw new IllegalStateException("MinecraftForge.EVENT_BUS id not found");
    }
}
