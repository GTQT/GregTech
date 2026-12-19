package gregtech.api.items.metaitem;

import gregtech.api.GTValues;
import gregtech.api.capability.FeCompat;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.capability.impl.ElectricItem;
import gregtech.api.items.metaitem.stats.IItemBehaviour;
import gregtech.api.items.metaitem.stats.IItemCapabilityProvider;
import gregtech.api.items.metaitem.stats.IItemComponent;
import gregtech.api.items.metaitem.stats.IItemMaxStackSizeProvider;
import gregtech.api.items.metaitem.stats.IItemModelDispatcher;
import gregtech.api.items.metaitem.stats.ISubItemHandler;
import gregtech.api.util.Mods;
import gregtech.common.ConfigHolder;
import gregtech.integration.baubles.BaublesModule;

import net.minecraft.client.resources.I18n;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;

import java.util.List;

public class ElectricStats implements IItemComponent, IItemCapabilityProvider, IItemMaxStackSizeProvider,
                                      IItemBehaviour, ISubItemHandler, IItemModelDispatcher {

    public static final ElectricStats EMPTY = new ElectricStats(0, 0, false, false);

    public final long maxCharge;
    public final int tier;

    public final boolean chargeable;
    public final boolean dischargeable;

    public ElectricStats(long maxCharge, long tier, boolean chargeable, boolean dischargeable) {
        this.maxCharge = maxCharge;
        this.tier = (int) tier;
        this.chargeable = chargeable;
        this.dischargeable = dischargeable;
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack itemStack = player.getHeldItem(hand);
        IElectricItem electricItem = itemStack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        if (electricItem != null && electricItem.canProvideChargeExternally() && player.isSneaking()) {
            if (!world.isRemote) {
                boolean isInDischargeMode = isInDischargeMode(itemStack);
                String locale = "metaitem.electric.discharge_mode." + (isInDischargeMode ? "disabled" : "enabled");
                player.sendStatusMessage(new TextComponentTranslation(locale), true);
                setInDischargeMode(itemStack, !isInDischargeMode);
            }
            return ActionResult.newResult(EnumActionResult.SUCCESS, itemStack);
        }
        return ActionResult.newResult(EnumActionResult.PASS, itemStack);
    }

    @Override
    public void onUpdate(ItemStack itemStack, Entity entity) {
        IElectricItem electricItem = itemStack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        if (!entity.world.isRemote && entity instanceof EntityPlayer entityPlayer && electricItem != null &&
                electricItem.canProvideChargeExternally() &&
                isInDischargeMode(itemStack) && electricItem.getCharge() > 0L) {

            IInventory inventoryPlayer = entityPlayer.inventory;
            long transferLimit = electricItem.getTransferLimit();
            if (transferLimit <= 0L) {
                return;
            }

            if (Mods.Baubles.isModLoaded()) {
                inventoryPlayer = BaublesModule.getBaublesWrappedInventory(entityPlayer);
            }
            dischargeIntoInventory(electricItem, inventoryPlayer, transferLimit);
        }
    }

    static void dischargeIntoInventory(IElectricItem electricItem, IInventory inventoryPlayer, long transferLimit) {
        if (transferLimit <= 0L) {
            return;
        }
        int euToFeRatio = FeCompat.ratio(false);
        for (int i = 0; i < inventoryPlayer.getSizeInventory(); i++) {
            ItemStack itemInSlot = inventoryPlayer.getStackInSlot(i);
            IElectricItem slotElectricItem = itemInSlot.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM,
                    null);
            IEnergyStorage feEnergyItem = itemInSlot.getCapability(CapabilityEnergy.ENERGY, null);
            if (slotElectricItem != null && !slotElectricItem.canProvideChargeExternally()) {
                long chargedAmount = ElectricItemMath.transferElectricItem(transferLimit, electricItem,
                        slotElectricItem, false);
                if (chargedAmount > 0L) {
                    transferLimit -= chargedAmount;
                    if (transferLimit <= 0L) break;
                }
            } else if (ConfigHolder.compat.energy.nativeEUToFE && euToFeRatio > 0 && feEnergyItem != null) {
                if (feEnergyItem.getEnergyStored() < feEnergyItem.getMaxEnergyStored()) {
                    long energyMissing = (long) feEnergyItem.getMaxEnergyStored() -
                            (long) feEnergyItem.getEnergyStored();
                    long energyToTransfer = ElectricItemMath.clampedEuToTransfer(energyMissing, euToFeRatio,
                            transferLimit);
                    if (energyToTransfer > 0L) {
                        long maxDischargeAmount = Math.min(energyToTransfer,
                                electricItem.discharge(energyToTransfer, electricItem.getTier(), false, true, true));
                        if (maxDischargeAmount > 0L) {
                            long insertedEu = Math.min(maxDischargeAmount,
                                    FeCompat.insertEu(feEnergyItem, maxDischargeAmount));
                            if (insertedEu > 0L) {
                                long discharged = electricItem.discharge(insertedEu, electricItem.getTier(), false,
                                        true, false);
                                transferLimit -= discharged;
                                if (transferLimit <= 0L) break;
                            }
                        }
                    }
                }
            }
        }
    }

    private static long chargeElectricItem(long maxDischargeAmount, IElectricItem source, IElectricItem target) {
        return ElectricItemMath.transferElectricItem(maxDischargeAmount, source, target, false);
    }

    private static void setInDischargeMode(ItemStack itemStack, boolean isDischargeMode) {
        NBTTagCompound tagCompound = itemStack.getTagCompound();
        if (isDischargeMode) {
            if (tagCompound == null) {
                tagCompound = new NBTTagCompound();
                itemStack.setTagCompound(tagCompound);
            }
            tagCompound.setBoolean("DischargeMode", true);
        } else {
            if (tagCompound != null) {
                tagCompound.removeTag("DischargeMode");
                if (tagCompound.isEmpty()) {
                    itemStack.setTagCompound(null);
                }
            }
        }
    }

    @Override
    public void addInformation(ItemStack itemStack, List<String> lines) {
        IElectricItem electricItem = itemStack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        if (electricItem != null && electricItem.canProvideChargeExternally()) {
            addTotalChargeTooltip(lines, electricItem.getMaxCharge(), electricItem.getTier());
            if (isInDischargeMode(itemStack)) {
                lines.add(I18n.format("metaitem.electric.discharge_mode.enabled"));
            } else {
                lines.add(I18n.format("metaitem.electric.discharge_mode.disabled"));
            }
            lines.add(I18n.format("metaitem.electric.discharge_mode.tooltip"));
        }
    }

    private static void addTotalChargeTooltip(List<String> tooltip, long maxCharge, int tier) {
        int safeTier = ElectricItemMath.clampedTierIndex(tier, GTValues.V.length);
        long seconds = ElectricItemMath.remainingSeconds(maxCharge, GTValues.V[safeTier]);
        int unitCode = ElectricItemMath.durationUnitCode(seconds);
        long chargeTime = ElectricItemMath.durationDisplayValue(seconds);
        String unitKey = unitCode == 0 ? "metaitem.battery.charge_unit.second" :
                unitCode == 1 ? "metaitem.battery.charge_unit.minute" : "metaitem.battery.charge_unit.hour";
        tooltip.add(I18n.format("metaitem.battery.charge_time", chargeTime, I18n.format(unitKey),
                GTValues.VNF[ElectricItemMath.clampedTierIndex(tier, GTValues.VNF.length)]));
    }

    private static boolean isInDischargeMode(ItemStack itemStack) {
        NBTTagCompound tagCompound = itemStack.getTagCompound();
        return tagCompound != null && tagCompound.getBoolean("DischargeMode");
    }

    @Override
    public int getMaxStackSize(ItemStack itemStack, int defaultValue) {
        IElectricItem electricItem = itemStack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        if (electricItem == null || electricItem.getCharge() == 0L) {
            return defaultValue;
        }
        return 1;
    }

    @Override
    public String getItemSubType(ItemStack itemStack) {
        return "";
    }

    @Override
    public void getSubItems(ItemStack itemStack, CreativeTabs creativeTab, NonNullList<ItemStack> subItems) {
        ItemStack copy = itemStack.copy();
        IElectricItem electricItem = copy.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        if (electricItem != null) {
            electricItem.charge(electricItem.getMaxCharge(), electricItem.getTier(), true, false);
            subItems.add(copy);
        } else {
            subItems.add(copy);
        }
    }

    @Override
    public ICapabilityProvider createProvider(ItemStack itemStack) {
        return new ElectricItem(itemStack, maxCharge, tier, chargeable, dischargeable);
    }

    public static ElectricStats createElectricItem(long maxCharge, long tier) {
        return new ElectricStats(maxCharge, tier, true, false);
    }

    public static ElectricStats createRechargeableBattery(long maxCharge, int tier) {
        return new ElectricStats(maxCharge, tier, true, true);
    }

    public static ElectricStats createBattery(long maxCharge, int tier, boolean rechargeable) {
        return new ElectricStats(maxCharge, tier, rechargeable, true);
    }

    @Override
    public int getModelIndex(ItemStack itemStack, int maxIndex) {
        IElectricItem electricItem = itemStack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        if (electricItem != null) {
            return ElectricItemMath.modelIndex(electricItem.getCharge(), electricItem.getMaxCharge(), maxIndex);
        }
        return 0;
    }
}
