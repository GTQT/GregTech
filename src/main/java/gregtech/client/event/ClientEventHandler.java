package gregtech.client.event;

import gregtech.api.GTValues;
import gregtech.api.block.VariantActiveBlock;
import gregtech.api.items.armor.ArmorMetaItem;
import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.items.metaitem.stats.IItemBehaviour;
import gregtech.api.items.metaitem.stats.IItemHUDProvider;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.metatileentity.multiblock.MultiblockWithDisplayBase;
import gregtech.api.util.CapesRegistry;
import gregtech.client.particle.GTParticleManager;
import gregtech.client.renderer.handler.BlockHighlightRenderer;
import gregtech.client.renderer.handler.BlockPosHighlightRenderer;
import gregtech.client.renderer.handler.GhostBlockRenderer;
import gregtech.client.renderer.handler.MultiblockPreviewRenderer;
import gregtech.client.utils.BloomEffectUtil;
import gregtech.client.utils.DepthTextureUtil;
import gregtech.client.utils.TooltipHelper;
import gregtech.common.ConfigHolder;
import gregtech.common.metatileentities.multi.electric.centralmonitor.MetaTileEntityMonitorScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.client.event.DrawBlockHighlightEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import org.jetbrains.annotations.NotNull;

import java.util.Map;
import java.util.UUID;

import static gregtech.api.GTValues.CLIENT_TIME;

@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(Side.CLIENT)
public class ClientEventHandler {

    @SuppressWarnings("ConstantValue")
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDrawBlockHighlight(DrawBlockHighlightEvent event) {
        if (event.getTarget().getBlockPos() == null) {
            return;
        }
        TileEntity tileEntity = event.getPlayer().world.getTileEntity(event.getTarget().getBlockPos());
        if (tileEntity instanceof MetaTileEntityHolder) {
            if (((MetaTileEntityHolder) tileEntity).getMetaTileEntity() instanceof MetaTileEntityMonitorScreen) {
                event.setCanceled(true);
                return;
            }
        }
        BlockHighlightRenderer.handleMaterialHighlight(event);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onDrawMachineHighlight(DrawBlockHighlightEvent event) {
        BlockHighlightRenderer.handleMachineHighlight(event);
    }

    @SubscribeEvent
    public static void onPreWorldRender(TickEvent.RenderTickEvent event) {
        DepthTextureUtil.onPreWorldRender(event);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        GTParticleManager.clientTick(event);
        TooltipHelper.onClientTick(event);
        if (event.phase == TickEvent.Phase.END) {
            CLIENT_TIME++;
            GhostBlockRenderer.onClientTick();
        }
    }

    @SubscribeEvent
    public static void onRenderWorldLast(RenderWorldLastEvent event) {
        DepthTextureUtil.renderWorld(event);
        MultiblockPreviewRenderer.renderWorldLastEvent(event);
        GhostBlockRenderer.renderWorldLastEvent(event);
        BlockPosHighlightRenderer.renderWorldLastEvent(event);
        GTParticleManager.renderWorld(event);
    }

    @SubscribeEvent
    public static void onRenderGameOverlayPre(RenderGameOverlayEvent.Pre event) {
        if (ConfigHolder.misc.debug && event instanceof RenderGameOverlayEvent.Text text) {
            GTParticleManager.debugOverlay(text);
        }
    }

    private static final Map<UUID, ResourceLocation> DEFAULT_CAPES = new Object2ObjectOpenHashMap<>();

    @SubscribeEvent
    public static void onPlayerRender(RenderPlayerEvent.Pre event) {
        AbstractClientPlayer clientPlayer = (AbstractClientPlayer) event.getEntityPlayer();
        if (clientPlayer.hasPlayerInfo() && clientPlayer.playerInfo != null) {
            Map<MinecraftProfileTexture.Type, ResourceLocation> playerTextures = clientPlayer.playerInfo.playerTextures;
            UUID uuid = clientPlayer.getPersistentID();
            ResourceLocation defaultPlayerCape;
            if (!DEFAULT_CAPES.containsKey(uuid)) {
                defaultPlayerCape = playerTextures.get(MinecraftProfileTexture.Type.CAPE);
                DEFAULT_CAPES.put(uuid, defaultPlayerCape);
            } else {
                defaultPlayerCape = DEFAULT_CAPES.get(uuid);
            }
            ResourceLocation cape = CapesRegistry.getPlayerCape(uuid);
            playerTextures.put(MinecraftProfileTexture.Type.CAPE, cape == null ? defaultPlayerCape : cape);
        }
    }

    @SubscribeEvent
    public static void onConfigChanged(ConfigChangedEvent.PostConfigChangedEvent event) {
        if (GTValues.MODID.equals(event.getModID()) && event.isWorldRunning()) {
            Minecraft.getMinecraft().renderGlobal.loadRenderers();
        }
    }

    @SubscribeEvent
    public static void onRenderArmorHUD(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.inGameHasFocus && mc.world != null && !mc.gameSettings.showDebugInfo && Minecraft.isGuiEnabled()) {
            renderHUDMetaArmor(mc.player.inventory.armorItemInSlot(EntityEquipmentSlot.HEAD.getIndex()));
            renderHUDMetaArmor(mc.player.inventory.armorItemInSlot(EntityEquipmentSlot.CHEST.getIndex()));
            renderHUDMetaArmor(mc.player.inventory.armorItemInSlot(EntityEquipmentSlot.LEGS.getIndex()));
            renderHUDMetaArmor(mc.player.inventory.armorItemInSlot(EntityEquipmentSlot.FEET.getIndex()));
            renderHUDMetaItem(mc.player.getHeldItem(EnumHand.MAIN_HAND));
            renderHUDMetaItem(mc.player.getHeldItem(EnumHand.OFF_HAND));
        }
    }

