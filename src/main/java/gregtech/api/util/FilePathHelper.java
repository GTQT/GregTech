package gregtech.api.util;

import java.io.File;
import java.util.Locale;

/**
 * Pure file path manipulation helpers extracted from {@link FileUtility}.
 */
public final class FilePathHelper {

    private FilePathHelper() {}

    public static String nativeSepToSlash(String path) {
        return nativeSepToSlash(path, File.separatorChar);
    }

    public static String nativeSepToSlash(String path, char nativeSep) {
        return path.replace(nativeSep, '/');
    }

    public static String slashToNativeSep(String path) {
        return slashToNativeSep(path, File.separatorChar);
    }

    public static String slashToNativeSep(String path, char nativeSep) {
        return path.replace('/', nativeSep);
    }

    public static String trimFileName(String name) {
        return trimFileName(name, File.separatorChar);
    }

    public static String trimFileName(String name, char nativeSep) {
        if (name == null || name.isEmpty()) {
            return "";
        }
        String normalized = slashToNativeSep(name, nativeSep);
        int lastSep = normalized.lastIndexOf(nativeSep);
        String fileName = lastSep >= 0 ? normalized.substring(lastSep + 1) : normalized;
        int firstDot = fileName.indexOf('.');
        String baseName = firstDot >= 0 ? fileName.substring(0, firstDot) : fileName;
        if (baseName.isEmpty()) {
            return "";
        }
        baseName = baseName.replace('_', ' ');
        return baseName.substring(0, 1).toUpperCase(Locale.ROOT) + baseName.substring(1);
    }
}
