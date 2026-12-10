package gregtech.testutil;

import gregtech.api.GregTechAPI;
import gregtech.api.metatileentity.registry.MTEManager;
import gregtech.api.modules.IModuleManager;

import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

public final class HeadlessMteTestExtension implements BeforeAllCallback, AfterAllCallback {

    private IModuleManager previousModuleManager;
    private MTEManager previousMteManager;

    @Override
    public void beforeAll(ExtensionContext context) {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        previousMteManager = GregTechAPI.mteManager;
        if (GregTechAPI.mteManager == null) {
            GregTechAPI.mteManager = MTEManager.getInstance();
        }
    }

    @Override
    public void afterAll(ExtensionContext context) {
        GregTechAPI.mteManager = previousMteManager;
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }
}
