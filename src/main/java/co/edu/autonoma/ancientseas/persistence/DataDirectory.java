package co.edu.autonoma.ancientseas.persistence;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * The folder holding everything staff may edit or back up; resolved from a caller-given path so the installation is portable.
 */
public final class DataDirectory {

    private static final String DEFAULT_FOLDER = "data";
    private static final String DOWNLOADS_PROPERTY = "ancientseas.downloadsDir";

    private final Path root;

    /**
     * Uses the given folder as the data directory; nothing is created until {@link #seedIfMissing()} runs.
     *
     * @param root the data folder
     */
    public DataDirectory(Path root) {
        this.root = root;
    }

    /**
     * Returns the data folder to use when none is given: the {@code data} folder of the working directory when it
     * already exists and can be written, as in a project checkout or next to the delivered JAR; otherwise the
     * user's standard application-data folder. The working directory alone is not enough: installed packages live
     * in read-only folders, and a JAR opened from the macOS Finder runs with {@code /} as its working directory.
     *
     * @return the data folder
     */
    public static DataDirectory defaultLocation() {
        return new DataDirectory(defaultRoot(Path.of(DEFAULT_FOLDER), System.getProperty("os.name", ""),
                System.getenv(), System.getProperty("user.home")));
    }

    /**
     * Chooses the default data folder; see {@link #defaultLocation()}.
     *
     * @param workingData the {@code data} folder of the working directory
     * @param osName      the operating system's name, as in the {@code os.name} property
     * @param environment the environment variables
     * @param userHome    the user's home folder
     * @return the folder to use
     */
    static Path defaultRoot(Path workingData, String osName, Map<String, String> environment, String userHome) {
        if (Files.isDirectory(workingData) && Files.isWritable(workingData)) {
            return workingData;
        }
        Path home = Path.of(userHome);
        String os = osName.toLowerCase(Locale.ROOT);
        if (os.startsWith("windows")) {
            String appData = environment.get("APPDATA");
            Path base = appData != null && !appData.isBlank() ? Path.of(appData) : home.resolve("AppData").resolve("Roaming");
            return base.resolve("AncientSeas");
        }
        if (os.startsWith("mac")) {
            return home.resolve("Library").resolve("Application Support").resolve("AncientSeas");
        }
        String xdg = environment.get("XDG_DATA_HOME");
        Path base = xdg != null && !xdg.isBlank() && Path.of(xdg).isAbsolute() ? Path.of(xdg)
                : home.resolve(".local").resolve("share");
        return base.resolve("ancient-seas");
    }

    /** {@return the data folder itself} */
    public Path root() {
        return root;
    }

    /** {@return the species catalog CSV} */
    public Path speciesFile() {
        return root.resolve("species.csv");
    }

    /** {@return the game settings file} */
    public Path settingsFile() {
        return root.resolve("settings.properties");
    }

    /** {@return the administration PIN file} */
    public Path adminFile() {
        return root.resolve("admin.properties");
    }

    /** {@return the score history CSV} */
    public Path scoresFile() {
        return root.resolve("scores.csv");
    }

    /** {@return the application log} */
    public Path logFile() {
        return root.resolve("ancient-seas.log");
    }

    /** {@return the folder of saved games} */
    public Path savesDirectory() {
        return root.resolve("saves");
    }

    /** {@return the folder of exported XML files} */
    public Path exportsDirectory() {
        return root.resolve("exports");
    }

    /**
     * Returns the folder whose files are handed to the user as downloads, named by the system property
     * {@code ancientseas.downloadsDir}. Only the browser edition sets it; the desktop edition has none.
     *
     * @return the downloads folder, or empty when there is none
     */
    public Optional<Path> downloadsDirectory() {
        String folder = System.getProperty(DOWNLOADS_PROPERTY);
        return folder == null || folder.isBlank() ? Optional.empty() : Optional.of(Path.of(folder));
    }

    /**
     * Creates the folders and copies the bundled samples that are missing, never overwriting staff edits.
     *
     * @return the files that were created by this call
     * @throws IOException if a folder or file cannot be created
     */
    public List<Path> seedIfMissing() throws IOException {
        Files.createDirectories(savesDirectory());
        Files.createDirectories(exportsDirectory());
        List<Path> seeded = new ArrayList<>();
        seed("/data/species.csv", speciesFile(), seeded);
        seed("/data/settings.properties", settingsFile(), seeded);
        return seeded;
    }

    private static void seed(String resource, Path target, List<Path> seeded) throws IOException {
        if (Files.exists(target)) {
            return;
        }
        try (InputStream in = DataDirectory.class.getResourceAsStream(resource)) {
            if (in != null) {
                AtomicFile.write(target, in.readAllBytes());
                seeded.add(target);
            }
        }
    }
}
