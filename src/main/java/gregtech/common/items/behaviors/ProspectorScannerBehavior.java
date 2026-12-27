package gregtech.common.items.behaviors;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.gui.GuiTextures;
import gregtech.api.gui.ModularUI;
import gregtech.api.gui.impl.ModularUIContainer;
import gregtech.api.gui.widgets.LabelWidget;
import gregtech.api.items.gui.ItemUIFactory;
import gregtech.api.items.gui.PlayerInventoryHolder;
import gregtech.api.items.metaitem.stats.IItemBehaviour;
import gregtech.api.util.GTUtility;
import gregtech.common.gui.widget.prospector.ProspectorMode;
import gregtech.common.gui.widget.prospector.widget.WidgetOreList;
import gregtech.common.gui.widget.prospector.widget.WidgetProspectingMap;
import gregtech.common.gui.widget.terminal.SearchComponent;

import net.minecraft.client.resources.I18n;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants;

import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

public class ProspectorScannerBehavior implements IItemBehaviour, ItemUIFactory, SearchComponent.IWidgetSearch<String> {

    private static final long VOLTAGE_FACTOR = 16L;
    private static final int FLUID_PROSPECTION_THRESHOLD = GTValues.HV;
    private static final int BEDROCK_ORE_PROSPECTION_THRESHOLD = GTValues.EV;

    private final int radius;
    private final int tier;

    private WidgetOreList widgetOreList;

