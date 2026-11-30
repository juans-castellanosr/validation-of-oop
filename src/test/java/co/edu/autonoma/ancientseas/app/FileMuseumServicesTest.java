package co.edu.autonoma.ancientseas.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import co.edu.autonoma.ancientseas.TestSpecies;
import co.edu.autonoma.ancientseas.admin.AdminAccess;
import co.edu.autonoma.ancientseas.catalog.SpeciesCatalog;
import co.edu.autonoma.ancientseas.persistence.DataDirectory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FileMuseumServicesTest {

    @TempDir
    Path dir;

    private FileMuseumServices open() throws Exception {
        DataDirectory data = new DataDirectory(dir);
        data.seedIfMissing();
        return new FileMuseumServices(data);
    }

    @Test
    void anEditedCopyReachesTheGameOnlyWhenSaved() throws Exception {
        FileMuseumServices services = open();
        SpeciesCatalog draft = new SpeciesCatalog(services.catalog());
        draft.add(TestSpecies.valid("nueva-especie").build());

        assertFalse(services.catalog().find("nueva-especie").isPresent(), "unsaved changes must not be live");

        services.saveCatalog(draft);

        assertTrue(services.catalog().find("nueva-especie").isPresent());
        assertTrue(open().catalog().find("nueva-especie").isPresent(), "the change must survive a restart");
    }

    @Test
    void savingAfterSkippedRowsKeepsABackupWithTheOriginalRows() throws Exception {
        open();
        Path csv = dir.resolve("species.csv");
        String badRow = "roto,Brokenus,Roto,Cretácico,70,60,-3,CARNIVORE,MIDWATER,false,HUNTER,SHARK,dato,fuente";
        Files.writeString(csv, Files.readString(csv, StandardCharsets.UTF_8).stripTrailing() + "\n" + badRow + "\n",
                StandardCharsets.UTF_8);
        FileMuseumServices services = open();
        assertFalse(services.catalogProblems().isEmpty(), "the bad row must be reported");

        services.saveCatalog(new SpeciesCatalog(services.catalog()));

        List<Path> backups;
        try (Stream<Path> files = Files.list(dir)) {
            backups = files.filter(p -> p.getFileName().toString().endsWith(".csv.bak")).toList();
        }
        assertEquals(1, backups.size());
        assertTrue(Files.readString(backups.get(0), StandardCharsets.UTF_8).contains(badRow));
        assertFalse(Files.readString(csv, StandardCharsets.UTF_8).contains(badRow));
        assertTrue(services.catalogProblems().isEmpty(), "the warnings described the old file");
    }

    @Test
    void savingACleanCatalogMakesNoBackup() throws Exception {
        FileMuseumServices services = open();

        services.saveCatalog(new SpeciesCatalog(services.catalog()));

        try (Stream<Path> files = Files.list(dir)) {
            assertEquals(0, files.filter(p -> p.getFileName().toString().endsWith(".bak")).count());
        }
    }

    @Test
    void exportsStayInTheDataFolderWhenNoDownloadsFolderIsConfigured() throws Exception {
        Path exported = open().exportScores();

        assertEquals(dir.resolve("exports").resolve(exported.getFileName()), exported);
        assertTrue(Files.exists(exported));
    }

    @Test
    void aConfiguredDownloadsFolderReceivesOnlyTheFinishedExport() throws Exception {
        Path downloads = dir.resolve("descargas");
        System.setProperty("ancientseas.downloadsDir", downloads.toString());
        try {
            Path exported = open().exportScores();

            assertEquals(downloads.resolve(exported.getFileName()), exported);
            assertTrue(Files.exists(dir.resolve("exports").resolve(exported.getFileName())));
            try (Stream<Path> files = Files.list(downloads)) {
                assertEquals(List.of(exported), files.toList(), "no temporary file may reach the downloads");
            }
        } finally {
            System.clearProperty("ancientseas.downloadsDir");
        }
    }

    @Test
    void aPinChangedWithTheWebCostKeepsThatCostAndReplacesTheDefault() throws Exception {
        System.setProperty("ancientseas.pinIterations", "1000");
        try {
            open().changeAdminPin("5678".toCharArray());
            Path stored = dir.resolve("admin.properties");
            String before = Files.readString(stored);
            assertTrue(before.contains("$1000$"));

            FileMuseumServices restarted = open();

            assertTrue(restarted.verifyAdminPin("5678".toCharArray()));
            assertFalse(restarted.verifyAdminPin(AdminAccess.DEFAULT_PIN.toCharArray()));
            assertEquals(before, Files.readString(stored), "a hash at the current cost must not be rewritten");
        } finally {
            System.clearProperty("ancientseas.pinIterations");
        }
    }

    @Test
    void aLegacyPinHashIsUpgradedAfterASuccessfulLogin() throws Exception {
        System.setProperty("ancientseas.pinIterations", "120000");
        try {
            open().changeAdminPin("2468".toCharArray());
        } finally {
            System.clearProperty("ancientseas.pinIterations");
        }
        assertTrue(Files.readString(dir.resolve("admin.properties")).contains("$120000$"));

        assertTrue(open().verifyAdminPin("2468".toCharArray()));

        assertTrue(Files.readString(dir.resolve("admin.properties")).contains("$600000$"));
        assertTrue(open().verifyAdminPin("2468".toCharArray()), "the upgraded PIN must still work after a restart");
    }
}
