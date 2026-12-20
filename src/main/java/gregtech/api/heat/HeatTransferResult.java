package gregtech.api.heat;

import gregtech.api.capability.impl.RecipeFailureCode;

import org.jetbrains.annotations.NotNull;

import java.util.Objects;

public final class HeatTransferResult {

    public final long sourceSpentHu;
    public final long receiverGainedHu;
    public final long lossHu;
    @NotNull
    public final RecipeFailureCode failureCode;

    public HeatTransferResult(long sourceSpentHu, long receiverGainedHu, long lossHu,
                              @NotNull RecipeFailureCode failureCode) {
        if (sourceSpentHu < 0 || receiverGainedHu < 0 || lossHu < 0 || sourceSpentHu - receiverGainedHu != lossHu) {
            throw new IllegalArgumentException("Heat transfer must conserve non-negative HU");
        }
        this.sourceSpentHu = sourceSpentHu;
        this.receiverGainedHu = receiverGainedHu;
        this.lossHu = lossHu;
        this.failureCode = Objects.requireNonNull(failureCode, "failureCode");
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof HeatTransferResult)) return false;
        HeatTransferResult other = (HeatTransferResult) obj;
        return sourceSpentHu == other.sourceSpentHu && receiverGainedHu == other.receiverGainedHu &&
                lossHu == other.lossHu && failureCode == other.failureCode;
    }

    @Override
    public int hashCode() {
        return Objects.hash(sourceSpentHu, receiverGainedHu, lossHu, failureCode);
    }
}
