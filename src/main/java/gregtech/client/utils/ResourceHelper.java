package gregtech.client.utils;

import gregtech.api.GTValues;
import gregtech.api.util.GTUtility;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.apache.commons.io.IOUtils;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;

/**
 * Original copied from com.brandon3055.draconicevolution.helpers;
 * <p>
 * Modified for improved performance.
 */
@SideOnly(Side.CLIENT)
public final class ResourceHelper {

    public static final String RESOURCE_PREFIX = GTValues.MODID + ":";

    private static final Map<String, ResourceLocation> cachedResources = new HashMap<>();
    private static final String DIR_FORMAT = "textures/%s.png";

    private ResourceHelper() {/**/}

    public static void bindTexture(ResourceLocation texture) {
        Minecraft.getMinecraft().renderEngine.bindTexture(texture);
    }

    public static ResourceLocation getResource(String rs) {
        if (!cachedResources.containsKey(rs)) {
            cachedResources.put(rs, new ResourceLocation(RESOURCE_PREFIX + rs));
        }
        return cachedResources.get(rs);
    }

    @SuppressWarnings("unused")
    public static ResourceLocation getResourceRAW(String rs) {
        if (!cachedResources.containsKey(rs)) {
            cachedResources.put(rs, new ResourceLocation(rs));
        }
        return cachedResources.get(rs);
    }

    public static void bindTexture(String rs) {
        bindTexture(getResource(rs));
    }

    public static boolean isResourceExist(String rs) {
        if (!cachedResources.containsKey(rs)) {
            URL url = ResourceHelper.class.getResource(String.format("/assets/%s/%s", GTValues.MODID, rs));
            if (url == null) return false;
            cachedResources.put(rs, GTUtility.gregtechId(rs));
        }
        return true;
    }

    public static boolean doResourcepacksHaveTexture(@NotNull String modid, @NotNull String textureResource,
                                                     boolean format) {
        if (format) textureResource = String.format(DIR_FORMAT, textureResource);
        return doResourcepacksHaveResource(modid, textureResource);
    }

    public static boolean doResourcepacksHaveResource(@NotNull String modid, @NotNull String resource) {
        return doResourcepacksHaveResource(new ResourceLocation(modid, resource));
    }

    public static boolean doResourcepacksHaveResource(@NotNull ResourceLocation resource) {
        IResourceManager manager = Minecraft.getMinecraft().getResourceManager();
        try {
            IResource ignored = manager.getResource(resource);
            IOUtils.closeQuietly(ignored);
            return true;
        } catch (IOException ignored) {
            return false;
        }
    }

    // Mod jar resources only, bypassing active resource packs.
    public static boolean isTextureExist(@NotNull String modid, @NotNull String textureResource) {
        URL url = ResourceHelper.class.getResource(String.format("/assets/%s/textures/%s.png", modid, textureResource));
        return url != null;
    }

    @SuppressWarnings("unused")
    public static boolean isTextureExist(@NotNull ResourceLocation textureResource) {
        return isTextureExist(textureResource.getNamespace(), textureResource.getPath());
    }
}
