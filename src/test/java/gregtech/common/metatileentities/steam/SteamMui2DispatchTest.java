package gregtech.common.metatileentities.steam;

import gregtech.api.metatileentity.SteamMetaTileEntity;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.RecipeMaps;
import gregtech.testutil.HeadlessRecipeTestExtension;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.IFMLSidedHandler;
import net.minecraftforge.fml.relauncher.Side;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessRecipeTestExtension.class)
class SteamMui2DispatchTest {

    @Test
    void bronzeAndSteelMachinesDispatchToTheirMui2RecipeMaps() throws ReflectiveOperationException {
        FMLCommonHandler forge = FMLCommonHandler.instance();
        IFMLSidedHandler previous = forge.getSidedDelegate();
        IFMLSidedHandler server = mock(IFMLSidedHandler.class);
        when(server.getSide()).thenReturn(Side.SERVER);
        Field delegate = FMLCommonHandler.class.getDeclaredField("sidedDelegate");
        delegate.setAccessible(true);
        try {
            delegate.set(forge, server);
            for (boolean highPressure : new boolean[] { false, true }) {
                ResourceLocation id = new ResourceLocation("gregtech", highPressure ? "test_steel" : "test_bronze");
                assertMui2(new SteamAlloySmelter(id, highPressure), RecipeMaps.ALLOY_SMELTER_RECIPES);
                assertMui2(new SteamCompressor(id, highPressure), RecipeMaps.COMPRESSOR_RECIPES);
                assertMui2(new SteamExtractor(id, highPressure), RecipeMaps.EXTRACTOR_RECIPES);
                assertMui2(new SteamFurnace(id, highPressure), RecipeMaps.FURNACE_RECIPES);
                assertMui2(new SteamHammer(id, highPressure), RecipeMaps.FORGE_HAMMER_RECIPES);
                assertMui2(new SteamMacerator(id, highPressure), RecipeMaps.MACERATOR_RECIPES);
                assertMui2(new SteamRoaster(id, highPressure), RecipeMaps.ROASTER_RECIPES);
                assertMui2(new SteamRockBreaker(id, highPressure), RecipeMaps.ROCK_BREAKER_RECIPES);
                assertMui2(new SteamVulcanizingPress(id, highPressure), RecipeMaps.VULCANIZING_PRESS_RECIPES);
            }
        } finally {
            delegate.set(forge, previous);
        }
    }

    private static void assertMui2(SteamMetaTileEntity machine, RecipeMap<?> expectedMap) {
        String variant = machine.getClass().getSimpleName() + " " + machine.metaTileEntityId;
        assertSame(expectedMap, machine.getRecipeMap(), variant);
        assertTrue(expectedMap.getRecipeMapUI().usesMui2(), variant);
        assertTrue(machine.usesMui2(), variant);
        assertTrue(machine.hasMachineUI(), variant);
    }
}
