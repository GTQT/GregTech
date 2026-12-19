package gregtech.common.covers.filter;

import gregtech.api.GregTechAPI;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.util.oreglob.OreGlob;
import gregtech.common.covers.filter.oreglob.impl.OreGlobParser;
import gregtech.common.covers.filter.oreglob.impl.OreGlobParserTest;
import gregtech.common.mui.widget.orefilter.OreFilterTestSlot;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary.OreRegisterEvent;

import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.value.sync.BooleanSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.StringSyncValue;
import com.cleanroommc.modularui.widget.Widget;
import com.cleanroommc.modularui.widgets.CycleButtonWidget;
import com.cleanroommc.modularui.widgets.textfield.BaseTextFieldWidget;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OreDictFilterWidgetMutantTest {

    private static IModuleManager prevModules;
    private static Item singleItem;
    private static Item variantItem;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        OreGlob.setCompiler(OreGlobParserTest::compileWithStub);
        singleItem = new Item().setRegistryName("gt_issue12_oredict_widget", "single");
        variantItem = new Item().setHasSubtypes(true).setRegistryName("gt_issue12_oredict_widget", "variant");
        MarkerMaterialRegistry prevMarkers = GregTechAPI.markerMaterialRegistry;
        IMaterialRegistryManager prevMaterials = GregTechAPI.materialManager;
        IMaterialRegistryManager stubMaterials = mock(IMaterialRegistryManager.class);
        when(stubMaterials.getRegistries()).thenReturn(Collections.emptyList());
        Material prevStone = null;
        boolean stoneSaved = false;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        GregTechAPI.materialManager = stubMaterials;
        try {
            prevStone = Materials.Stone;
            stoneSaved = true;
            if (Materials.Stone == null) Materials.Stone = MarkerMaterials.Empty;
            OreDictUnifier.onItemRegistration(new OreRegisterEvent("gtWidAlpha", new ItemStack(singleItem)));
            OreDictUnifier.onItemRegistration(new OreRegisterEvent("gtWidBeta", new ItemStack(variantItem, 1, 0)));
            OreDictUnifier.onItemRegistration(new OreRegisterEvent("gtWidGamma", new ItemStack(variantItem, 1, 0)));
        } finally {
            GregTechAPI.materialManager = prevMaterials;
            if (stoneSaved) Materials.Stone = prevStone;
            GregTechAPI.markerMaterialRegistry = prevMarkers;
        }
    }

    @AfterAll
    static void cleanup() {
        OreGlob.setCompiler((expr, ignoreCase) -> new OreGlobParser(expr, ignoreCase).compile());
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void exprAndCaseSensitiveSyncLambdasClearCache() {
        OreDictionaryItemFilter filter = new OreDictionaryItemFilter(new ItemStack(Items.PAPER));
        PanelSyncManager serverPsm = mock(PanelSyncManager.class);
        when(serverPsm.isClient()).thenReturn(false);
        List<BooleanSyncValue> bools = new ArrayList<>();
        List<StringSyncValue> strings = new ArrayList<>();
        List<OreFilterTestSlot> oreSlots = new ArrayList<>();
        collect(filter.createWidgets(serverPsm, () -> true), bools, strings, oreSlots);
        ItemStack single = new ItemStack(singleItem);

        strings.get(0).setStringValue("gtWidAlpha", true, false);
        assertTrue(filter.matchesItemStack(single));
        strings.get(0).setStringValue("gtWidOther", true, false);
        assertFalse(filter.matchesItemStack(single));

        strings.get(0).setStringValue("gtwidalpha", true, false);
        bools.get(0).setBoolValue(false, true, false);
        assertTrue(filter.matchesItemStack(single));
        oreSlots.get(0).getSlot().putStack(single);
        oreSlots.get(0).updatePreview();
        assertTrue(oreSlots.get(0).isMatchSuccess());
        bools.get(0).setBoolValue(true, true, false);
        assertFalse(filter.matchesItemStack(single));
        assertTrue(oreSlots.get(0).isMatchSuccess());
    }

    @Test
    void matchAllSyncLambdaClearsCacheHonorsServerFlagAndSetsInitialSlotMode() {
        OreDictionaryItemFilter filter = new OreDictionaryItemFilter(new ItemStack(Items.PAPER));
        PanelSyncManager serverPsm = mock(PanelSyncManager.class);
        when(serverPsm.isClient()).thenReturn(false);
        List<BooleanSyncValue> bools = new ArrayList<>();
        List<StringSyncValue> strings = new ArrayList<>();
        List<OreFilterTestSlot> oreSlots = new ArrayList<>();
        collect(filter.createWidgets(serverPsm, () -> true), bools, strings, oreSlots);
        ItemStack meta0 = new ItemStack(variantItem, 1, 0);

        strings.get(0).setStringValue("gtWidBeta", true, false);
        oreSlots.get(0).getSlot().putStack(meta0);
        oreSlots.get(0).updatePreview();
        assertFalse(filter.matchesItemStack(meta0));
        assertFalse(oreSlots.get(0).isMatchSuccess());

        bools.get(1).setBoolValue(false, true, false);
        assertTrue(filter.matchesItemStack(meta0));
        assertFalse(oreSlots.get(0).isMatchSuccess());
    }

    private static void collect(IWidget w, List<BooleanSyncValue> bools, List<StringSyncValue> strings,
                                List<OreFilterTestSlot> oreSlots) {
        if (w instanceof CycleButtonWidget cb) {
            Object v = cb.isSynced() ? cb.getSyncHandler() : cb.getValue();
            if (v instanceof BooleanSyncValue bv) bools.add(bv);
        }
        if (w instanceof BaseTextFieldWidget<?> tf) {
            Object v = tf.isSynced() ? tf.getSyncHandler() : tf.getValue();
            if (v instanceof StringSyncValue sv) strings.add(sv);
        }
        if (w instanceof OreFilterTestSlot os) oreSlots.add(os);
        if (w instanceof Widget<?> widget && widget.hasChildren()) {
            for (IWidget child : widget.getChildren()) collect(child, bools, strings, oreSlots);
        }
    }
}
