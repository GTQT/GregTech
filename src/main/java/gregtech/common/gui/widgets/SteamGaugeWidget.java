package gregtech.common.gui.widgets;

import com.cleanroommc.modularui.api.value.sync.IIntSyncValue;

@Deprecated
public class SteamGaugeWidget extends gregtech.api.mui.widget.SteamGaugeWidget {

    public SteamGaugeWidget(IIntSyncValue<?> steamStored, IIntSyncValue<?> maxSteam, boolean isHighPressure) {
        super(steamStored, maxSteam, isHighPressure);
    }
}
