package gregtech.api.capability.impl;

import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable representation of why an {@link AbstractRecipeLogic} cannot currently start or advance a recipe.
 * <p>
 * Structured codes carry an explicit translation key and immutable string arguments so probes/UIs can localize
 * client-side via {@link TextComponentTranslation}. {@link RecipeFailureCode#CUSTOM} always carries a literal text
 * message and never guesses translation keys from string syntax.
 */
public final class RecipeFailure {

    public static final RecipeFailure NONE = new RecipeFailure(RecipeFailureCode.NONE, null, null,
            Collections.emptyList());

    private static final Map<RecipeFailureCode, RecipeFailure> ZERO_ARG_CACHE = buildZeroArgCache();

    private final RecipeFailureCode code;
    @Nullable
    private final String translationKey;
    @Nullable
    private final String customMessage;
    private final List<String> args;

    private RecipeFailure(@NotNull RecipeFailureCode code, @Nullable String translationKey,
                          @Nullable String customMessage, @NotNull List<String> args) {
        this.code = code;
        this.translationKey = translationKey;
        this.customMessage = customMessage;
        this.args = args;
    }

    private static Map<RecipeFailureCode, RecipeFailure> buildZeroArgCache() {
        EnumMap<RecipeFailureCode, RecipeFailure> map = new EnumMap<>(RecipeFailureCode.class);
        map.put(RecipeFailureCode.NONE, NONE);
        for (RecipeFailureCode code : RecipeFailureCode.values()) {
            if (code == RecipeFailureCode.NONE || code == RecipeFailureCode.CUSTOM) {
                continue;
            }
            map.put(code, new RecipeFailure(code, code.getTranslationKey(), null, Collections.emptyList()));
        }
        return map;
    }

    @NotNull
    public static RecipeFailure of(@NotNull RecipeFailureCode code, Object... args) {
        Objects.requireNonNull(code, "code");
        int argCount = args == null ? 0 : args.length;

        if (code == RecipeFailureCode.NONE) {
            if (argCount != 0) {
                throw new IllegalArgumentException("RecipeFailureCode.NONE accepts no arguments, got " + argCount);
            }
            return NONE;
        }

        if (code == RecipeFailureCode.CUSTOM) {
            if (argCount != 1) {
                throw new IllegalArgumentException(
                        "RecipeFailureCode.CUSTOM requires exactly 1 message argument, got " + argCount);
            }
            Object raw = args[0];
            return custom(raw == null ? null : String.valueOf(raw));
        }

        if (argCount == 0) {
            return ZERO_ARG_CACHE.get(code);
        }

        if (code.getDetailedTranslationKey() != null && argCount == code.getDetailedArgCount()) {
            List<String> copied = new ArrayList<>(argCount);
            for (Object arg : args) {
                copied.add(String.valueOf(arg));
            }
            return new RecipeFailure(code, code.getDetailedTranslationKey(), null,
                    Collections.unmodifiableList(copied));
        }

        throw new IllegalArgumentException("Unsupported argument count " + argCount + " for " + code);
    }

    @NotNull
    public static RecipeFailure custom(@Nullable String message) {
        if (message == null || message.isEmpty()) {
            return NONE;
        }
        return new RecipeFailure(RecipeFailureCode.CUSTOM, null, message, Collections.emptyList());
    }

    @NotNull
    public static RecipeFailure fromLegacyMessage(@Nullable String message) {
        if (message == null || message.isEmpty()) {
            return NONE;
        }
        if ("NoneRecipes".equals(message)) {
            return ZERO_ARG_CACHE.get(RecipeFailureCode.NO_RECIPE);
        }
        return custom(message);
    }

    @NotNull
    public RecipeFailureCode getCode() {
        return code;
    }

    public boolean isNone() {
        return code == RecipeFailureCode.NONE;
    }

    @Nullable
    public String getTranslationKey() {
        return translationKey;
    }

    @Nullable
    public String getCustomMessage() {
        return customMessage;
    }

    @NotNull
    public List<String> getArgs() {
        return args;
    }

    @NotNull
    public String toLegacyMessage() {
        if (code == RecipeFailureCode.NONE) {
            return "";
        }
        if (code == RecipeFailureCode.CUSTOM) {
            return customMessage == null ? "" : customMessage;
        }
        if (args.isEmpty()) {
            return code.getLegacyMessage();
        }
        switch (code) {
            case OUTPUT_LIMIT:
                return "配方输出数量超过机器限制（物品输出槽:" + args.get(0) + ", 流体输出槽:" + args.get(1) + "）";
            case LOW_TEMPERATURE:
                return "温度过低，配方需求至少 " + args.get(0) + "K 温度";
            case LOW_HEAT:
                return "热量不足，配方需求至少 " + args.get(0) + " HU/t 热量";
            case LOW_HEAT_FLUX:
                return "供热速率不足，当前 " + args.get(0) + " HU/t，需要 " + args.get(1) + " HU/t";
            case PIPE_THROTTLED:
                return "已达管道流量上限 " + args.get(0) + " HU/t";
            case PIPE_TEMP_MISMATCH:
                return "源温 " + args.get(0) + " K 超过管道或接收仓耐温上限 " + args.get(1) + " K，已安全阻断传热";
            case THERMAL_DERATED:
                return "热力系统已降载（" + args.get(0) + "）";
            case LOW_PRESSURE:
                return "当前压力 " + args.get(0) + " 低于最低需求压力 " + args.get(1);
            case HIGH_PRESSURE:
                return "当前压力 " + args.get(0) + " 超过最高允许压力 " + args.get(1);
            case VACUUM_PUMPING:
                return "正在抽真空，目标压力 " + args.get(0) + "，预计还需 " + args.get(1) + " 秒";
            case EXCESS_DEAD_VOLUME:
                return "死容积占比过高，当前为 " + args.get(0) + "%";
            case PRESSURE_LIMIT:
                return "预计压力 " + args.get(0) + " 超过耐压上限 " + args.get(1);
            default:
                return code.getLegacyMessage();
        }
    }

    /**
     * Returns a fresh {@link ITextComponent} suitable for client-side localization in TOP or chat.
     */
    @NotNull
    public ITextComponent toTextComponent() {
        if (code == RecipeFailureCode.NONE) {
            return new TextComponentString("");
        }
        if (code == RecipeFailureCode.CUSTOM || translationKey == null) {
            return new TextComponentString(customMessage == null ? "" : customMessage);
        }
        return new TextComponentTranslation(translationKey, args.toArray(new Object[0]));
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof RecipeFailure other)) return false;
        return code == other.code &&
                Objects.equals(translationKey, other.translationKey) &&
                Objects.equals(customMessage, other.customMessage) &&
                args.equals(other.args);
    }

    @Override
    public int hashCode() {
        return Objects.hash(code, translationKey, customMessage, args);
    }

    @Override
    public String toString() {
        if (code == RecipeFailureCode.CUSTOM) {
            return "RecipeFailure{code=CUSTOM, customMessage='" + customMessage + "'}";
        }
        return "RecipeFailure{code=" + code + ", translationKey='" + translationKey + "', args=" + args + "}";
    }
}
