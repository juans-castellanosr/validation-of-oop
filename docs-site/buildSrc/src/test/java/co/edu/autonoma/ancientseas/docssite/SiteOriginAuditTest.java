package co.edu.autonoma.ancientseas.docssite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SiteOriginAuditTest {

    private static final String THEME = "Copper";
    private static final String PINNED = "lunr/lunr.js";
    private static final String PINNED_CONTENT = "lunr";

    @TempDir
    Path directory;

    private Path site;
    private Path staged;
    private Path jar;

    @BeforeEach
    void createValidSite() throws IOException {
        site = directory.resolve("site");
        staged = directory.resolve("staged");
        jar = directory.resolve("orchid.jar");
        write(staged.resolve("homepage.md"), "home");
        write(site.resolve("index.html"), "<html></html>");
        write(site.resolve(PINNED), PINNED_CONTENT);
        writeJar("assets/css/bulma.scss", "a{}");
    }

    @Test
    void passesOnAMinimalValidSite() throws IOException {
        assertEquals(List.of(), audit());
    }

    @Test
    void failsWhenAPinnedFileIsMissing() throws IOException {
        Files.delete(site.resolve(PINNED));
        assertTrue(audit().contains("external asset missing: " + PINNED), audit().toString());
    }

    @Test
    void failsWhenAPinnedFileIsEmpty() throws IOException {
        write(site.resolve(PINNED), "");
        assertTrue(audit().contains("empty file: " + PINNED), audit().toString());
    }

    @Test
    void failsWhenAPinnedFileChangesByOneByte() throws IOException {
        write(site.resolve(PINNED), "lunS");
        assertTrue(audit().contains("external asset checksum mismatch: " + PINNED), audit().toString());
    }

    @Test
    void failsForAnUnknownExtraFile() throws IOException {
        write(site.resolve("Copper/releases/extra.js"), "alert(1)");
        assertEquals(List.of("unknown origin (unpinned download?): Copper/releases/extra.js"), audit());
    }

    @Test
    void acceptsPagesRenderedFromStagedWikiSources() throws IOException {
        write(staged.resolve("wiki/guia/summary.md"), "* [M](manual.md)");
        write(staged.resolve("wiki/guia/manual.md"), "m");
        write(site.resolve("wiki/guia/index.html"), "<html></html>");
        write(site.resolve("wiki/guia/manual/index.html"), "<html></html>");
        assertEquals(List.of(), audit());
    }

    @Test
    void failsForAnHtmlFileWithoutAStagedSource() throws IOException {
        write(site.resolve("cdn.example.com/widget/embed.html"), "<html></html>");
        assertEquals(List.of("unknown origin (unpinned download?): cdn.example.com/widget/embed.html"), audit());
    }

    @Test
    void failsForAGeneratedFileNameOutsideTheSiteRoot() throws IOException {
        write(site.resolve("cdn.example.com/sitemap.xml"), "<urlset/>");
        assertEquals(List.of("unknown origin (unpinned download?): cdn.example.com/sitemap.xml"), audit());
    }

    @Test
    void ignoresJarEntriesThatOrchidDoesNotPublish() throws IOException {
        writeJar("META-INF/resources/lib.js", "x");
        write(site.resolve("META-INF/resources/lib.js"), "x");
        assertEquals(List.of("unknown origin (unpinned download?): META-INF/resources/lib.js"), audit());
    }

    @Test
    void acceptsAJarScssResourcePublishedAsCssUnderTheThemeDirectory() throws IOException {
        write(site.resolve("Copper/assets/css/bulma.css"), "a{}");
        assertEquals(List.of(), audit());
    }

    @Test
    void acceptsAStagedAsset() throws IOException {
        write(staged.resolve("assets/media/shot.png"), "png");
        write(site.resolve("assets/media/shot.png"), "png");
        assertEquals(List.of(), audit());
    }

    @Test
    void rejectsAMalformedPinLine() {
        assertThrows(StagingException.class, () -> SiteOriginAudit.parsePins(List.of("not a checksum")));
    }

    private List<String> audit() throws IOException {
        Map<String, String> pins = SiteOriginAudit.parsePins(List.of(sha256(PINNED_CONTENT) + "  " + PINNED));
        return SiteOriginAudit.audit(site, staged, List.of(jar), THEME, pins);
    }

    private void writeJar(String resource, String content) throws IOException {
        try (OutputStream file = Files.newOutputStream(jar);
                JarOutputStream archive = new JarOutputStream(file)) {
            archive.putNextEntry(new JarEntry(resource));
            archive.write(content.getBytes(StandardCharsets.UTF_8));
            archive.closeEntry();
        }
    }

    private static void write(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    private static String sha256(String content) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
