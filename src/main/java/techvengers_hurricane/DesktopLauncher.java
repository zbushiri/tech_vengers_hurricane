package techvengers_hurricane;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Launches the packaged desktop app with writable, user-specific data files. */
public final class DesktopLauncher {
    private DesktopLauncher() { }

    public static void main(String[] args) throws IOException {
        boolean demo = List.of(args).contains("--demo");
        Path home = Path.of(System.getProperty("user.home"), ".gamecock-relief");
        String configured = System.getProperty("hurricane.dataDir");
        for (String arg : args) {
            if (arg.startsWith("--data-dir=")) configured = arg.substring("--data-dir=".length());
        }
        if (demo && configured != null) {
            throw new IllegalArgumentException("Use either --demo or an existing data directory.");
        }
        Path data = (configured == null ? home.resolve(demo ? "demo/json" : "live/json") : Path.of(configured))
                .toAbsolutePath().normalize();
        if (configured != null && List.of("users.json", "shelters.json", "requests.json", "hurricanes.json")
                .stream().anyMatch(file -> !Files.isRegularFile(data.resolve(file)))) {
            throw new IOException("Choose an existing data directory containing the four application JSON files.");
        }
        Files.createDirectories(data);
        for (String file : List.of("users.json", "shelters.json", "requests.json", "hurricanes.json")) {
            Path target = data.resolve(file);
            if (Files.exists(target)) continue;
            try {
                if (demo) {
                    try (InputStream seed = DesktopLauncher.class.getResourceAsStream("/seed/" + file)) {
                        if (seed == null) throw new IOException("Missing packaged demo data: " + file);
                        Files.copy(seed, target);
                    }
                } else {
                    Files.writeString(target, "[]\n", java.nio.file.StandardOpenOption.CREATE_NEW);
                }
            } catch (java.nio.file.FileAlreadyExistsException concurrentLaunch) {
                // Another instance already initialized the file.
            }
        }
        System.setProperty("hurricane.dataDir", data.toString());
        if (System.getProperty("hurricane.tripSheetDir") == null) {
            System.setProperty("hurricane.tripSheetDir", data.resolveSibling("tripsheets").toString());
        }
        App.main(args);
    }
}
