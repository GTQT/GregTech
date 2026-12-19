package gregtech.common.metatileentities.multi.multiblockpart.hpca;

import gregtech.api.GTValues;
import gregtech.api.capability.IHPCACoolantProvider;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.mui.GTGuiTextures;
import gregtech.client.renderer.texture.Textures;
import gregtech.client.renderer.texture.cube.SimpleOverlayRenderer;

import net.minecraft.util.ResourceLocation;

import com.cleanroommc.modularui.drawable.UITexture;

public class MetaTileEntityHPCAAdvancedCooler extends MetaTileEntityHPCAComponent implements IHPCACoolantProvider {

    private final boolean supers;
    private final boolean ultimate;

    public MetaTileEntityHPCAAdvancedCooler(ResourceLocation metaTileEntityId, boolean supers, boolean ultimate) {
        super(metaTileEntityId);
        this.supers = supers;
        this.ultimate = ultimate;
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
        return new MetaTileEntityHPCAAdvancedCooler(metaTileEntityId, supers, ultimate);
    }

    @Override
    public boolean isAdvanced() {
        return HPCAComponentMath.coolerIsAdvanced(supers, ultimate);
    }

    @Override//正面覆盖 T/F TODO
    public SimpleOverlayRenderer getFrontOverlay() {
        return isAdvanced() ? Textures.HPCA_ACTIVE_COOLER_OVERLAY : Textures.HPCA_HEAT_SINK_OVERLAY;
    }

    @Override//组件图标(UI) T/F TODO
    public UITexture getComponentIcon() {
        return isAdvanced() ? GTGuiTextures.HPCA_ICON_ACTIVE_COOLER_COMPONENT :
                GTGuiTextures.HPCA_ICON_HEAT_SINK_COMPONENT;
    }

    @Override//运转中正面覆盖 T/F TODO
    public SimpleOverlayRenderer getFrontActiveOverlay() {
        return isAdvanced() ? Textures.HPCA_ACTIVE_COOLER_ACTIVE_OVERLAY : getFrontOverlay();
    }

    @Override//维持(EU/t) T/F
    public int getUpkeepEUt() {
        return GTValues.VA[HPCAComponentMath.coolerUpkeepTier(supers, ultimate)];
    }

    @Override//冷却量 T/F
    public int getCoolingAmount() {
        return HPCAComponentMath.coolerAmount(supers, ultimate);
    }

    @Override
    public boolean isActiveCooler() {
        return true;
    }

    @Override//最大冷却液 T/F
    public int getMaxCoolantPerTick() {
        return HPCAComponentMath.coolerMaxCoolant(supers, ultimate);
    }

    @Override
    public boolean canBeDamaged() {
        return false;
    }
}
