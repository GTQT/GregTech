package gregtech.core.sound.internal;

import gregtech.api.GregTechAPI;
import gregtech.api.modules.IModuleContainer;
import gregtech.api.sound.ISoundManager;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;

public class SoundManager implements ISoundManager {

    private static final SoundManager INSTANCE = new SoundManager();

    // This cannot be marked `@SideOnly(Side.CLIENT)`, because the server will report it as a missing field
    // when `INSTANCE` is instantiated on the server side
    private final Object2ObjectMap<BlockPos, ISound> soundMap = new Object2ObjectOpenHashMap<>();

    private SoundManager() {/**/}

    public static SoundManager getInstance() {
        return INSTANCE;
    }

    @Override
    public SoundEvent registerSound(String modName, String soundName) {
        ResourceLocation location = new ResourceLocation(modName, soundName);
        SoundEvent event = new SoundEvent(location);
        event.setRegistryName(location);
        ForgeRegistries.SOUND_EVENTS.register(event);
        return event;
    }

    @Override
    public SoundEvent registerSound(String soundName) {
        IModuleContainer container = GregTechAPI.moduleManager != null ?
                GregTechAPI.moduleManager.getLoadedContainer() : null;
        String containerId = SoundManagerHelper.resolveSoundDomain(container != null ? container.getID() : null);
        return registerSound(containerId, soundName);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public ISound startTileSound(ResourceLocation soundName, float volume, BlockPos pos) {
        return startTileSound(soundName, volume, SoundManagerHelper.DEFAULT_TILE_SOUND_PITCH, pos);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public ISound startTileSound(ResourceLocation soundName, float volume, float pitch, BlockPos pos) {
        ISound sound = soundMap.get(pos);
        SoundHandler soundHandler = Minecraft.getMinecraft().getSoundHandler();
        boolean isPlaying = sound != null && soundHandler.isSoundPlaying(sound);
        boolean isPositioned = isPlaying && sound instanceof PositionedSoundRecord;
        float currentPitch = isPositioned ? sound.getPitch() : 0.0F;
        int action = SoundManagerHelper.resolveTileSoundAction(
                sound != null, isPlaying, isPositioned, currentPitch, pitch);
        if (action == SoundManagerHelper.TILE_SOUND_ACTION_KEEP) {
            return sound;
        }
        if (action == SoundManagerHelper.TILE_SOUND_ACTION_RESTART) {
            soundHandler.stopSound(sound);
            SoundManagerHelper.removeTrackedSound(soundMap, pos);
        }
        sound = new PositionedSoundRecord(soundName, SoundCategory.BLOCKS, volume, pitch,
                true, 0, ISound.AttenuationType.LINEAR,
                SoundManagerHelper.blockCenterCoordinate(pos.getX()),
                SoundManagerHelper.blockCenterCoordinate(pos.getY()),
                SoundManagerHelper.blockCenterCoordinate(pos.getZ()));

        SoundManagerHelper.putTrackedSound(soundMap, pos, sound);
        soundHandler.playSound(sound);
        return sound;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void stopTileSound(BlockPos pos) {
        ISound sound = SoundManagerHelper.removeTrackedSound(soundMap, pos);
        if (sound != null) {
            Minecraft.getMinecraft().getSoundHandler().stopSound(sound);
        }
    }
}
