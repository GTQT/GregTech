package gregtech.integration;

import gregtech.api.util.GTUtility;
import gregtech.modules.GregTechModules;

import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class IntegrationSubmoduleTest {

    @Test
    void integrationModuleExposesLoggerAndSelfEventBusSubscriber() {
        IntegrationModule module = new IntegrationModule();

        assertSame(IntegrationModule.logger, module.getLogger());
        assertEquals(Collections.singletonList(IntegrationModule.class), module.getEventBusSubscribers());
    }

    @Test
    void integrationSubmoduleSharesLoggerAndDependsOnIntegrationModule() {
        IntegrationSubmodule submodule = new IntegrationSubmodule() {};

        Set<ResourceLocation> expected = Collections.singleton(
                GTUtility.gregtechId(GregTechModules.MODULE_INTEGRATION));

        assertSame(IntegrationModule.logger, submodule.getLogger());
        assertEquals(expected, submodule.getDependencyUids());
    }
}
