package co.edu.autonoma.ancientseas.docssite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SiteStagerTest {

    private static final String BASE = "https://site.test/docs/";
    private static final String BLOB = "https://repo.test/blob/main/";
    private static final String MAPPINGS = String.join(
            "\n",
            "README.md\twiki/inicio/ancient-seas/index.html\tAncient Seas",
            "docs/manual.md\twiki/guia/manual/index.html\tManual",
            "");

    @TempDir
    Path directory;

    private Path repo;
    private Path orchid;
    private Path tsv;
    private Path output;

    @BeforeEach
    void createValidTree() throws IOException {
        repo = directory.resolve("repo");
        orchid = directory.resolve("orchid");
        tsv = directory.resolve("pages.tsv");
        output = directory.resolve("staged");
        write(repo.resolve("README.md"), "# Readme\n");
        write(repo.resolve("docs/manual.md"), "# Manual\n");
        write(orchid.resolve("wiki/inicio/contents.md"), "- [Ancient Seas](ancient-seas.md)\n");
        write(orchid.resolve("wiki/guia/contents.md"), "- [Manual](manual.md)\n");
        write(tsv, MAPPINGS);
    }

    @Test
    void stagesAValidTree() throws IOException {
        stage();
        assertTrue(Files.isRegularFile(output.resolve("wiki/inicio/ancient-seas.md")));
    }

    @Test
    void failsOnUnmappedDocsFile() throws IOException {
        write(repo.resolve("docs/extra.md"), "# Extra\n");
        StagingException failure = assertThrows(StagingException.class, this::stage);
        assertTrue(failure.getMessage().contains("docs/extra.md"), failure.getMessage());
    }

    @Test
    void stagesContentsAsSummary() throws IOException {
        stage();
        assertEquals("- [Manual](manual.md)\n", Files.readString(output.resolve("wiki/guia/summary.md")));
        assertFalse(Files.exists(output.resolve("wiki/guia/contents.md")));
    }

    @Test
    void stagesMappedPageWithTitleAndVerbatimFence() throws IOException {
        stage();
        assertEquals(
                "---\ntitle: \"Manual\"\n---\n{% verbatim %}\n# Manual\n\n{% endverbatim %}\n",
                Files.readString(output.resolve("wiki/guia/manual.md")));
    }

    @Test
    void failsWhenSummaryTitleDiffersFromPagesTsv() throws IOException {
        write(orchid.resolve("wiki/guia/contents.md"), "- [Guia](manual.md)\n");
        StagingException failure = assertThrows(StagingException.class, this::stage);
        assertTrue(failure.getMessage().contains("docs/manual.md"), failure.getMessage());
    }

    @Test
    void failsWhenSummaryPointsToMissingPage() throws IOException {
        write(orchid.resolve("wiki/guia/contents.md"), "- [Manual](manual.md)\n- [Ghost](ghost.md)\n");
        StagingException failure = assertThrows(StagingException.class, this::stage);
        assertTrue(failure.getMessage().contains("ghost.md"), failure.getMessage());
    }

    @Test
    void failsOnOrphanPageMissingFromSummary() throws IOException {
        write(repo.resolve("docs/other.md"), "# Other\n");
        write(tsv, MAPPINGS + "docs/other.md\twiki/guia/other/index.html\tOther\n");
        StagingException failure = assertThrows(StagingException.class, this::stage);
        assertTrue(failure.getMessage().contains("other.md"), failure.getMessage());
    }

    @Test
    void rejectsAssetOutputEscapingTheMediaRoot() throws IOException {
        write(repo.resolve("docs/escaped.svg"), "<svg/>");
        write(tsv, MAPPINGS + "docs/escaped.svg\tassets/media/../../escaped.svg\t-\n");
        StagingException failure = assertThrows(StagingException.class, this::stage);
        assertTrue(failure.getMessage().contains("escaped.svg"), failure.getMessage());
        assertFalse(Files.exists(directory.resolve("escaped.svg")));
    }

    @Test
    void stagesAssetUnderTheMediaRoot() throws IOException {
        write(repo.resolve("docs/a.svg"), "<svg/>");
        write(tsv, MAPPINGS + "docs/a.svg\tassets/media/a.svg\t-\n");
        stage();
        assertTrue(Files.isRegularFile(output.resolve("assets/media/a.svg")));
    }

    private void stage() throws IOException {
        new SiteStager(repo, orchid, tsv, BASE, BLOB).stage(output);
    }

    private static void write(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }
}
