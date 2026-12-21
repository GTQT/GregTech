package gregtech.core.command.internal;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Pure Java 8 root subcommand classification and argument joining helper for {@link GregTechCommand}.
 */
public final class GregTechCommandHelper {

    public static final int ACTION_DELEGATE = 0;
    public static final int ACTION_COPY = 1;
    public static final int ACTION_UTIL = 2;

    private GregTechCommandHelper() {}

    public static int classifyRootSubcommand(@Nullable String[] args) {
        if (args == null || args.length == 0 || args[0] == null) {
            return ACTION_DELEGATE;
        }
        if ("copy".equals(args[0])) {
            return ACTION_COPY;
        }
        if ("util".equals(args[0])) {
            return ACTION_UTIL;
        }
        return ACTION_DELEGATE;
    }

    @NotNull
    public static String joinCopyArgs(@Nullable String[] args) {
        if (args == null || args.length <= 1) {
            return "";
        }
        StringBuilder message = new StringBuilder();
        for (int i = 1; i < args.length; i++) {
            if (i > 1) {
                message.append(' ');
            }
            if (args[i] != null) {
                message.append(args[i]);
            }
        }
        return message.toString();
    }
}
