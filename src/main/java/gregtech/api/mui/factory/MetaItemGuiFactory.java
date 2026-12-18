package gregtech.api.mui.factory;

import gregtech.api.items.gui.ItemUIFactory;
import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.util.GTLog;

import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumHand;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.cleanroommc.modularui.api.IGuiHolder;
import com.cleanroommc.modularui.factory.AbstractUIFactory;
import com.cleanroommc.modularui.factory.GuiManager;
import com.cleanroommc.modularui.factory.HandGuiData;
import com.cleanroommc.modularui.network.ModularNetwork;
import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

public class MetaItemGuiFactory extends AbstractUIFactory<HandGuiData> {

    public static final MetaItemGuiFactory INSTANCE = new MetaItemGuiFactory();

    private MetaItemGuiFactory() {
        super("gregtech:meta_item");
    }

    public static void open(EntityPlayer player, EnumHand hand) {
        MetaItemHandGuiData guiData = Support.prepareServerOpen(player, hand);
        if (guiData != null) {
            GuiManager.open(INSTANCE, guiData, (EntityPlayerMP) player);
        }
    }

    @Override
    public boolean canInteractWith(EntityPlayer player, HandGuiData guiData) {
        return super.canInteractWith(player, guiData) && Support.canInteractWith(player, guiData);
    }

    @Override
    public @NotNull IGuiHolder<HandGuiData> getGuiHolder(HandGuiData data) {
        return Support.getGuiHolder(data);
    }

    @Override
    public void writeGuiData(HandGuiData guiData, PacketBuffer buffer) {
        Support.writeGuiData(guiData, buffer);
    }

    @Override
    public @NotNull HandGuiData readGuiData(EntityPlayer player, PacketBuffer buffer) {
        return Support.readGuiData(player, buffer);
    }

    // Isolated from AbstractUIFactory so pure JVM tests can exercise resolution without ModularUI's optional IMuiScreen.
    static final class Support {

        // ModularUI requires a non-null holder and panel during OpenGuiPacket handling, so stale swaps
        // resolve to an empty self-closing holder instead of throwing on the client network thread.
        private static final ItemUIFactory STALE_OPEN_HOLDER = new ItemUIFactory() {

            @Override
            public ModularPanel buildUI(HandGuiData guiData, PanelSyncManager guiSyncManager, UISettings settings) {
                settings.canInteractWith(player -> false);
                settings.customContainer(StaleMetaItemContainer::new);
                return ModularPanel.defaultPanel("stale_meta_item_ui", 1, 1);
            }
        };

        private Support() {}

        @Nullable
        static MetaItemHandGuiData prepareServerOpen(EntityPlayer player, EnumHand hand) {
            Objects.requireNonNull(player);
            Objects.requireNonNull(hand);
            if (!(player instanceof EntityPlayerMP serverPlayer)) {
                GTLog.logger.warn("Ignored MetaItemGuiFactory.open for non-server player {} in hand {}", player, hand);
                return null;
            }
            ItemStack held = serverPlayer.getHeldItem(hand);
            if (resolveValidUIManager(held) == null) {
                GTLog.logger.warn("Ignored MetaItemGuiFactory.open for {} in hand {}: held stack {} has no MetaItem UI",
                        serverPlayer.getName(), hand, held);
                return null;
            }
            int expectedSlot = hand == EnumHand.MAIN_HAND ? serverPlayer.inventory.currentItem : -1;
            return new MetaItemHandGuiData(serverPlayer, hand, expectedSlot, held.getItem(), held.getMetadata());
        }

        static boolean canInteractWith(@Nullable EntityPlayer player, @NotNull HandGuiData guiData) {
            return player != null &&
                    player == guiData.getPlayer() &&
                    matchesExpectedMetaItem(player, guiData) &&
                    resolveValidUIManager(player.getHeldItem(guiData.getHand())) != null;
        }

        static @NotNull IGuiHolder<HandGuiData> getGuiHolder(@NotNull HandGuiData data) {
            EntityPlayer player = data.getPlayer();
            ItemStack stack = data.getUsedItemStack();
            if (!matchesExpectedMetaItem(player, data)) {
                logStaleOpenOnce(data, "held stack no longer matches opened MetaItem", stack);
                return STALE_OPEN_HOLDER;
            }
            ItemUIFactory uiManager = resolveValidUIManager(stack);
            if (uiManager == null) {
                logStaleOpenOnce(data, "held stack has no MetaItem UI", stack);
                return STALE_OPEN_HOLDER;
            }
            return uiManager;
        }

