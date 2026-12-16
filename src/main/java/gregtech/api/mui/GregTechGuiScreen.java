package gregtech.api.mui;

import gregtech.api.GTValues;
import gregtech.api.util.Mods;

import net.minecraftforge.fml.common.Optional;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.cleanroommc.modularui.integration.recipeviewer.RecipeViewerRecipeTransferHandler;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.ModularScreen;
import mezz.jei.api.gui.IRecipeLayout;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.transfer.RecipeTransferErrorInternal;

@SuppressWarnings("UnstableApiUsage")
@SideOnly(Side.CLIENT)
@Optional.Interface(
        modid = Mods.Names.JUST_ENOUGH_ITEMS,
        iface = "com.cleanroommc.modularui.integration.recipeviewer.RecipeViewerRecipeTransferHandler")
public class GregTechGuiScreen extends ModularScreen implements RecipeViewerRecipeTransferHandler {

    public GregTechGuiScreen(ModularPanel mainPanel) {
        this(mainPanel, GTGuiTheme.STANDARD);
    }

    public GregTechGuiScreen(ModularPanel mainPanel, GTGuiTheme theme) {
        this(GTValues.MODID, mainPanel, theme);
    }

    public GregTechGuiScreen(String owner, ModularPanel mainPanel, GTGuiTheme theme) {
        this(owner, mainPanel, theme.getId());
    }

    public GregTechGuiScreen(String owner, ModularPanel mainPanel, String themeId) {
        super(owner, mainPanel);
        useTheme(themeId);
    }

    @Override
    @Optional.Method(modid = Mods.Names.JUST_ENOUGH_ITEMS)
    public IRecipeTransferError transferRecipe(IRecipeLayout recipeLayout, boolean maxTransfer, boolean simulate) {
        return RecipeTransferErrorInternal.INSTANCE;
    }
}
