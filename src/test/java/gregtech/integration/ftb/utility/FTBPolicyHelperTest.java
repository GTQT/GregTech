package gregtech.integration.ftb.utility;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FTBPolicyHelperTest {

    @Test
    void blockModifiableAllowsWhenModInactiveOrChunkUnclaimed() {
        assertTrue(FTBPolicyHelper.isBlockModifiable(false, false, false, false));
        assertTrue(FTBPolicyHelper.isBlockModifiable(false, true, true, false));
        assertTrue(FTBPolicyHelper.isBlockModifiable(true, false, true, false));
        assertTrue(FTBPolicyHelper.isBlockModifiable(true, true, false, false));
    }

    @Test
    void blockModifiableRespectsEditStatusWithoutInversion() {
        assertTrue(FTBPolicyHelper.isBlockModifiable(true, true, true, true));
        assertFalse(FTBPolicyHelper.isBlockModifiable(true, true, true, false));
    }

    @Test
    void sameTeamAndLookupGuardsRejectMissingModUniverseOrNullIds() {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();

        assertTrue(FTBPolicyHelper.canCheckSameTeam(true, alice, bob));
        assertFalse(FTBPolicyHelper.canCheckSameTeam(false, alice, bob));
        assertFalse(FTBPolicyHelper.canCheckSameTeam(true, null, bob));
        assertFalse(FTBPolicyHelper.canCheckSameTeam(true, alice, null));

        assertTrue(FTBPolicyHelper.canLookupTeam(true, true, alice));
        assertFalse(FTBPolicyHelper.canLookupTeam(false, true, alice));
        assertFalse(FTBPolicyHelper.canLookupTeam(true, false, alice));
        assertFalse(FTBPolicyHelper.canLookupTeam(true, true, null));
    }
}