    public ProspectorScannerBehavior(int radius, int tier) {
        this.radius = radius + 1;
        this.tier = tier;
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(@NotNull World world, @NotNull EntityPlayer player, EnumHand hand) {
        ItemStack heldItem = player.getHeldItem(hand);
        if (!world.isRemote) {
            if (player.isSneaking()) {
                ItemStack stack = player.getHeldItem(hand);
                ProspectorMode current = getMode(stack);
                ProspectorMode next = current;
                do {
                    next = next.next();
                    if (isModeAvailable(next, tier)) {
                        setMode(stack, next);
                        player.sendStatusMessage(new TextComponentTranslation(next.unlocalizedName), true);
                        break;
                    }
                } while (next != current);
            } else if (checkCanUseScanner(heldItem, player, true)) {
                new PlayerInventoryHolder(player, hand).openUI();
            } else {
                player.sendMessage(new TextComponentTranslation("behavior.prospector.not_enough_energy"));
            }
        }
        return ActionResult.newResult(EnumActionResult.SUCCESS, heldItem);
    }

    private static boolean isModeAvailable(ProspectorMode mode, int tier) {
        if (mode == ProspectorMode.BEDROCK_FLUID) {
            return tier >= FLUID_PROSPECTION_THRESHOLD;
        } else if (mode == ProspectorMode.BEDROCK_ORE) {
            return tier >= BEDROCK_ORE_PROSPECTION_THRESHOLD;
        } else {
            return true; // ORE 等普通模式始终可用
        }
    }

    @NotNull
    private static ProspectorMode getMode(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return ProspectorMode.ORE;
        }
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null) {
            return ProspectorMode.ORE;
        }
        if (tag.hasKey("Mode", Constants.NBT.TAG_INT)) {
            int index = ItemBehaviorMath.clampModeIndex(tag.getInteger("Mode"), ProspectorMode.VALUES.length);
            return ProspectorMode.VALUES[index];
        }
        return ProspectorMode.ORE;
    }

    private static void setMode(ItemStack stack, @NotNull ProspectorMode mode) {
        NBTTagCompound tagCompound = GTUtility.getOrCreateNbtCompound(stack);
        tagCompound.setInteger("Mode", mode.ordinal());
    }

    private boolean checkCanUseScanner(ItemStack stack, @NotNull EntityPlayer player, boolean simulate) {
        int clampedTier = ItemBehaviorMath.clampModeIndex(tier, GTValues.V.length);
        return player.isCreative() || drainEnergy(stack, GTValues.V[clampedTier] / VOLTAGE_FACTOR, simulate);
    }

    private static boolean drainEnergy(@NotNull ItemStack stack, long amount, boolean simulate) {
        IElectricItem electricItem = stack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        if (electricItem == null) return false;

        return electricItem.discharge(amount, Integer.MAX_VALUE, true, false, simulate) >= amount;
    }

    @Override
    public ModularUI createUI(PlayerInventoryHolder holder, @NotNull EntityPlayer entityPlayer) {
        ProspectorMode mode = getMode(holder.getCurrentItem());
        ModularUI.Builder builder = ModularUI.builder(GuiTextures.BORDERED_BACKGROUND, 332, 200);
        WidgetOreList oreList = new WidgetOreList(32 * radius - 6, 18, 332 - 32 * radius, 176);
        if (entityPlayer.world != null && entityPlayer.world.isRemote) {
            this.widgetOreList = oreList;
        }
        builder.widget(oreList);
        builder.widget(new WidgetProspectingMap(6, 18, radius, oreList, mode, 1));
        // Cardinal directions
        builder.widget(new LabelWidget(3 + (16 * (radius * 2 - 1)) / 2, 14, "N", 0xAAAAAA).setShadow(true));
        builder.widget(new LabelWidget(3 + (16 * (radius * 2 - 1)) / 2, 14 + 16 * (radius * 2 - 1), "S", 0xAAAAAA)
                .setShadow(true));
        builder.widget(new LabelWidget(3, 15 + (16 * (radius * 2 - 1)) / 2, "W", 0xAAAAAA).setShadow(true));
        builder.widget(new LabelWidget(3 + 16 * (radius * 2 - 1), 15 + (16 * (radius * 2 - 1)) / 2, "E", 0xAAAAAA)
                .setShadow(true));
        return builder.label(6, 6, getTranslationKey()).build(holder, entityPlayer);
    }

    private String getTranslationKey() {
        int clampedTier = ItemBehaviorMath.clampModeIndex(tier, GTValues.VN.length);
        return String.format("metaitem.electric_prospector.%s.name", GTValues.VN[clampedTier].toLowerCase(Locale.ROOT));
    }

    @Override
    public void addInformation(ItemStack itemStack, List<String> lines) {
        IItemBehaviour.super.addInformation(itemStack, lines);
        if (tier >= BEDROCK_ORE_PROSPECTION_THRESHOLD) {
            lines.add(I18n.format("metaitem.prospector.tooltip.bedrock_ore", radius));
        } else if (tier >= FLUID_PROSPECTION_THRESHOLD) {
            lines.add(I18n.format("metaitem.prospector.tooltip.fluids", radius));
        } else {
            lines.add(I18n.format("metaitem.prospector.tooltip.ores", radius));
        }

        lines.add(I18n.format(getMode(itemStack).unlocalizedName));
    }

    @Override
    public String resultDisplay(String result) {
        if (widgetOreList != null) {
            return widgetOreList.ores.get(result);
        }
        return "";
    }

    @Override
    public void selectResult(String result) {
        if (widgetOreList != null) {
            widgetOreList.setSelected(result);
        }
    }

    @Override
    public void search(String word, Consumer<String> find) {
        if (widgetOreList != null) {
            word = word.toLowerCase(Locale.ROOT);
            for (Map.Entry<String, String> entry : widgetOreList.ores.entrySet()) {
                if (entry.getKey().toLowerCase(Locale.ROOT).contains(word) ||
                        entry.getValue().toLowerCase(Locale.ROOT).contains(word)) {
                    find.accept(entry.getKey());
                }
            }
        }
    }

    @Override
    public void onUpdate(ItemStack itemStack, Entity entity) {
        if (entity instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) entity;
            if (player.openContainer instanceof ModularUIContainer) {
                ModularUIContainer modularUIContainer = (ModularUIContainer) player.openContainer;
                if (modularUIContainer.getModularUI().holder instanceof PlayerInventoryHolder) {
                    if (((PlayerInventoryHolder) (modularUIContainer).getModularUI().holder).getCurrentItem() ==
                            itemStack) {
                        if (!player.isCreative()) {
                            if (checkCanUseScanner(itemStack, player, true)) {
                                int clampedTier = ItemBehaviorMath.clampModeIndex(tier, GTValues.V.length);
                                drainEnergy(itemStack, GTValues.V[clampedTier] / VOLTAGE_FACTOR, false);
                            } else {
                                player.closeScreen();
                            }
                        }
                    }
                }
            }
        }
    }
}
