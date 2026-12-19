package gregtech.api.items.toolitem;

import gregtech.api.GregTechAPI;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.testutil.PlungerTestFixtures;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolBuilderFluentSettersTest {

    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;

    @BeforeAll
    static void setUp() {
        Bootstrap.register();
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) {
            Materials.Stone = MarkerMaterials.Empty;
        }
        PlungerTestFixtures.ensureToolHelperRemapper();
    }

    @AfterAll
    static void tearDown() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
    }

    @Test
    void toolBuilderConfiguresSoundClassesOreDictsAndMarkerItem() {
        SoundEvent firstSound = new SoundEvent(new ResourceLocation("gregtech", "test_tool_a"));
        SoundEvent secondSound = new SoundEvent(new ResourceLocation("gregtech", "test_tool_b"));
        Set<String> extraClasses = new HashSet<>(Arrays.asList(ToolClasses.PICKAXE, ToolClasses.SHOVEL));
        Supplier<ItemStack> marker = () -> new ItemStack(Items.STICK);
        IGTToolDefinition def = new ToolDefinitionBuilder().build();

        ToolBuilder<ItemGTTool> quiet = new TestBuilder("fluent_quiet")
                .toolStats(def).sound(firstSound).toolClasses(extraClasses)
                .oreDict("toolCustom").secondaryOreDicts("secA", "secB").markerItem(marker);
        ItemGTTool quietTool = quiet.build();
        assertSame(firstSound, quietTool.getSound());
        assertFalse(quietTool.playSoundOnBlockDestroy());
        assertEquals(extraClasses, quietTool.getToolClasses(new ItemStack(quietTool)));
        assertEquals("toolCustom", quietTool.getOreDictName());
        assertEquals(Arrays.asList("secA", "secB"), quietTool.getSecondaryOreDicts());
        assertEquals(Items.STICK, quietTool.getMarkerItem().get().getItem());

        ItemGTTool loudTool = new TestBuilder("fluent_loud")
                .toolStats(def).sound(secondSound, true)
                .oreDict(EnumFacing.NORTH).secondaryOreDicts(EnumFacing.EAST, EnumFacing.WEST)
                .toolClasses(Collections.singleton(ToolClasses.WRENCH)).build();
        assertSame(secondSound, loudTool.getSound());
        assertTrue(loudTool.playSoundOnBlockDestroy());
        assertEquals("NORTH", loudTool.getOreDictName());
        assertEquals(Arrays.asList("EAST", "WEST"), loudTool.getSecondaryOreDicts());
    }

    private static final class TestBuilder extends ToolBuilder<ItemGTTool> {

        private TestBuilder(String id) {
            super("gregtech", id);
        }

        @Override
        public Supplier<ItemGTTool> supply() {
            return () -> new ItemGTTool(domain, id, tier, toolStats, sound, playSoundOnBlockDestroy,
                    toolClasses, oreDict, secondaryOreDicts, markerItem, onlyExtraToolMaterials);
        }
    }
}
