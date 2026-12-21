package gregtech.integration.ftb.utility;

import gregtech.api.util.Mods;

import com.feed_the_beast.ftblib.lib.data.FTBLibAPI;
import com.feed_the_beast.ftblib.lib.data.ForgePlayer;
import com.feed_the_beast.ftblib.lib.data.ForgeTeam;
import com.feed_the_beast.ftblib.lib.data.Universe;

import java.util.UUID;

public class FTBTeamHelper {

    public static boolean isSameTeam(UUID first, UUID second) {
        if (!FTBPolicyHelper.canCheckSameTeam(Mods.FTB_UTILITIES.isModLoaded(), first, second)) {
            return false;
        }
        return FTBLibAPI.arePlayersInSameTeam(first, second);
    }

    public static ForgeTeam getTeam(UUID uuid) {
        if (!Mods.FTB_UTILITIES.isModLoaded()) return null;
        if (!FTBPolicyHelper.canLookupTeam(true, Universe.loaded(), uuid)) return null;
        Universe universe = Universe.get();
        if (universe == null) return null;
        ForgePlayer p1 = universe.getPlayer(uuid);
        if (p1 != null && p1.hasTeam()) {
            return p1.team;
        }
        return null;
    }

    public Short getTeamUID(UUID uuid) {
        ForgeTeam team = getTeam(uuid);
        return team != null ? team.getUID() : null;
    }
}
