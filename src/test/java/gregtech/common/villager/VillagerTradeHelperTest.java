package gregtech.common.villager;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VillagerTradeHelperTest {

    @Test
    void matchesMetaItemEnforcesNonEmptySameItemAndExactMetadata() {
        assertTrue(VillagerTradeHelper.matchesMetaItem(false, true, 12, 12));
        assertFalse(VillagerTradeHelper.matchesMetaItem(true, true, 12, 12));
        assertFalse(VillagerTradeHelper.matchesMetaItem(false, false, 12, 12));
        assertFalse(VillagerTradeHelper.matchesMetaItem(false, true, 12, 13));
    }

    @Test
    void resolveCreditTierMapsAllFiveCreditsAndRejectsUnknown() {
        assertEquals(VillagerTradeHelper.CREDIT_TIER_UNKNOWN,
                VillagerTradeHelper.resolveCreditTier(false, 10, 10, 20, 30, 40, 50));
        assertEquals(VillagerTradeHelper.CREDIT_TIER_COPPER,
                VillagerTradeHelper.resolveCreditTier(true, 10, 10, 20, 30, 40, 50));
        assertEquals(VillagerTradeHelper.CREDIT_TIER_CUPRONICKEL,
                VillagerTradeHelper.resolveCreditTier(true, 20, 10, 20, 30, 40, 50));
        assertEquals(VillagerTradeHelper.CREDIT_TIER_SILVER,
                VillagerTradeHelper.resolveCreditTier(true, 30, 10, 20, 30, 40, 50));
        assertEquals(VillagerTradeHelper.CREDIT_TIER_GOLD,
                VillagerTradeHelper.resolveCreditTier(true, 40, 10, 20, 30, 40, 50));
        assertEquals(VillagerTradeHelper.CREDIT_TIER_PLATINUM,
                VillagerTradeHelper.resolveCreditTier(true, 50, 10, 20, 30, 40, 50));
        assertEquals(VillagerTradeHelper.CREDIT_TIER_UNKNOWN,
                VillagerTradeHelper.resolveCreditTier(true, 99, 10, 20, 30, 40, 50));
    }

    @Test
    void careerTradeLevelsRouteEveryCreditTierToExactLvMvHvSlots() {
        int[] tiers = {
                VillagerTradeHelper.CREDIT_TIER_UNKNOWN,
                VillagerTradeHelper.CREDIT_TIER_COPPER,
                VillagerTradeHelper.CREDIT_TIER_CUPRONICKEL,
                VillagerTradeHelper.CREDIT_TIER_SILVER,
                VillagerTradeHelper.CREDIT_TIER_GOLD,
                VillagerTradeHelper.CREDIT_TIER_PLATINUM
        };
        int[] expectedLv = { 0, 1, 2, 3, 0, 0 };
        int[] expectedMv = { 0, 1, 1, 2, 3, 0 };
        int[] expectedHv = { 0, 1, 1, 1, 2, 3 };
        for (int i = 0; i < tiers.length; i++) {
            assertEquals(expectedLv[i], VillagerTradeHelper.getLvCareerTradeLevel(tiers[i]));
            assertEquals(expectedMv[i], VillagerTradeHelper.getMvCareerTradeLevel(tiers[i]));
            assertEquals(expectedHv[i], VillagerTradeHelper.getHvCareerTradeLevel(tiers[i]));
        }
    }

    @Test
    void tradeValidationQuantityDirectionAndEligibilityEnforceStackBounds() {
        assertEquals(2147483648L, VillagerTradeHelper.computeTradeQuantity(Integer.MIN_VALUE));
        assertTrue(VillagerTradeHelper.isValidTrade(false, false, 64, 64));
        assertTrue(VillagerTradeHelper.isValidTrade(false, false, -64, 64));
        assertFalse(VillagerTradeHelper.isValidTrade(true, false, 1, 64));
        assertFalse(VillagerTradeHelper.isValidTrade(false, true, 1, 64));
        assertFalse(VillagerTradeHelper.isValidTrade(false, false, 1, 0));
        assertFalse(VillagerTradeHelper.isValidTrade(false, false, 0, 64));
        assertFalse(VillagerTradeHelper.isValidTrade(false, false, 65, 64));
        assertFalse(VillagerTradeHelper.isValidTrade(false, false, -65, 64));
        assertFalse(VillagerTradeHelper.isValidTrade(false, false, Integer.MIN_VALUE, 64));

        assertTrue(VillagerTradeHelper.isPlayerSellingGoods(-1));
        assertFalse(VillagerTradeHelper.isPlayerSellingGoods(0));
        assertFalse(VillagerTradeHelper.isPlayerSellingGoods(1));
        assertTrue(VillagerTradeHelper.canAddMerchantRecipe(true, true));
        assertFalse(VillagerTradeHelper.canAddMerchantRecipe(false, true));
        assertFalse(VillagerTradeHelper.canAddMerchantRecipe(true, false));
    }

    @Property
    void validTradePriceNeverExceedsCurrencyStackLimit(
            @ForAll int price,
            @ForAll @IntRange(min = 1, max = 64) int maxStack) {
        boolean valid = VillagerTradeHelper.isValidTrade(false, false, price, maxStack);
        long absPrice = Math.abs((long) price);
        assertEquals(absPrice >= 1L && absPrice <= maxStack, valid);
    }
}
