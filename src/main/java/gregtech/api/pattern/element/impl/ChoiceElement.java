package gregtech.api.pattern.element.impl;

import gregtech.api.pattern.StructureEvaluationContext;
import gregtech.api.pattern.element.IStructureElement;

import org.jetbrains.annotations.NotNull;

/**
 * Alternative element that declares requirements for every branch before matching.
 */
public final class ChoiceElement extends ChainElement {

    public ChoiceElement(@NotNull IStructureElement... elements) {
        super(elements);
    }

    @Override
    public boolean match(@NotNull StructureEvaluationContext<Object> context) {
        collectRequirements(context);
        return check(context);
    }
}
