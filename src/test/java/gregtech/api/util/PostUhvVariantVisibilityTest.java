package gregtech.api.util;

import gregtech.api.GTValues;
import gregtech.api.block.IGlassTier;
import gregtech.common.ConfigHolder;

import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PostUhvVariantVisibilityTest {

    private final boolean previous = ConfigHolder.client.showPostUhvContent;

    @AfterEach
    void restore() {
        ConfigHolder.client.showPostUhvContent = previous;
    }

    @Test
    void onlyExactSandboxIdsBypassTheMaxTierRule() {
        for (String path : new String[] { "infinite_energy", "creative_chest", "creative_tank",
                "data_access_hatch.creative", "creative_input_bus", "creative_input_hatch",
                "creative_uncertainty_hatch", "creative_parallel_hatch", "creative_overclock_hatch",
                "creative_accelerate_hatch", "creative_thread_hatch", "creative_cross_parallel_hatch" }) {
            assertFalse(PostUhvVisibility.isPostUhvMachine(new ResourceLocation("gregtech", path), GTValues.MAX), path);
        }
        assertTrue(PostUhvVisibility.isPostUhvMachine(new ResourceLocation("addon:creative_tank"), GTValues.MAX));
        assertTrue(PostUhvVisibility.isPostUhvMachine(new ResourceLocation("gregtech:hull.max"), GTValues.MAX));
        assertTrue(PostUhvVisibility.isPostUhvMachine(new ResourceLocation("gregtech:rotor_holder.max"), GTValues.MAX));
        assertFalse(PostUhvVisibility.isPostUhvMachine(new ResourceLocation("gregtech:hull.uhv"), GTValues.UHV));
    }

    @Test
    void glassVisibilityUsesItsDeclaredTier() {
        IGlassTier uv = () -> GTValues.UV;
        IGlassTier uhv = () -> GTValues.UHV;
        IGlassTier uev = () -> GTValues.UEV;
        IGlassTier uxv = () -> GTValues.UXV;
        ConfigHolder.client.showPostUhvContent = false;
        assertFalse(PostUhvVisibility.isVariantHidden(uv));
        assertFalse(PostUhvVisibility.isVariantHidden(uhv));
        assertTrue(PostUhvVisibility.isVariantHidden(uev));
        assertTrue(PostUhvVisibility.isVariantHidden(uxv));
        ConfigHolder.client.showPostUhvContent = true;
        assertFalse(PostUhvVisibility.isVariantHidden(uev));
    }
}
