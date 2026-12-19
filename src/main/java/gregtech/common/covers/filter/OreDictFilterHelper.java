package gregtech.common.covers.filter;

final class OreDictFilterHelper {

    static final int STATUS_WAITING = 0;
    static final int STATUS_SUCCESS = 1;
    static final int STATUS_WARN = 2;
    static final int STATUS_ERROR = 3;

    private OreDictFilterHelper() {}

    static String highlightRule(String text) {
        StringBuilder builder = new StringBuilder(text);
        for (int i = 0; i < builder.length(); i++) {
            switch (builder.charAt(i)) {
                case '|', '&', '^', '(', ')' -> {
                    builder.insert(i, "\u00a76");
                    i += 2;
                }
                case '*', '?' -> {
                    builder.insert(i, "\u00a7a");
                    i += 2;
                }
                case '!' -> {
                    builder.insert(i, "\u00a7c");
                    i += 2;
                }
                case '\\' -> {
                    builder.insert(i, "\u00a7e");
                    i = Math.min(i + 3, builder.length() - 1);
                }
                default -> {
                    continue;
                }
            }
            builder.insert(i + 1, "\u00a7r");
            i += 2;
        }
        return builder.toString();
    }

    static int classifyStatus(boolean hasResult, int reportCount, boolean hasError) {
        if (!hasResult) return STATUS_WAITING;
        if (reportCount == 0) return STATUS_SUCCESS;
        return hasError ? STATUS_ERROR : STATUS_WARN;
    }

    static String statusHeaderKey(int errors, int warnings) {
        if (errors > 0) {
            return warnings > 0 ? "cover.ore_dictionary_filter.status.err_warn" :
                    "cover.ore_dictionary_filter.status.err";
        }
        return warnings > 0 ? "cover.ore_dictionary_filter.status.warn" :
                "cover.ore_dictionary_filter.status.no_issues";
    }
}
