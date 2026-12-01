package co.edu.autonoma.ancientseas.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DataDirectoryTest {

    @TempDir
    Path dir;

    @Test
    void pathsAreResolvedInsideTheGivenRootAndTheDefaultIsRelative() {
        DataDirectory data = new DataDirectory(dir.resolve("data"));

        assertEquals(dir.resolve("data/species.csv"), data.speciesFile());
        assertEquals(dir.resolve("data/saves"), data.savesDirectory());
    }

    @Test
    void anExistingWritableDataFolderInTheWorkingDirectoryIsKept() throws Exception {
        Path working = Files.createDirectories(dir.resolve("data"));

        assertEquals(working, DataDirectory.defaultRoot(working, "Windows 11", Map.of("APPDATA", "C:/x"), "/home/a"));
        assertEquals(working, DataDirectory.defaultRoot(working, "Mac OS X", Map.of(), "/Users/a"));
    }

    @Test
    void withoutOneTheUsersStandardFolderIsUsedOnEachSystem() {
        Path missing = dir.resolve("no-data-here");

        assertEquals(Path.of("C:/Users/a/AppData/Roaming", "AncientSeas"),
                DataDirectory.defaultRoot(missing, "Windows 11", Map.of("APPDATA", "C:/Users/a/AppData/Roaming"), "C:/Users/a"));
        assertEquals(Path.of("C:/Users/a", "AppData", "Roaming", "AncientSeas"),
                DataDirectory.defaultRoot(missing, "Windows 10", Map.of(), "C:/Users/a"));
        assertEquals(Path.of("/Users/a", "Library", "Application Support", "AncientSeas"),
                DataDirectory.defaultRoot(missing, "Mac OS X", Map.of(), "/Users/a"));
        assertEquals(Path.of("/home/a/.local/share", "ancient-seas"),
                DataDirectory.defaultRoot(missing, "Linux", Map.of(), "/home/a"));
        assertEquals(Path.of("/xdg", "ancient-seas"),
                DataDirectory.defaultRoot(missing, "Linux", Map.of("XDG_DATA_HOME", "/xdg"), "/home/a"));
        assertEquals(Path.of("/home/a/.local/share", "ancient-seas"),
                DataDirectory.defaultRoot(missing, "Linux", Map.of("XDG_DATA_HOME", "relative"), "/home/a"));
    }

    @Test
    void seedingCreatesFoldersAndOnlyBundledMissingFiles() throws Exception {
        DataDirectory data = new DataDirectory(dir.resolve("data"));

        List<Path> seeded = data.seedIfMissing();

        assertTrue(Files.isDirectory(data.savesDirectory()));
        assertTrue(Files.isDirectory(data.exportsDirectory()));
        seeded.forEach(p -> assertTrue(Files.isRegularFile(p), p.toString()));
        assertEquals(seeded.contains(data.speciesFile()),
                DataDirectoryTest.class.getResource("/data/species.csv") != null);
    }

    @Test
    void seedingNeverOverwritesStaffEdits() throws Exception {
        DataDirectory data = new DataDirectory(dir.resolve("data"));
        Files.createDirectories(data.root());
        Files.writeString(data.speciesFile(), "edited by staff");

        List<Path> seeded = data.seedIfMissing();

        assertEquals("edited by staff", Files.readString(data.speciesFile()));
        assertFalse(seeded.contains(data.speciesFile()));
        assertTrue(data.seedIfMissing().isEmpty());
    }

    @Test
    void aNewDataFolderStartsWithoutAnySavedGame() throws Exception {
        DataDirectory data = new DataDirectory(dir.resolve("fresh"));

        data.seedIfMissing();

        try (Stream<Path> saves = Files.list(data.savesDirectory())) {
            assertEquals(0, saves.count(), "the sample game is not offered as the player's own progress");
        }
    }
}
