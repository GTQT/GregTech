package gregtech.testutil;

import gregtech.api.GregTechAPI;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;

import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

public final class HeadlessRecipeTestExtension implements BeforeAllCallback, AfterAllCallback {

    private final HeadlessMteTestExtension mte = new HeadlessMteTestExtension();
    private MarkerMaterialRegistry previousRegistry;
    private Material previousStone;

    @Override
    public void beforeAll(ExtensionContext context) {
        mte.beforeAll(context);
        previousRegistry = GregTechAPI.markerMaterialRegistry;
        previousStone = Materials.Stone;
        if (previousRegistry == null) GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        if (previousStone == null) Materials.Stone = MarkerMaterials.Empty;
    }

    @Override
    public void afterAll(ExtensionContext context) {
        Materials.Stone = previousStone;
        GregTechAPI.markerMaterialRegistry = previousRegistry;
        mte.afterAll(context);
    }
}
