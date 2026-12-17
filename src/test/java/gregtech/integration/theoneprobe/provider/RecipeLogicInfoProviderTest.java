package gregtech.integration.theoneprobe.provider;

import gregtech.api.capability.impl.AbstractRecipeLogic;
import gregtech.api.capability.impl.RecipeFailureCode;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;

import mcjty.theoneprobe.api.IProbeInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;

@ExtendWith(HeadlessMteTestExtension.class)
class RecipeLogicInfoProviderTest {

    @Test
    void rendersNoRecipeOnlyWhenSneakingAndEmitsNothingForNone() {
        ProbeLogic logic = new ProbeLogic();
        assertTrue(captureProbeComponents(logic, false).isEmpty());
        assertTrue(captureProbeComponents(logic, true).isEmpty());

        logic.setFailure(RecipeFailureCode.NO_RECIPE);
        assertTrue(captureProbeComponents(logic, false).isEmpty());

        List<ITextComponent> sneaking = captureProbeComponents(logic, true);
        assertEquals(1, sneaking.size());
        TextComponentTranslation line = assertInstanceOf(TextComponentTranslation.class, sneaking.get(0));
        assertEquals("gregtech.top.recipe_failure.no_recipe", line.getKey());
    }

    @Test
    void rendersStructuredFailuresViaTextComponentTranslationWithClientLocalization() {
        ProbeLogic logic = new ProbeLogic();
        logic.setFailure(RecipeFailureCode.LOW_STEAM);

        List<ITextComponent> steamLines = captureProbeComponents(logic, false);
        assertEquals(1, steamLines.size());
        TextComponentTranslation prefix = assertInstanceOf(TextComponentTranslation.class, steamLines.get(0));
        assertEquals("gregtech.top.recipe_failure.prefix", prefix.getKey());
        TextComponentTranslation detail = assertInstanceOf(TextComponentTranslation.class, prefix.getFormatArgs()[0]);
        assertEquals("gregtech.multiblock.steam.low_steam", detail.getKey());
        assertEquals(TextFormatting.RED, detail.getStyle().getColor());

        logic.setFailure(RecipeFailureCode.LOW_TEMPERATURE, 1800);
        TextComponentTranslation tempPrefix = assertInstanceOf(TextComponentTranslation.class,
                captureProbeComponents(logic, false).get(0));
        TextComponentTranslation tempDetail = assertInstanceOf(TextComponentTranslation.class,
                tempPrefix.getFormatArgs()[0]);
        assertEquals("gregtech.top.recipe_failure.low_temperature_amount", tempDetail.getKey());
        assertEquals("1800", tempDetail.getFormatArgs()[0]);
        assertEquals(TextFormatting.RED, tempDetail.getStyle().getColor());
    }

    @Test
    void rendersCustomReasonLiterallyWithoutGuessingLangKeysByDotPresence() {
        ProbeLogic logic = new ProbeLogic();
        logic.setWhyFailed("gtqtcore.machine.exo_foundry.no_coolant");

        List<ITextComponent> lines = captureProbeComponents(logic, false);
        assertEquals(1, lines.size());
        TextComponentTranslation prefix = assertInstanceOf(TextComponentTranslation.class, lines.get(0));
        TextComponentString detail = assertInstanceOf(TextComponentString.class, prefix.getFormatArgs()[0]);
        assertEquals("gtqtcore.machine.exo_foundry.no_coolant", detail.getText());
        assertEquals(TextFormatting.RED, detail.getStyle().getColor());
    }

    private static List<ITextComponent> captureProbeComponents(AbstractRecipeLogic logic, boolean sneaking) {
        List<ITextComponent> captured = new ArrayList<>();
        IProbeInfo probeInfo = Mockito.mock(IProbeInfo.class);
        Mockito.when(probeInfo.text(any(ITextComponent.class))).thenAnswer(inv -> {
            captured.add(inv.getArgument(0, ITextComponent.class));
            return probeInfo;
        });
        RecipeLogicInfoProvider.addFailureProbeInfo(logic, probeInfo, sneaking);
        return captured;
    }

    private static final class ProbeMte extends MetaTileEntity {

        ProbeMte() {
            super(new ResourceLocation("gregtech", "unit_test_probe_mte"));
        }

        @Override
        public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
            return new ProbeMte();
        }
    }

    private static final class ProbeLogic extends AbstractRecipeLogic {

        ProbeLogic() {
            super(new ProbeMte(), null);
        }

        void setFailure(RecipeFailureCode code, Object... args) {
            setRecipeFailure(code, args);
        }

        @Override protected long getEnergyInputPerSecond() { return 0; }
        @Override protected long getEnergyStored() { return 0; }
        @Override protected long getEnergyCapacity() { return 0; }
        @Override public long getMaxVoltage() { return 32; }
        @Override protected boolean drawEnergy(long recipeEUt, boolean simulate) { return false; }
    }
}
