package gregtech.common.pipelike.heat;


import gregtech.api.pipenet.block.material.IMaterialPipeType;
import gregtech.api.unification.material.properties.HeatConductorProperties;
import gregtech.api.unification.ore.OrePrefix;

import org.jetbrains.annotations.NotNull;

public enum HeatConductorType implements IMaterialPipeType<HeatConductorProperties> {

    // 裸热导管道系列：管径只决定吞吐倍率（1x..16x），每格热损失保持材料基础值（lossFactor = 1.0f）
    HEAT_CONDUCTOR_SINGLE("heat_conductor_single", 0.125f, 1, 1.0f, OrePrefix.pipeHeatConductorSingle, -1),
    HEAT_CONDUCTOR_DOUBLE("heat_conductor_double", 0.25f, 2, 1.0f, OrePrefix.pipeHeatConductorDouble, -1),
    HEAT_CONDUCTOR_QUADRUPLE("heat_conductor_quadruple", 0.375f, 4, 1.0f, OrePrefix.pipeHeatConductorQuadruple, -1),
    HEAT_CONDUCTOR_OCTAL("heat_conductor_octal", 0.5f, 8, 1.0f, OrePrefix.pipeHeatConductorOctal, -1),
    HEAT_CONDUCTOR_HEX("heat_conductor_hex", 0.75f, 16, 1.0f, OrePrefix.pipeHeatConductorHex, -1),

    // 隔热热导管道系列：吞吐倍率与裸管相同，隔热层统一把每格热损失降低到 0.255 倍（10 格总损耗 2.02%..4.99%）
    INSULATED_HEAT_CONDUCTOR_SINGLE("insulated_heat_conductor_single", 0.25f, 1, 0.255f, OrePrefix.insulatedHeatConductorSingle, 0),
    INSULATED_HEAT_CONDUCTOR_DOUBLE("insulated_heat_conductor_double", 0.375f, 2, 0.255f, OrePrefix.insulatedHeatConductorDouble, 1),
    INSULATED_HEAT_CONDUCTOR_QUADRUPLE("insulated_heat_conductor_quadruple", 0.5f, 4, 0.255f, OrePrefix.insulatedHeatConductorQuadruple, 2),
    INSULATED_HEAT_CONDUCTOR_OCTAL("insulated_heat_conductor_octal", 0.75f, 8, 0.255f, OrePrefix.insulatedHeatConductorOctal, 3),
    INSULATED_HEAT_CONDUCTOR_HEX("insulated_heat_conductor_hex", 1.0f, 16, 0.255f, OrePrefix.insulatedHeatConductorHex, 4);

    public static final HeatConductorType[] VALUES = values();

    public final String name;
    public final float thickness;
    /** 热量传输倍率，乘到材料的 heatTransfer 上（决定 HU/t 上限）。 */
    public final int heatMultiplier;
    /** 热损失倍数，乘到材料的 heatLossPerBlock 上（1 = 不放大，越大漏得越多）。 */
    public final float lossFactor;
    public final OrePrefix orePrefix;
    /** 渲染用的隔热层等级，-1 表示裸管。 */
    public final int insulationLevel;

    HeatConductorType(String name, float thickness, int heatMultiplier, float lossFactor, OrePrefix orePrefix,
                      int insulationLevel) {
        this.name = name;
        this.thickness = thickness;
        this.heatMultiplier = heatMultiplier;
        this.lossFactor = lossFactor;
        this.orePrefix = orePrefix;
        this.insulationLevel = insulationLevel;
    }

    @NotNull
    @Override
    public String getName() {
        return name;
    }

    @Override
    public float getThickness() {
        return thickness;
    }

    @Override
    public OrePrefix getOrePrefix() {
        return orePrefix;
    }

    @Override
    public HeatConductorProperties modifyProperties(HeatConductorProperties baseProperties) {
        // 基础热传导属性乘以倍率
        int maxTemperature = baseProperties.getMaxTemperature();
        int heatTransfer = baseProperties.getHeatTransfer() * heatMultiplier;
        // 热损失 = 基础热损失 * 损失系数
        float heatLoss = baseProperties.getHeatLossPerBlock() * lossFactor;

        return new HeatConductorProperties(maxTemperature, heatTransfer, heatLoss);
    }

    @Override
    public boolean isPaintable() {
        return true;
    }
}
