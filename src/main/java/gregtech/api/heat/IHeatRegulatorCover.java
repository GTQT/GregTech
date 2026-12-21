package gregtech.api.heat;

public interface IHeatRegulatorCover {

    long filterHeatOffer(long offeredHu, int sourceTempK, long worldTick, boolean simulate);

    int getMaxAllowedTargetTempK();
}
