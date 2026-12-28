package gregtech.common.items.behaviors;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.items.gui.ItemUIFactory;
import gregtech.api.items.metaitem.stats.IItemBehaviour;
import gregtech.api.mui.factory.MetaItemGuiFactory;
import gregtech.api.util.GTUtility;
import gregtech.api.util.LocalizationUtils;
import gregtech.common.mui.prospector.ProspectorMode;
import gregtech.common.mui.prospector.ProspectorScan;
import gregtech.common.mui.prospector.ProspectorSyncHandler;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants;

import com.cleanroommc.modularui.factory.HandGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public class ProspectorScannerBehavior implements IItemBehaviour, ItemUIFactory {

    private static final int FLUID_PROSPECTION_THRESHOLD = GTValues.HV;
    private static final int BEDROCK_ORE_PROSPECTION_THRESHOLD = GTValues.EV;

    private final int radius;
    private final int tier;

    public ProspectorScannerBehavior(int radius, int tier) {
        this.radius = radius;
        this.tier = tier;
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(@NotNull World world, @NotNull EntityPlayer player, EnumHand hand) {
        ItemStack heldItem = player.getHeldItem(hand);
        if (!world.isRemote && !player.isSpectator()) {
            if (player.isSneaking()) {
                ProspectorMode next = getMode(heldItem).next();
                while (!isModeAvailable(next, tier)) next = next.next();
                setMode(heldItem, next);
                player.sendStatusMessage(new TextComponentTranslation(next.unlocalizedName), true);
            } else if (!isModeAvailable(getMode(heldItem), tier)) {
                return ActionResult.newResult(EnumActionResult.FAIL, heldItem);
            } else if (player.isCreative() || ProspectorScan.canPay(battery(heldItem), ProspectorScan.cost(tier))) {
                MetaItemGuiFactory.open(player, hand);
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

    private static IElectricItem battery(ItemStack stack) {
        return stack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
    }

    @Override
    public ModularPanel buildUI(HandGuiData data, PanelSyncManager manager, UISettings settings) {
        EntityPlayer owner = data.getPlayer();
        ItemStack stack = data.getUsedItemStack();
        ProspectorMode mode = getMode(stack);
        int dimension = owner.dimension;
        if (!manager.isClient()) {
            settings.canInteractWith(player -> player == owner && player.isEntityAlive() && !player.isSpectator() &&
                    player.dimension == dimension && player.getHeldItem(data.getHand()) == stack &&
                    isModeAvailable(mode, tier) && getMode(stack) == mode &&
                    MetaItemGuiFactory.INSTANCE.canInteractWith(player, data));
        }

        ModularPanel panel = ModularPanel.defaultPanel("electric_prospector", 316, 218)
                .disableHoverThemeBackground(true);
        ProspectorSyncHandler sync = new ProspectorSyncHandler();
        manager.syncValue("prospector", sync);
        if (manager.isClient()) {
            if (GTValues.isClientSide()) sync.attachClient(panel, stack, radius);
        } else {
            sync.start(owner, radius, tier, mode, () -> battery(stack));
        }
        manager.onServerTick(sync::tick);
        return panel;
    }

    @Override
    public void addInformation(ItemStack itemStack, List<String> lines) {
        IItemBehaviour.super.addInformation(itemStack, lines);
        if (tier >= BEDROCK_ORE_PROSPECTION_THRESHOLD) {
            lines.add(LocalizationUtils.format("metaitem.prospector.tooltip.bedrock_ore", radius));
        } else if (tier >= FLUID_PROSPECTION_THRESHOLD) {
            lines.add(LocalizationUtils.format("metaitem.prospector.tooltip.fluids", radius));
        } else {
            lines.add(LocalizationUtils.format("metaitem.prospector.tooltip.ores", radius));
        }

        lines.add(LocalizationUtils.format(getMode(itemStack).unlocalizedName));
    }
}
