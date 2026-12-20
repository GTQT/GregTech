package gregtech.api.capability.impl;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Structured failure codes reported by {@link AbstractRecipeLogic} and its subclasses.
 */
public enum RecipeFailureCode {

    NONE(null, null, 0, ""),
    NO_RECIPE("gregtech.top.recipe_failure.no_recipe", null, 0, "NoneRecipes"),
    INPUT_CHANGED("gregtech.top.recipe_failure.input_changed", null, 0,
            "配方匹配失败：输入可能被共用仓口的机器取走"),
    OUTPUT_FULL("gregtech.top.recipe_failure.output_full", null, 0,
            "输出仓已满，产物无法继续输出（清空或设置销毁产物）"),
    ITEM_OUTPUT_BLOCKED("gregtech.top.recipe_failure.item_output_blocked", null, 0,
            "当前物品输出条件无法满足配方需求"),
    FLUID_OUTPUT_BLOCKED("gregtech.top.recipe_failure.fluid_output_blocked", null, 0,
            "当前流体输出条件无法满足配方需求"),
    OUTPUT_LIMIT("gregtech.top.recipe_failure.output_limit",
            "gregtech.top.recipe_failure.output_limit_detail", 2,
            "配方输出数量超过机器限制"),
    LOW_POWER("gregtech.top.recipe_failure.low_power", null, 0,
            "电力不足，无法满足当前配方的运行需求"),
    LOW_STEAM("gregtech.multiblock.steam.low_steam", null, 0,
            "蒸汽不足，无法满足当前配方的运行需求"),
    VENT_BLOCKED("gregtech.top.recipe_failure.vent_blocked", null, 0,
            "排气受阻，请清理排气口阻挡方块"),
    LOW_TEMPERATURE("gregtech.top.recipe_failure.low_temperature",
            "gregtech.top.recipe_failure.low_temperature_amount", 1,
            "温度过低，无法满足配方需求"),
    LOW_HEAT("gregtech.top.recipe_failure.low_heat",
            "gregtech.top.recipe_failure.low_heat_amount", 1,
            "热量不足，无法满足当前配方的运行需求"),
    CUSTOM(null, null, 1, ""),
    LOW_HEAT_FLUX("gregtech.top.recipe_failure.low_heat_flux",
            "gregtech.top.recipe_failure.low_heat_flux_detail", 2,
            "供热速率不足"),
    PIPE_THROTTLED("gregtech.top.recipe_failure.pipe_throttled",
            "gregtech.top.recipe_failure.pipe_throttled_detail", 1,
            "已达管道流量上限"),
    PIPE_TEMP_MISMATCH("gregtech.top.recipe_failure.pipe_temp_mismatch",
            "gregtech.top.recipe_failure.pipe_temp_mismatch_detail", 2,
            "源温超过管道或接收仓耐温上限，已安全阻断传热"),
    THERMAL_DERATED("gregtech.top.recipe_failure.thermal_derated",
            "gregtech.top.recipe_failure.thermal_derated_detail", 1,
            "热力系统已降载"),
    NO_WATER("gregtech.top.recipe_failure.no_water", null, 0, "缺水"),
    LOW_PRESSURE("gregtech.top.recipe_failure.low_pressure",
            "gregtech.top.recipe_failure.low_pressure_detail", 2,
            "压力过低"),
    HIGH_PRESSURE("gregtech.top.recipe_failure.high_pressure",
            "gregtech.top.recipe_failure.high_pressure_detail", 2,
            "压力过高"),
    VACUUM_PUMPING("gregtech.top.recipe_failure.vacuum_pumping",
            "gregtech.top.recipe_failure.vacuum_pumping_detail", 2,
            "正在抽真空"),
    EXCESS_DEAD_VOLUME("gregtech.top.recipe_failure.excess_dead_volume",
            "gregtech.top.recipe_failure.excess_dead_volume_detail", 1,
            "死容积占比过高"),
    PRESSURE_CONFLICT("gregtech.top.recipe_failure.pressure_conflict", null, 0, "压力要求冲突"),
    NO_PRESSURE_CONTAINER("gregtech.top.recipe_failure.no_pressure_container", null, 0, "缺少压力容器"),
    PRESSURE_LIMIT("gregtech.top.recipe_failure.pressure_limit",
            "gregtech.top.recipe_failure.pressure_limit_detail", 2,
            "预计压力超过耐压上限");

    @Nullable
    private final String translationKey;
    @Nullable
    private final String detailedTranslationKey;
    private final int detailedArgCount;
    @NotNull
    private final String legacyMessage;

    RecipeFailureCode(@Nullable String translationKey, @Nullable String detailedTranslationKey,
                      int detailedArgCount, @NotNull String legacyMessage) {
        this.translationKey = translationKey;
        this.detailedTranslationKey = detailedTranslationKey;
        this.detailedArgCount = detailedArgCount;
        this.legacyMessage = legacyMessage;
    }

    @Nullable
    public String getTranslationKey() {
        return translationKey;
    }

    @Nullable
    public String getDetailedTranslationKey() {
        return detailedTranslationKey;
    }

    public int getDetailedArgCount() {
        return detailedArgCount;
    }

    @NotNull
    public String getLegacyMessage() {
        return legacyMessage;
    }
}
