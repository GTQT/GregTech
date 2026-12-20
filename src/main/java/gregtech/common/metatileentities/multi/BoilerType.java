package gregtech.common.metatileentities.multi;

import gregtech.api.mui.GTGuiTheme;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.client.renderer.texture.Textures;

import net.minecraft.block.state.IBlockState;

import static gregtech.common.blocks.BlockBoilerCasing.BoilerCasingType.BRONZE_PIPE;
import static gregtech.common.blocks.BlockBoilerCasing.BoilerCasingType.STEEL_PIPE;
import static gregtech.common.blocks.BlockBoilerCasing.BoilerCasingType.TITANIUM_PIPE;
import static gregtech.common.blocks.BlockBoilerCasing.BoilerCasingType.TUNGSTENSTEEL_PIPE;
import static gregtech.common.blocks.BlockFireboxCasing.FireboxCasingType.BRONZE_FIREBOX;
import static gregtech.common.blocks.BlockFireboxCasing.FireboxCasingType.STEEL_FIREBOX;
import static gregtech.common.blocks.BlockFireboxCasing.FireboxCasingType.TITANIUM_FIREBOX;
import static gregtech.common.blocks.BlockFireboxCasing.FireboxCasingType.TUNGSTENSTEEL_FIREBOX;
import static gregtech.common.blocks.BlockMetalCasing.MetalCasingType.BRONZE_BRICKS;
import static gregtech.common.blocks.BlockMetalCasing.MetalCasingType.STEEL_SOLID;
import static gregtech.common.blocks.BlockMetalCasing.MetalCasingType.TITANIUM_STABLE;
import static gregtech.common.blocks.BlockMetalCasing.MetalCasingType.TUNGSTENSTEEL_ROBUST;
import static gregtech.common.blocks.MetaBlocks.BOILER_CASING;
import static gregtech.common.blocks.MetaBlocks.BOILER_FIREBOX_CASING;
import static gregtech.common.blocks.MetaBlocks.METAL_CASING;

public enum BoilerType implements IBoilerType {

    BRONZE("bronze", 800, 1200,
            METAL_CASING.getState(BRONZE_BRICKS),
            BOILER_FIREBOX_CASING.getState(BRONZE_FIREBOX),
            BOILER_CASING.getState(BRONZE_PIPE),
            Textures.BRONZE_PLATED_BRICKS,
            Textures.BRONZE_FIREBOX,
            Textures.BRONZE_FIREBOX_ACTIVE,
            Textures.LARGE_BRONZE_BOILER,
            200.0D,
            GTGuiTheme.BRONZE),

    STEEL("steel", 1800, 1800,
            METAL_CASING.getState(STEEL_SOLID),
            BOILER_FIREBOX_CASING.getState(STEEL_FIREBOX),
            BOILER_CASING.getState(STEEL_PIPE),
            Textures.SOLID_STEEL_CASING,
            Textures.STEEL_FIREBOX,
            Textures.STEEL_FIREBOX_ACTIVE,
            Textures.LARGE_STEEL_BOILER,
            400.0D,
            GTGuiTheme.STEEL),

    TITANIUM("titanium", 3200, 2400,
            METAL_CASING.getState(TITANIUM_STABLE),
            BOILER_FIREBOX_CASING.getState(TITANIUM_FIREBOX),
            BOILER_CASING.getState(TITANIUM_PIPE),
            Textures.STABLE_TITANIUM_CASING,
            Textures.TITANIUM_FIREBOX,
            Textures.TITANIUM_FIREBOX_ACTIVE,
            Textures.LARGE_TITANIUM_BOILER,
            800.0D,
            GTGuiTheme.STANDARD),

    TUNGSTENSTEEL("tungstensteel", 6400, 3000,
            METAL_CASING.getState(TUNGSTENSTEEL_ROBUST),
            BOILER_FIREBOX_CASING.getState(TUNGSTENSTEEL_FIREBOX),
            BOILER_CASING.getState(TUNGSTENSTEEL_PIPE),
            Textures.ROBUST_TUNGSTENSTEEL_CASING,
            Textures.TUNGSTENSTEEL_FIREBOX,
            Textures.TUNGSTENSTEEL_FIREBOX_ACTIVE,
            Textures.LARGE_TUNGSTENSTEEL_BOILER,
            1600.0D,
            GTGuiTheme.STANDARD);

    public final IBlockState casingState;
    public final IBlockState fireboxState;
    public final IBlockState pipeState;
    public final ICubeRenderer casingRenderer;
    public final ICubeRenderer fireboxIdleRenderer;
    public final ICubeRenderer fireboxActiveRenderer;
    public final ICubeRenderer frontOverlay;
    private final String name;
    private final int steamPerTick;
    private final int ticksToBoiling;
    private final double pollutionPerSecond;
    private final GTGuiTheme uiTheme;

    BoilerType(String name, int steamPerTick, int ticksToBoiling,
               IBlockState casingState, IBlockState fireboxState, IBlockState pipeState,
               ICubeRenderer casingRenderer, ICubeRenderer fireboxIdleRenderer,
               ICubeRenderer fireboxActiveRenderer, ICubeRenderer frontOverlay,
               double pollutionPerSecond, GTGuiTheme uiTheme) {
        this.name = name;
        this.steamPerTick = steamPerTick;
        this.ticksToBoiling = ticksToBoiling;
        this.casingState = casingState;
        this.fireboxState = fireboxState;
        this.pipeState = pipeState;
        this.casingRenderer = casingRenderer;
        this.fireboxIdleRenderer = fireboxIdleRenderer;
        this.fireboxActiveRenderer = fireboxActiveRenderer;
        this.frontOverlay = frontOverlay;
        this.pollutionPerSecond = pollutionPerSecond;
        this.uiTheme = uiTheme;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public int steamPerTick() {return steamPerTick;}

    @Override
    public int getTicksToBoiling() {return ticksToBoiling;}

    @Override
    public IBlockState getCasingState() {return casingState;}

    @Override
    public IBlockState getFireboxState() {return fireboxState;}

    @Override
    public IBlockState getPipeState() {return pipeState;}

    @Override
    public ICubeRenderer getCasingRenderer() {return casingRenderer;}

    @Override
    public ICubeRenderer getFireboxIdleRenderer() {return fireboxIdleRenderer;}

    @Override
    public ICubeRenderer getFireboxActiveRenderer() {return fireboxActiveRenderer;}

    @Override
    public ICubeRenderer getFrontOverlay() {return frontOverlay;}

    @Override
    public double getPollutionPerSecond() {return pollutionPerSecond;}

    @Override
    public GTGuiTheme getUITheme() {return uiTheme;}

    @Override
    public int runtimeBoost(int ticks) {
        if (this == BRONZE) {
            return ticks * 2;
        } else if (this == STEEL) {
            return ticks * 150 / 100;
        } else if (this == TITANIUM) {
            return ticks * 120 / 100;
        }
        return ticks;
    }
}
