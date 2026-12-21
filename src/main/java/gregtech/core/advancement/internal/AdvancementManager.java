package gregtech.core.advancement.internal;

import gregtech.api.GregTechAPI;
import gregtech.api.advancement.IAdvancementCriterion;
import gregtech.api.advancement.IAdvancementManager;
import gregtech.api.advancement.IAdvancementTrigger;
import gregtech.api.modules.ModuleStage;
import gregtech.core.CoreModule;

import net.minecraft.advancements.CriteriaTriggers;

public class AdvancementManager implements IAdvancementManager {

    private static final AdvancementManager INSTANCE = new AdvancementManager();

    private AdvancementManager() {}

    public static AdvancementManager getInstance() {
        return INSTANCE;
    }

    @Override
    public <T extends IAdvancementCriterion> IAdvancementTrigger<T> registerTrigger(String id, T criterion) {
        int status = AdvancementTriggerHelper.validateRegistration(
                GregTechAPI.moduleManager.hasPassedStage(ModuleStage.PRE_INIT), id, criterion);
        if (status == AdvancementTriggerHelper.REGISTER_PAST_PRE_INIT) {
            CoreModule.logger.error("Could not register advancement trigger {}, as trigger registration has ended!",
                    id);
            return null;
        }
        if (status == AdvancementTriggerHelper.REGISTER_INVALID_ARG) {
            throw new IllegalArgumentException("Advancement trigger id and criterion must be non-null and non-empty");
        }
        IAdvancementTrigger<T> trigger = new AdvancementTrigger<>(id, criterion);
        criterion.setId(trigger.getId());
        CriteriaTriggers.register(trigger);
        return trigger;
    }
}
