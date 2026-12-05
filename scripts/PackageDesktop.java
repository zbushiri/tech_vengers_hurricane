import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.spi.ToolProvider;

/** Builds a native app image with the JavaFX dependencies resolved by Maven for this platform. */
class PackageDesktop {
    private static final String APP_NAME = "GamecockReliefNetwork";
    private static final String APP_JAR = "hurricanejavafx.jar";

    public static void main(String[] args) throws IOException {
        Path target = Path.of("target").toAbsolutePath();
        Path input = Files.createTempDirectory(target, "desktop-input.");
        try {
            runTool("jar", "--create", "--file", input.resolve(APP_JAR).toString(),
                    "-C", target.resolve("classes").toString(), ".");
            String classpath = System.getProperty("java.class.path");
            for (String entry : classpath.split(Pattern.quote(File.pathSeparator))) {
                Path dependency = Path.of(entry);
                if (Files.isRegularFile(dependency) && entry.endsWith(".jar")) {
                    Files.copy(dependency, input.resolve(dependency.getFileName()));
                }
            }

            Path output = Files.createTempDirectory(target, "desktop.");
            var options = new ArrayList<>(List.of(
                    "--type", "app-image", "--name", APP_NAME,
                    "--input", input.toString(), "--main-jar", APP_JAR,
                    "--main-class", "techvengers_hurricane.DesktopLauncher",
                    "--dest", output.toString(), "--java-options", "--enable-native-access=ALL-UNNAMED"));
            boolean mac = System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("mac");
            if (mac) options.addAll(List.of("--mac-package-identifier", "org.techvengers.gamecockrelief"));
            runTool("jpackage", options.toArray(String[]::new));
            Path image = output.resolve(mac ? APP_NAME + ".app" : APP_NAME);
            if (!Files.isDirectory(image)) throw new IOException("jpackage did not produce a desktop app image.");
            System.out.println("Desktop image saved in " + image);
        } finally {
            try (var files = Files.newDirectoryStream(input)) {
                for (Path file : files) Files.deleteIfExists(file);
            }
            Files.deleteIfExists(input);
        }
    }

    private static void runTool(String name, String... args) throws IOException {
        ToolProvider tool = ToolProvider.findFirst(name)
                .orElseThrow(() -> new IOException("Use a JDK that includes " + name + "."));
        if (tool.run(System.out, System.err, args) != 0) throw new IOException(name + " failed.");
    }
}
