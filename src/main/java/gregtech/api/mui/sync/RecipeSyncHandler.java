package gregtech.api.mui.sync;

import gregtech.api.mui.GregTechGuiScreen;
import gregtech.api.mui.IJEIRecipeReceiver;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.SyncHandler;

public abstract class RecipeSyncHandler extends SyncHandler implements IJEIRecipeReceiver {

    @Override
    public void init(String key, PanelSyncManager syncManager) {
        super.init(key, syncManager);
        if (syncManager.isClient()) registerClientRecipeReceiver();
    }

    @Override
    public void dispose() {
        if (isValid() && getSyncManager().isClient()) removeClientRecipeReceiver();
        super.dispose();
    }

    @SideOnly(Side.CLIENT)
    private void registerClientRecipeReceiver() {
        GregTechGuiScreen.registerRecipeReceiver(getKey(), this);
    }

    @SideOnly(Side.CLIENT)
    private void removeClientRecipeReceiver() {
        GregTechGuiScreen.removeRecipeReceiver(getKey());
    }
}
