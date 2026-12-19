package gregtech.api.recipes;

import gregtech.api.gui.resources.TextureArea;
import gregtech.api.gui.widgets.ProgressWidget;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class RecipeMapBuilderTest {

    private static IModuleManager prevModules;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void builderConfiguresFlagsDimensionsUiAndBuildActions() {
        AtomicBoolean built = new AtomicBoolean();
        ResourceLocation act = new ResourceLocation("gt_test", "builder_act");
        RecipeMapBuilder<SimpleRecipeBuilder> b = new RecipeMapBuilder<>("s1_rm_builder_flags", new SimpleRecipeBuilder())
                .itemInputs(2).itemOutputs(3).fluidInputs(1).fluidOutputs(2)
                .modifyItemInputs(false).modifyItemOutputs(false).modifyFluidInputs(false).modifyFluidOutputs(false)
                .generator().hideJEI().allowEmptyOutputs().disableJeiOverclockButton()
                .jeiSortToBack(true).sound(SoundEvents.BLOCK_ANVIL_USE).usesMui2()
                .uiBuilder(ui -> ui.progressDirection(com.cleanroommc.modularui.widgets.ProgressWidget.Direction.RIGHT))
                .onBuild(act, rb -> built.set(true));
        assertThrows(IllegalArgumentException.class, () -> b.onBuild(act, rb -> {}));
        RecipeMap<SimpleRecipeBuilder> map = b.build();
        assertEquals(2, map.getMaxInputs());
        assertEquals(3, map.getMaxOutputs());
        assertEquals(1, map.getMaxFluidInputs());
        assertEquals(2, map.getMaxFluidOutputs());
        assertTrue(map.isGenerator() && map.isEmptyOutput() && !map.jeiOverclockButtonEnabled());
        assertTrue(map.getRecipeMapUI().usesMui2() && !map.getRecipeMapUI().isJEIVisible());
        assertTrue(map.getPrimaryRecipeCategory().shouldSortToBackJEI());
        assertFalse(map.getRecipeMapUI().canModifyItemInputs() || map.getRecipeMapUI().canModifyItemOutputs());
        assertFalse(map.getRecipeMapUI().canModifyFluidInputs() || map.getRecipeMapUI().canModifyFluidOutputs());
        map.recipeBuilder().inputs(new ItemStack(Items.STICK)).duration(10).EUt(8).buildAndRegister();
        assertTrue(built.get());
    }

    @Test
    void builderLegacyProgressAndCustomUiFunctionApplyCleanly() {
        TextureArea bar = mock(TextureArea.class);
        TextureArea special = mock(TextureArea.class);
        TextureArea itemOv = mock(TextureArea.class);
        TextureArea fluidOv = mock(TextureArea.class);
        RecipeMap<SimpleRecipeBuilder> map = new RecipeMapBuilder<>("s1_rm_builder_mui1", new SimpleRecipeBuilder())
                .itemInputs(2).itemOutputs(1).fluidOutputs(2)
                .progressBar(bar, ProgressWidget.MoveType.HORIZONTAL)
                .specialTexture(special, 1, 2, 3, 4)
                .itemSlotOverlay(itemOv, false)
                .fluidSlotOverlay(fluidOv, true, true)
                .build();
        assertSame(bar, map.getRecipeMapUI().progressBarTexture());
        assertEquals(ProgressWidget.MoveType.HORIZONTAL, map.getRecipeMapUI().progressBarMoveType());
        assertSame(special, map.getRecipeMapUI().specialTexture());
        assertEquals(1, map.getRecipeMapUI().specialTexturePosition().x);
        assertEquals(2, map.getRecipeMapUI().specialTexturePosition().y);
        assertEquals(3, map.getRecipeMapUI().specialTexturePosition().width);
        assertEquals(4, map.getRecipeMapUI().specialTexturePosition().height);

        RecipeMap<SimpleRecipeBuilder> custom = new RecipeMapBuilder<>("s1_rm_builder_custom", new SimpleRecipeBuilder())
                .itemInputs(1).itemOutputs(1).ui(m -> null).build();
        assertEquals(1, custom.getMaxOutputs());
    }
}
