package gregtech.common.villager;

import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.util.GTLog;
import gregtech.common.items.MetaItems;

import net.minecraft.entity.IMerchant;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.village.MerchantRecipe;
import net.minecraft.village.MerchantRecipeList;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.VillagerRegistry;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static gregtech.api.unification.material.Materials.Aluminium;
import static gregtech.api.unification.material.Materials.Bronze;
import static gregtech.api.unification.material.Materials.Coal;
import static gregtech.api.unification.material.Materials.Copper;
import static gregtech.api.unification.material.Materials.Diamond;
import static gregtech.api.unification.material.Materials.Gold;
import static gregtech.api.unification.material.Materials.Invar;
import static gregtech.api.unification.material.Materials.Lead;
import static gregtech.api.unification.material.Materials.Steel;
import static gregtech.api.unification.material.Materials.Tin;
import static gregtech.common.items.MetaItems.CAPACITOR;
import static gregtech.common.items.MetaItems.CONVEYOR_MODULE_HV;
import static gregtech.common.items.MetaItems.CONVEYOR_MODULE_LV;
import static gregtech.common.items.MetaItems.CONVEYOR_MODULE_MV;
import static gregtech.common.items.MetaItems.CREDIT_COPPER;
import static gregtech.common.items.MetaItems.CREDIT_CUPRONICKEL;
import static gregtech.common.items.MetaItems.CREDIT_GOLD;
import static gregtech.common.items.MetaItems.CREDIT_PLATINUM;
import static gregtech.common.items.MetaItems.CREDIT_SILVER;
import static gregtech.common.items.MetaItems.DIODE;
import static gregtech.common.items.MetaItems.ELECTRIC_MOTOR_HV;
import static gregtech.common.items.MetaItems.ELECTRIC_MOTOR_LV;
import static gregtech.common.items.MetaItems.ELECTRIC_MOTOR_MV;
import static gregtech.common.items.MetaItems.ELECTRIC_PISTON_HV;
import static gregtech.common.items.MetaItems.ELECTRIC_PISTON_LV;
import static gregtech.common.items.MetaItems.ELECTRIC_PISTON_MV;
import static gregtech.common.items.MetaItems.ELECTRIC_PUMP_HV;
import static gregtech.common.items.MetaItems.ELECTRIC_PUMP_LV;
import static gregtech.common.items.MetaItems.ELECTRIC_PUMP_MV;
import static gregtech.common.items.MetaItems.ELECTRONIC_CIRCUIT_LV;
import static gregtech.common.items.MetaItems.ELECTRONIC_CIRCUIT_MV;
import static gregtech.common.items.MetaItems.INDUCTOR;
import static gregtech.common.items.MetaItems.INTEGRATED_CIRCUIT_HV;
import static gregtech.common.items.MetaItems.INTEGRATED_CIRCUIT_LV;
import static gregtech.common.items.MetaItems.INTEGRATED_CIRCUIT_MV;
import static gregtech.common.items.MetaItems.MAINFRAME_IV;
import static gregtech.common.items.MetaItems.PROCESSOR_ASSEMBLY_HV;
import static gregtech.common.items.MetaItems.PROCESSOR_MV;
import static gregtech.common.items.MetaItems.RESISTOR;
import static gregtech.common.items.MetaItems.SMD_CAPACITOR;
import static gregtech.common.items.MetaItems.SMD_DIODE;
import static gregtech.common.items.MetaItems.SMD_INDUCTOR;
import static gregtech.common.items.MetaItems.SMD_RESISTOR;
import static gregtech.common.items.MetaItems.SMD_TRANSISTOR;
import static gregtech.common.items.MetaItems.TRANSISTOR;
import static gregtech.common.items.MetaItems.VACUUM_TUBE;
import static gregtech.common.items.MetaItems.WORKSTATION_EV;

@Mod.EventBusSubscriber
public class VillagerHandler {

    // 常量定义
    public static final String FOLK_SCIENTIST_ID = "gregtech:folk_scientist";
    private static final String FOLK_SCIENTIST_TEXTURE = "gregtech:textures/entity/villagers/folk_scientist.png";
    private static final String ZOMBIE_VILLAGER_TEXTURE = "minecraft:textures/entity/villagers/zombie_villager.png";

    // 职业等级常量
    private static final String CAREER_LEVEL_LV = "level_lv";
    private static final String CAREER_LEVEL_MV = "level_mv";
    private static final String CAREER_LEVEL_HV = "level_hv";

    // 交易列表
    private static final List<GregtechTradeList> GREGTECH_TRADE_LISTS = new ArrayList<>();

    public static VillagerRegistry.VillagerProfession FOLK_SCIENTIST_PROFESSION;