    private static void renderHUDMetaArmor(@NotNull ItemStack stack) {
        if (stack.getItem() instanceof ArmorMetaItem) {
            ArmorMetaItem<?>.ArmorMetaValueItem valueItem = ((ArmorMetaItem<?>) stack.getItem()).getItem(stack);
            if (valueItem == null) return;
            if (valueItem.getArmorLogic() instanceof IItemHUDProvider) {
                IItemHUDProvider.tryDrawHud((IItemHUDProvider) valueItem.getArmorLogic(), stack);
            }
        }
    }

    private static void renderHUDMetaItem(@NotNull ItemStack stack) {
        if (stack.getItem() instanceof MetaItem<?>) {
            MetaItem<?>.MetaValueItem valueItem = ((MetaItem<?>) stack.getItem()).getItem(stack);
            if (valueItem == null) return;
            for (IItemBehaviour behaviour : valueItem.getBehaviours()) {
                if (behaviour instanceof IItemHUDProvider) {
                    IItemHUDProvider.tryDrawHud((IItemHUDProvider) behaviour, stack);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!event.getWorld().isRemote || event.getWorld() != Minecraft.getMinecraft().world) return;
        // A full chunk packet can replace an existing chunk without Unload. Load precedes the new tile tags.
        int dimension = event.getWorld().provider.getDimension();
        for (BlockPos pos : VariantActiveBlock.clearControllersInChunk(
                dimension, event.getChunk().x, event.getChunk().z)) {
            event.getWorld().markBlockRangeForRenderUpdate(pos, pos);
        }
    }

    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (!event.getWorld().isRemote || event.getWorld() != Minecraft.getMinecraft().world) return;
        // TileEntity.onChunkUnload is deferred until after a replacement chunk may have received its snapshot.
        for (TileEntity tile : event.getChunk().getTileEntityMap().values()) {
            if (tile instanceof MetaTileEntityHolder holder &&
                    holder.getMetaTileEntity() instanceof MultiblockWithDisplayBase display) {
                display.clearClientVariants();
            }
        }
    }

    @SubscribeEvent
    public static void onWorldUnload(WorldEvent.Unload event) {
        if (event.getWorld().isRemote && event.getWorld() == Minecraft.getMinecraft().world) {
            VariantActiveBlock.clearActiveBlocks(event.getWorld().provider.getDimension());
        }
        BloomEffectUtil.invalidateWorldTickets(event.getWorld());
    }
}
