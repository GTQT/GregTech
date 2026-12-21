package gregtech.common.villager;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.village.MerchantRecipe;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class VillagerTradeTest {

    @BeforeAll
    static void init() {
        Bootstrap.register();
    }

    @Test
    void tradeDirectionPreservesTheConfiguredGoodsQuantity() {
        ItemStack currency = new ItemStack(Items.EMERALD);
        ItemStack goods = new ItemStack(Items.PAPER, 5);

        MerchantRecipe purchase = VillagerHandler.GregtechTradeList.createRecipe(currency, goods, 3);
        MerchantRecipe sale = VillagerHandler.GregtechTradeList.createRecipe(currency, goods, -3);

        assertNotNull(purchase);
        assertNotNull(sale);
        assertEquals(3, purchase.getItemToBuy().getCount());
        assertEquals(5, purchase.getItemToSell().getCount());
        assertEquals(5, sale.getItemToBuy().getCount());
        assertEquals(3, sale.getItemToSell().getCount());
        assertEquals(1, currency.getCount());
    }

    @Test
    void rejectsInvalidPriceWithoutProducingAnEmptyTrade() {
        ItemStack currency = new ItemStack(Items.EMERALD);
        ItemStack goods = new ItemStack(Items.PAPER);

        assertNull(VillagerHandler.GregtechTradeList.createRecipe(currency, goods, 0));
        assertNull(VillagerHandler.GregtechTradeList.createRecipe(currency, goods, 65));
        assertNull(VillagerHandler.GregtechTradeList.createRecipe(currency, goods, Integer.MIN_VALUE));
        assertNull(VillagerHandler.GregtechTradeList.createRecipe(currency, ItemStack.EMPTY, 1));
        assertNull(VillagerHandler.GregtechTradeList.createRecipe(null, goods, 1));
        assertNull(VillagerHandler.GregtechTradeList.createRecipe(currency, null, 1));
    }
}
