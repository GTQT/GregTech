package gregtech.safety;

import gregtech.api.GTValues;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

class DedicatedServerLinkageTest {

    private static final Pattern SHARED_AREA = Pattern.compile("gregtech/(api|common|core|loaders|integration)/.*");

    @Test
    void sharedClassesDoNotLinkStrippedTypesInSignaturesOrStaticInitializers() throws Exception {
        Path root = Paths.get(GTValues.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        List<Path> classes;
        try (Stream<Path> files = Files.walk(root.resolve("gregtech"))) {
            classes = files.filter(f -> f.toString().endsWith(".class")).collect(Collectors.toList());
        }

        ServerLinkageIndex index = new ServerLinkageIndex();
        for (Path path : classes) {
            index.add(read(path));
        }
        for (Path path : classes) {
            ClassReader reader = read(path);
            if (SHARED_AREA.matcher(reader.getClassName()).matches()) {
                index.inspect(reader);
            }
        }

        Path report = Paths.get("build", "reports", "server-linkage", "client-references.txt");
        Files.createDirectories(report.getParent());
        Files.write(report, index.references, StandardCharsets.UTF_8);
        assertTrue(index.violations.isEmpty(), () -> String.join("\n", index.violations));
    }

    private static ClassReader read(Path path) throws IOException {
        return new ClassReader(Files.readAllBytes(path));
    }
}
