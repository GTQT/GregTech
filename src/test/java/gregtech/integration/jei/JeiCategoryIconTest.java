package gregtech.integration.jei;

import gregtech.api.mui.GTGuiTextures;
import gregtech.api.recipes.category.RecipeCategories;
import gregtech.integration.jei.JustEnoughItemsModule.CategoryIcon;
import gregtech.testutil.HeadlessRecipeTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import com.cleanroommc.modularui.drawable.UITexture;
import mezz.jei.api.gui.IDrawable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.fail;

@ExtendWith(HeadlessRecipeTestExtension.class)
class JeiCategoryIconTest {

    @Test
    void recyclingTabsUseTheirFullTexturesAtEighteenPixels() {
        assertSame(GTGuiTextures.ARC_FURNACE_RECYCLING_CATEGORY, RecipeCategories.ARC_FURNACE_RECYCLING.getJEIIcon());
        assertSame(GTGuiTextures.MACERATOR_RECYCLING_CATEGORY, RecipeCategories.MACERATOR_RECYCLING.getJEIIcon());
        assertSame(GTGuiTextures.EXTRACTOR_RECYCLING_CATEGORY, RecipeCategories.EXTRACTOR_RECYCLING.getJEIIcon());

        List<float[]> draws = new ArrayList<>();
        UITexture texture = new UITexture(GTGuiTextures.MACERATOR_RECYCLING_CATEGORY.getLocation(), 0, 0, 1, 1, null) {
            @Override
            public void draw(float x, float y, float width, float height) {
                draws.add(new float[] { x, y, width, height });
            }
        };
        IDrawable icon = (IDrawable) CategoryIcon.resolve(texture, () -> fail("fallback"));
        assertEquals(18, icon.getWidth());
        assertEquals(18, icon.getHeight());
        icon.draw(null, 7, 11);
        assertEquals(1, draws.size());
        assertArrayEquals(new float[] { 7, 11, 18, 18 }, draws.get(0), 0.0f);
        assertSame(icon, CategoryIcon.resolve(icon, () -> fail("fallback")));
    }

    @Test
    void itemIconsSurviveAndOnlyMissingIconsUseTheMachine() {
        ItemStack machine = new ItemStack(Items.IRON_INGOT);
        ItemStack plain = new ItemStack(Items.WHEAT);
        ItemStack variant = new ItemStack(Items.DYE, 1, 10);

        assertSame(plain, CategoryIcon.resolve(plain, () -> fail("fallback")));
        assertSame(variant, CategoryIcon.resolve(variant, () -> fail("fallback")));
        assertSame(ItemStack.EMPTY, CategoryIcon.resolve(ItemStack.EMPTY, () -> fail("fallback")));
        assertSame(machine, CategoryIcon.resolve(null, () -> machine));
    }
}