        static void writeGuiData(@NotNull HandGuiData guiData, @NotNull PacketBuffer buffer) {
            buffer.writeByte(guiData.getHand().ordinal());
            if (guiData instanceof MetaItemHandGuiData metaData && metaData.expectedItem != null) {
                buffer.writeBoolean(true);
                buffer.writeVarInt(metaData.expectedSlot);
                buffer.writeVarInt(Item.getIdFromItem(metaData.expectedItem));
                buffer.writeVarInt(metaData.expectedMeta);
                return;
            }
            ItemStack held = guiData.getUsedItemStack();
            if (resolveValidUIManager(held) != null) {
                int expectedSlot = guiData.getHand() == EnumHand.MAIN_HAND ? guiData.getPlayer().inventory.currentItem : -1;
                buffer.writeBoolean(true);
                buffer.writeVarInt(expectedSlot);
                buffer.writeVarInt(Item.getIdFromItem(held.getItem()));
                buffer.writeVarInt(held.getMetadata());
            } else {
                buffer.writeBoolean(false);
            }
        }

        static @NotNull HandGuiData readGuiData(@NotNull EntityPlayer player, @NotNull PacketBuffer buffer) {
            int handOrdinal = buffer.readByte();
            EnumHand[] hands = EnumHand.values();
            EnumHand hand = (handOrdinal >= 0 && handOrdinal < hands.length) ? hands[handOrdinal] : EnumHand.MAIN_HAND;
            if (!buffer.isReadable() || !buffer.readBoolean()) {
                return new HandGuiData(player, hand);
            }
            int expectedSlot = buffer.readVarInt();
            int expectedItemId = buffer.readVarInt();
            int expectedMeta = buffer.readVarInt();
            Item expectedItem = expectedItemId > 0 ? Item.getItemById(expectedItemId) : null;
            return new MetaItemHandGuiData(player, hand, expectedSlot, expectedItem, expectedMeta);
        }

        @Nullable
        static ItemUIFactory resolveValidUIManager(@Nullable ItemStack stack) {
            if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof MetaItem<?> metaItem)) {
                return null;
            }
            MetaItem<?>.MetaValueItem valueItem = metaItem.getItem(stack);
            return valueItem == null ? null : valueItem.getUIManager();
        }

        static boolean matchesExpectedMetaItem(@Nullable EntityPlayer player, @NotNull HandGuiData guiData) {
            if (player == null) {
                return false;
            }
            ItemStack held = player.getHeldItem(guiData.getHand());
            if (held.isEmpty()) {
                return false;
            }
            if (guiData instanceof MetaItemHandGuiData metaData) {
                if (metaData.getHand() == EnumHand.MAIN_HAND && player.inventory.currentItem != metaData.expectedSlot) {
                    return false;
                }
                return metaData.expectedItem != null &&
                        held.getItem() == metaData.expectedItem &&
                        held.getMetadata() == metaData.expectedMeta;
            }
            return true;
        }

        private static void logStaleOpenOnce(HandGuiData data, String reason, ItemStack held) {
            if (data instanceof MetaItemHandGuiData metaData) {
                if (metaData.staleLogged) {
                    return;
                }
                metaData.staleLogged = true;
            }
            GTLog.logger.warn("Aborted stale MetaItem GUI open for {} in hand {} ({}): held={}",
                    data.getPlayer().getName(), data.getHand(), reason, held);
        }
    }

    static final class MetaItemHandGuiData extends HandGuiData {

        final int expectedSlot;
        @Nullable
        final Item expectedItem;
        final int expectedMeta;
        private boolean staleLogged;

        MetaItemHandGuiData(EntityPlayer player, EnumHand hand, int expectedSlot,
                            @Nullable Item expectedItem, int expectedMeta) {
            super(player, hand);
            this.expectedSlot = expectedSlot;
            this.expectedItem = expectedItem;
            this.expectedMeta = expectedMeta;
        }
    }

    private static final class StaleMetaItemContainer extends ModularContainer {

        @Override
        public void onModularContainerOpened() {
            super.onModularContainerOpened();
            EntityPlayer player = getPlayer();
            if (player == null || player.world == null || player.openContainer != this) {
                return;
            }
            if (player.world.isRemote) {
                dismissClientLocally(player);
            } else {
                player.closeScreen();
            }
        }

        @SideOnly(Side.CLIENT)
        private static void dismissClientLocally(EntityPlayer player) {
            // Dismiss locally without CPacketCloseWindow or CloseAllGuiPacket so a stale open
            // cannot close a newer server container (e.g. a chest or another GUI) after a slot swap.
            ModularNetwork.CLIENT.closeAll(player, false);
            if (player instanceof EntityPlayerSP clientPlayer) {
                clientPlayer.closeScreenAndDropStack();
            } else {
                player.openContainer = player.inventoryContainer;
            }
        }
    }
}
