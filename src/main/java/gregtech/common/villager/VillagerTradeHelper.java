package gregtech.common.villager;

/**
 * Pure Java 8 credit-tier classification, career level routing, and trade validation helper for
 * {@link VillagerHandler}.
 */
final class VillagerTradeHelper {

    static final int CREDIT_TIER_UNKNOWN = -1;
    static final int CREDIT_TIER_COPPER = 0;
    static final int CREDIT_TIER_CUPRONICKEL = 1;
    static final int CREDIT_TIER_SILVER = 2;
    static final int CREDIT_TIER_GOLD = 3;
    static final int CREDIT_TIER_PLATINUM = 4;

    static final int CAREER_LEVEL_NONE = 0;
    static final int CAREER_LEVEL_1 = 1;
    static final int CAREER_LEVEL_2 = 2;
    static final int CAREER_LEVEL_3 = 3;

    private VillagerTradeHelper() {}

    static boolean matchesMetaItem(boolean stackMissingOrEmpty, boolean sameItem, int stackMeta, int targetMeta) {
        return !stackMissingOrEmpty && sameItem && stackMeta == targetMeta;
    }

    static int resolveCreditTier(boolean isGtMetaItem, int stackMeta, int copperMeta, int cupronickelMeta,
                                 int silverMeta, int goldMeta, int platinumMeta) {
        if (!isGtMetaItem) {
            return CREDIT_TIER_UNKNOWN;
        }
        if (stackMeta == platinumMeta) {
            return CREDIT_TIER_PLATINUM;
        }
        if (stackMeta == goldMeta) {
            return CREDIT_TIER_GOLD;
        }
        if (stackMeta == silverMeta) {
            return CREDIT_TIER_SILVER;
        }
        if (stackMeta == cupronickelMeta) {
            return CREDIT_TIER_CUPRONICKEL;
        }
        if (stackMeta == copperMeta) {
            return CREDIT_TIER_COPPER;
        }
        return CREDIT_TIER_UNKNOWN;
    }

    static int getLvCareerTradeLevel(int creditTier) {
        if (creditTier >= CREDIT_TIER_COPPER && creditTier <= CREDIT_TIER_SILVER) {
            return creditTier + 1;
        }
        return CAREER_LEVEL_NONE;
    }

    static int getMvCareerTradeLevel(int creditTier) {
        if (creditTier == CREDIT_TIER_COPPER || creditTier == CREDIT_TIER_CUPRONICKEL) {
            return CAREER_LEVEL_1;
        }
        if (creditTier == CREDIT_TIER_SILVER) {
            return CAREER_LEVEL_2;
        }
        if (creditTier == CREDIT_TIER_GOLD) {
            return CAREER_LEVEL_3;
        }
        return CAREER_LEVEL_NONE;
    }

    static int getHvCareerTradeLevel(int creditTier) {
        if (creditTier >= CREDIT_TIER_COPPER && creditTier <= CREDIT_TIER_SILVER) {
            return CAREER_LEVEL_1;
        }
        if (creditTier == CREDIT_TIER_GOLD) {
            return CAREER_LEVEL_2;
        }
        if (creditTier == CREDIT_TIER_PLATINUM) {
            return CAREER_LEVEL_3;
        }
        return CAREER_LEVEL_NONE;
    }

    static long computeTradeQuantity(int price) {
        return Math.abs((long) price);
    }

    static boolean isValidTrade(boolean currencyMissingOrEmpty, boolean goodsMissingOrEmpty, int price,
                                int currencyMaxStackSize) {
        if (currencyMissingOrEmpty || goodsMissingOrEmpty) {
            return false;
        }
        long quantity = computeTradeQuantity(price);
        return quantity > 0L && quantity <= currencyMaxStackSize;
    }

    static boolean isPlayerSellingGoods(int price) {
        return price < 0;
    }

    static boolean canAddMerchantRecipe(boolean hasGoods, boolean hasPriceInfo) {
        return hasGoods && hasPriceInfo;
    }
}
