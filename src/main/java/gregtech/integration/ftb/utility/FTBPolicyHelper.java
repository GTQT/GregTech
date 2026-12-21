package gregtech.integration.ftb.utility;

import org.jetbrains.annotations.Nullable;

import java.util.UUID;

final class FTBPolicyHelper {

    private FTBPolicyHelper() {}

    static boolean isBlockModifiable(boolean modLoaded, boolean chunksActive, boolean chunkClaimed,
                                     boolean hasEditStatus) {
        if (!modLoaded || !chunksActive || !chunkClaimed) {
            return true;
        }
        return hasEditStatus;
    }

    static boolean canCheckSameTeam(boolean modLoaded, @Nullable UUID first, @Nullable UUID second) {
        return modLoaded && first != null && second != null;
    }

    static boolean canLookupTeam(boolean modLoaded, boolean universeLoaded, @Nullable UUID uuid) {
        return modLoaded && universeLoaded && uuid != null;
    }
}