    /**
     * 初始化交易列表
     */
    private static void initTradeLists() {
        GREGTECH_TRADE_LISTS.clear();
        //自定义交易列表参数详解   构造参数传递的货币，然后调用的ListItemForEmeralds ,这个方法俩参数  第一个 传递货物(ItemStack) 和货物的数量范围 PriceInfo

        //第一位表示货币
        //第二位表示等价货币可购买的商品
        ItemStack copperIngot = OreDictUnifier.get(OrePrefix.ingot, Copper);
        if (copperIngot.isEmpty()) {
            GTLog.logger.error("Copper ingot is empty while initializing villager trades");
        }
        //材料
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_COPPER.getStackForm())
                .setItemForCurrency(copperIngot, new EntityVillager.PriceInfo(1, 4)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_COPPER.getStackForm())
                .setItemForCurrency(OreDictUnifier.get(OrePrefix.ingot, Tin), new EntityVillager.PriceInfo(1, 4)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_COPPER.getStackForm())
                .setItemForCurrency(OreDictUnifier.get(OrePrefix.ingot, Lead), new EntityVillager.PriceInfo(1, 4)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_COPPER.getStackForm())
                .setItemForCurrency(OreDictUnifier.get(OrePrefix.gem, Coal), new EntityVillager.PriceInfo(1, 4)));

        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_CUPRONICKEL.getStackForm())
                .setItemForCurrency(OreDictUnifier.get(OrePrefix.ingot, Steel), new EntityVillager.PriceInfo(1, 2)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_CUPRONICKEL.getStackForm())
                .setItemForCurrency(OreDictUnifier.get(OrePrefix.ingot, Gold), new EntityVillager.PriceInfo(1, 2)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_CUPRONICKEL.getStackForm())
                .setItemForCurrency(OreDictUnifier.get(OrePrefix.ingot, Invar), new EntityVillager.PriceInfo(1, 2)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_CUPRONICKEL.getStackForm())
                .setItemForCurrency(OreDictUnifier.get(OrePrefix.ingot, Bronze), new EntityVillager.PriceInfo(1, 2)));

        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_SILVER.getStackForm())
                .setItemForCurrency(OreDictUnifier.get(OrePrefix.ingot, Aluminium), new EntityVillager.PriceInfo(1, 2)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_SILVER.getStackForm())
                .setItemForCurrency(OreDictUnifier.get(OrePrefix.ingot, Gold), new EntityVillager.PriceInfo(1, 2)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_SILVER.getStackForm())
                .setItemForCurrency(OreDictUnifier.get(OrePrefix.gem, Diamond), new EntityVillager.PriceInfo(1, 2)));

        //杂项
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_CUPRONICKEL.getStackForm())
                .setItemForCurrency(new ItemStack(Blocks.GLASS), new EntityVillager.PriceInfo(1, 2)));

        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_SILVER.getStackForm())
                .setItemForCurrency(new ItemStack(Blocks.PISTON), new EntityVillager.PriceInfo(1, 2)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_SILVER.getStackForm())
                .setItemForCurrency(new ItemStack(Blocks.STICKY_PISTON), new EntityVillager.PriceInfo(1, 2)));

        //SMD
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_SILVER.getStackForm())
                .setItemForCurrency(RESISTOR.getStackForm(), new EntityVillager.PriceInfo(1, 4)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_SILVER.getStackForm())
                .setItemForCurrency(DIODE.getStackForm(), new EntityVillager.PriceInfo(1, 4)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_SILVER.getStackForm())
                .setItemForCurrency(CAPACITOR.getStackForm(), new EntityVillager.PriceInfo(1, 4)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_SILVER.getStackForm())
                .setItemForCurrency(TRANSISTOR.getStackForm(), new EntityVillager.PriceInfo(1, 4)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_SILVER.getStackForm())
                .setItemForCurrency(INDUCTOR.getStackForm(), new EntityVillager.PriceInfo(1, 4)));

        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_GOLD.getStackForm())
                .setItemForCurrency(SMD_CAPACITOR.getStackForm(), new EntityVillager.PriceInfo(4, 16)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_GOLD.getStackForm())
                .setItemForCurrency(SMD_DIODE.getStackForm(), new EntityVillager.PriceInfo(4, 16)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_GOLD.getStackForm())
                .setItemForCurrency(SMD_RESISTOR.getStackForm(), new EntityVillager.PriceInfo(4, 16)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_GOLD.getStackForm())
                .setItemForCurrency(SMD_TRANSISTOR.getStackForm(), new EntityVillager.PriceInfo(4, 16)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_GOLD.getStackForm())
                .setItemForCurrency(SMD_INDUCTOR.getStackForm(), new EntityVillager.PriceInfo(4, 16)));

        //电路
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_CUPRONICKEL.getStackForm())
                .setItemForCurrency(VACUUM_TUBE.getStackForm(), new EntityVillager.PriceInfo(1, 2)));

        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_SILVER.getStackForm())
                .setItemForCurrency(ELECTRONIC_CIRCUIT_LV.getStackForm(), new EntityVillager.PriceInfo(2, 4)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_SILVER.getStackForm())
                .setItemForCurrency(ELECTRONIC_CIRCUIT_MV.getStackForm(), new EntityVillager.PriceInfo(1, 2)));

        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_GOLD.getStackForm())
                .setItemForCurrency(INTEGRATED_CIRCUIT_LV.getStackForm(), new EntityVillager.PriceInfo(4, 8)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_GOLD.getStackForm())
                .setItemForCurrency(INTEGRATED_CIRCUIT_MV.getStackForm(), new EntityVillager.PriceInfo(2, 4)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_GOLD.getStackForm())
                .setItemForCurrency(INTEGRATED_CIRCUIT_HV.getStackForm(), new EntityVillager.PriceInfo(1, 2)));

        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_PLATINUM.getStackForm())
                .setItemForCurrency(PROCESSOR_MV.getStackForm(), new EntityVillager.PriceInfo(8, 16)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_PLATINUM.getStackForm())
                .setItemForCurrency(PROCESSOR_ASSEMBLY_HV.getStackForm(), new EntityVillager.PriceInfo(4, 8)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_PLATINUM.getStackForm())
                .setItemForCurrency(WORKSTATION_EV.getStackForm(), new EntityVillager.PriceInfo(2, 4)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_PLATINUM.getStackForm())
                .setItemForCurrency(MAINFRAME_IV.getStackForm(), new EntityVillager.PriceInfo(1, 2)));

        //部件
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_SILVER.getStackForm())
                .setItemForCurrency(ELECTRIC_PISTON_LV.getStackForm(), new EntityVillager.PriceInfo(1, 4)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_SILVER.getStackForm())
                .setItemForCurrency(ELECTRIC_MOTOR_LV.getStackForm(), new EntityVillager.PriceInfo(1, 4)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_SILVER.getStackForm())
                .setItemForCurrency(CONVEYOR_MODULE_LV.getStackForm(), new EntityVillager.PriceInfo(1, 4)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_SILVER.getStackForm())
                .setItemForCurrency(ELECTRIC_PUMP_LV.getStackForm(), new EntityVillager.PriceInfo(1, 4)));

        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_GOLD.getStackForm())
                .setItemForCurrency(ELECTRIC_PISTON_MV.getStackForm(), new EntityVillager.PriceInfo(1, 4)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_GOLD.getStackForm())
                .setItemForCurrency(ELECTRIC_MOTOR_MV.getStackForm(), new EntityVillager.PriceInfo(1, 4)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_GOLD.getStackForm())
                .setItemForCurrency(CONVEYOR_MODULE_MV.getStackForm(), new EntityVillager.PriceInfo(1, 4)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_GOLD.getStackForm())
                .setItemForCurrency(ELECTRIC_PUMP_MV.getStackForm(), new EntityVillager.PriceInfo(1, 4)));

        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_PLATINUM.getStackForm())
                .setItemForCurrency(ELECTRIC_PISTON_HV.getStackForm(), new EntityVillager.PriceInfo(1, 4)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_PLATINUM.getStackForm())
                .setItemForCurrency(ELECTRIC_MOTOR_HV.getStackForm(), new EntityVillager.PriceInfo(1, 4)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_PLATINUM.getStackForm())
                .setItemForCurrency(CONVEYOR_MODULE_HV.getStackForm(), new EntityVillager.PriceInfo(1, 4)));
        GREGTECH_TRADE_LISTS.add(new GregtechTradeList(CREDIT_PLATINUM.getStackForm())
                .setItemForCurrency(ELECTRIC_PUMP_HV.getStackForm(), new EntityVillager.PriceInfo(1, 4)));
    }

    @SubscribeEvent
    public static void onVillagerProfessionRegistration(
            RegistryEvent.Register<VillagerRegistry.VillagerProfession> event) {


        // 创建并注册民间科学家职业
        FOLK_SCIENTIST_PROFESSION = new VillagerRegistry.VillagerProfession(
                FOLK_SCIENTIST_ID,
                FOLK_SCIENTIST_TEXTURE,
                ZOMBIE_VILLAGER_TEXTURE
        );

        event.getRegistry().register(FOLK_SCIENTIST_PROFESSION);

    }

    public static void registerTrade(){
        initTradeLists();
        // 创建三个子职业等级
        VillagerRegistry.VillagerCareer careerLv = new VillagerRegistry.VillagerCareer(FOLK_SCIENTIST_PROFESSION,
                CAREER_LEVEL_LV);
        VillagerRegistry.VillagerCareer careerMv = new VillagerRegistry.VillagerCareer(FOLK_SCIENTIST_PROFESSION,
                CAREER_LEVEL_MV);
        VillagerRegistry.VillagerCareer careerHv = new VillagerRegistry.VillagerCareer(FOLK_SCIENTIST_PROFESSION,
                CAREER_LEVEL_HV);

        int copperMeta = CREDIT_COPPER.getMetaValue();
        int cupronickelMeta = CREDIT_CUPRONICKEL.getMetaValue();
        int silverMeta = CREDIT_SILVER.getMetaValue();
        int goldMeta = CREDIT_GOLD.getMetaValue();
        int platinumMeta = CREDIT_PLATINUM.getMetaValue();

        // 为每个职业等级添加对应的交易
        for (GregtechTradeList gregtechTradeList : GREGTECH_TRADE_LISTS) {
            ItemStack currency = gregtechTradeList.currencyStack;
            boolean isGtMeta = currency != null && !currency.isEmpty() && currency.getItem() == MetaItems.GT_META_ITEM;
            int stackMeta = isGtMeta ? currency.getMetadata() : -1;
            int creditTier = VillagerTradeHelper.resolveCreditTier(isGtMeta, stackMeta,
                    copperMeta, cupronickelMeta, silverMeta, goldMeta, platinumMeta);
            int hvLevel = VillagerTradeHelper.getHvCareerTradeLevel(creditTier);
            if (hvLevel > VillagerTradeHelper.CAREER_LEVEL_NONE) {
                careerHv.addTrade(hvLevel, gregtechTradeList);
            }
            int mvLevel = VillagerTradeHelper.getMvCareerTradeLevel(creditTier);
            if (mvLevel > VillagerTradeHelper.CAREER_LEVEL_NONE) {
                careerMv.addTrade(mvLevel, gregtechTradeList);
            }
            int lvLevel = VillagerTradeHelper.getLvCareerTradeLevel(creditTier);
            if (lvLevel > VillagerTradeHelper.CAREER_LEVEL_NONE) {
                careerLv.addTrade(lvLevel, gregtechTradeList);
            }
        }
    }

    public static boolean isItemEqual(ItemStack item1, MetaItem<?>.MetaValueItem item2) {
        if (item2 == null) {
            return false;
        }
        boolean missingOrEmpty = item1 == null || item1.isEmpty();
        return VillagerTradeHelper.matchesMetaItem(missingOrEmpty,
                !missingOrEmpty && item1.getItem() == MetaItems.GT_META_ITEM,
                missingOrEmpty ? -1 : item1.getMetadata(), item2.getMetaValue());
    }
    /**
     * 自定义GregTech交易列表实现
     */
    public static class GregtechTradeList implements EntityVillager.ITradeList {

        public ItemStack currencyStack;
        public ItemStack goodsStack;
        private EntityVillager.PriceInfo priceInfo;

        public GregtechTradeList() {
            this.currencyStack = new ItemStack(Items.EMERALD);
        }

        public GregtechTradeList(ItemStack currencyStack) {
            this.currencyStack = currencyStack.copy();
        }

        /**
         * 设置用货币购买物品的交易
         *
         * @param item      要购买的物品
         * @param priceInfo 价格信息
         * @return 当前交易列表实例，用于链式调用
         */
        public GregtechTradeList setItemForCurrency(ItemStack item, EntityVillager.PriceInfo priceInfo) {
            this.goodsStack = item.copy();
            this.priceInfo = priceInfo;
            return this;
        }

        @Nullable
        static MerchantRecipe createRecipe(ItemStack currency, ItemStack goods, int price) {
            boolean currencyMissing = currency == null || currency.isEmpty();
            boolean goodsMissing = goods == null || goods.isEmpty();
            int maxStack = currencyMissing ? 0 : currency.getMaxStackSize();
            if (!VillagerTradeHelper.isValidTrade(currencyMissing, goodsMissing, price, maxStack)) {
                GTLog.logger.error("Invalid villager trade of {} for {} at price {}", goods, currency, price);
                return null;
            }
            ItemStack payment = currency.copy();
            payment.setCount((int) VillagerTradeHelper.computeTradeQuantity(price));
            ItemStack tradedGoods = goods.copy();
            return VillagerTradeHelper.isPlayerSellingGoods(price) ?
                    new MerchantRecipe(tradedGoods, payment) : new MerchantRecipe(payment, tradedGoods);
        }

        @Override
        public void addMerchantRecipe(@NotNull IMerchant merchant, @NotNull MerchantRecipeList recipeList,
                                      @NotNull Random random) {
            if (!VillagerTradeHelper.canAddMerchantRecipe(goodsStack != null, priceInfo != null)) {
                return; // 未正确初始化的交易不添加
            }

            MerchantRecipe recipe = createRecipe(currencyStack, goodsStack, priceInfo.getPrice(random));
            if (recipe != null) recipeList.add(recipe);
        }
    }
}
