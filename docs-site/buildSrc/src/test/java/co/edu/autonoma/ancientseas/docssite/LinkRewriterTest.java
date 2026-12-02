package co.edu.autonoma.ancientseas.docssite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LinkRewriterTest {

    private static final String BASE = "https://site.test/docs/";
    private static final String BLOB = "https://repo.test/blob/main/";
    private static final String MAPPINGS = String.join(
            "\n",
            "README.md\twiki/inicio/ancient-seas/index.html\tAncient Seas",
            "docs/manual.md\twiki/guia/manual/index.html\tManual",
            "docs/guide.md\twiki/guia/guide/index.html\tGuide",
            "docs/img/shot.png\tassets/media/shot.png\t-",
            "docs/img/diagram.svg\tassets/media/diagram.svg\t-",
            "docs/uml/app.mmd\tEXCLUDED\tlinked to GitHub source",
            "");

    @TempDir
    Path directory;

    private LinkRewriter rewriter;

    @BeforeEach
    void createRewriter() throws IOException {
        Path tsv = directory.resolve("pages.tsv");
        Files.writeString(tsv, MAPPINGS, StandardCharsets.UTF_8);
        rewriter = new LinkRewriter(PageMappings.read(tsv), BASE, BLOB);
    }

    @Test
    void rewritesRepoRelativeLinkToSiblingDoc() {
        assertEquals("[g](" + BASE + "wiki/guia/guide)", rewriter.rewrite("[g](guide.md)", "docs", "page"));
    }

    @Test
    void rewritesParentRelativeLinkKeepingAnchor() {
        assertEquals(
                "[r](" + BASE + "wiki/inicio/ancient-seas#anchor)", rewriter.rewrite("[r](../README.md#anchor)", "docs", "page"));
    }

    @Test
    void rewritesSectionPageLinkWithFragment() {
        Map<String, String> sectionPages = Map.of("uml-app.md", "wiki/arquitectura/uml-app");
        assertEquals(
                "[u](" + BASE + "wiki/arquitectura/uml-app#classes)",
                rewriter.rewrite("[u](uml-app.md#classes)", "", "page", sectionPages));
    }

    @Test
    void keepsFragmentOnMappedPages() {
        assertEquals("[m](" + BASE + "wiki/guia/manual#install)", rewriter.rewrite("[m](manual.md#install)", "docs", "page"));
    }

    @Test
    void resolvesStaticAssetsToTheirOutputUnderBaseUrl() {
        assertEquals("![s](" + BASE + "assets/media/shot.png)", rewriter.rewrite("![s](img/shot.png)", "docs", "page"));
        assertEquals("![d](" + BASE + "assets/media/diagram.svg)", rewriter.rewrite("![d](img/diagram.svg)", "docs", "page"));
    }

    @Test
    void resolvesExcludedSourceToBlobUrl() {
        assertEquals("[m](" + BLOB + "docs/uml/app.mmd)", rewriter.rewrite("[m](uml/app.mmd)", "docs", "page"));
    }

    @Test
    void leavesFencedCodeAndInlineCodeUntouched() {
        String markdown = "```\n[x](missing.md)\n```\ntext `[x](missing.md)` text";
        assertEquals(markdown, rewriter.rewrite(markdown, "docs", "page"));
    }

    @Test
    void longerFenceIsNotClosedByShorterMarker() {
        String markdown = "````\n```\n[x](not-mapped.md)\n````";
        assertEquals(markdown, rewriter.rewrite(markdown, "docs", "page"));
    }

    @Test
    void fenceIsNotClosedByOtherCharacterOrTrailingText() {
        String markdown = "```\n~~~\n```js\n[x](not-mapped.md)\n```";
        assertEquals(markdown, rewriter.rewrite(markdown, "docs", "page"));
    }

    @Test
    void backtickInInfoStringDoesNotOpenAFence() {
        assertEquals("```java foo```\n[g](" + BASE + "wiki/guia/guide)",
                rewriter.rewrite("```java foo```\n[g](guide.md)", "docs", "page"));
    }

    @Test
    void tildeFenceInfoStringMayContainBackticks() {
        String markdown = "~~~ a`b\n[x](not-mapped.md)\n~~~";
        assertEquals(markdown, rewriter.rewrite(markdown, "docs", "page"));
    }

    @Test
    void linkAfterClosedFenceIsRewritten() {
        assertEquals("```\nx\n```\n[g](" + BASE + "wiki/guia/guide)", rewriter.rewrite("```\nx\n```\n[g](guide.md)", "docs", "page"));
    }

    @Test
    void doubleBacktickSpanIsUntouched() {
        String markdown = "a ``[x](not-mapped.md)`` b";
        assertEquals(markdown, rewriter.rewrite(markdown, "docs", "page"));
    }

    @Test
    void linkAfterClosedSpanIsRewritten() {
        assertEquals("`c` [g](" + BASE + "wiki/guia/guide)", rewriter.rewrite("`c` [g](guide.md)", "docs", "page"));
    }

    @Test
    void unmatchedBacktickRunDoesNotHideLaterCodeSpan() {
        assertEquals("a ```x ``[x](missing.md)`` [g](" + BASE + "wiki/guia/guide)",
                rewriter.rewrite("a ```x ``[x](missing.md)`` [g](guide.md)", "docs", "page"));
    }

    @Test
    void mismatchedBacktickRunsDoNotFormASpan() {
        assertThrows(StagingException.class, () -> rewriter.rewrite("`` a ` [x](not-mapped.md)", "docs", "page"));
    }

    @Test
    void rewritesReferenceDefinitionLine() {
        assertEquals("[ref]: " + BASE + "wiki/guia/guide", rewriter.rewrite("[ref]: guide.md", "docs", "page"));
    }

    @Test
    void leavesExternalLinkUntouched() {
        String markdown = "[e](http://example.org/a.md#x)";
        assertEquals(markdown, rewriter.rewrite(markdown, "docs", "page"));
    }

    @Test
    void rejectsUnmappedTargetNamingIt() {
        StagingException failure =
                assertThrows(StagingException.class, () -> rewriter.rewrite("[x](missing.md)", "docs", "page"));
        assertTrue(failure.getMessage().contains("missing.md"), failure.getMessage());
    }

    @Test
    void rejectsRootRelativeLink() {
        assertThrows(StagingException.class, () -> rewriter.rewrite("[x](/docs/guide.md)", "docs", "page"));
    }

    @Test
    void rejectsLinkLeavingTheRepository() {
        assertThrows(StagingException.class, () -> rewriter.rewrite("[x](../../outside.md)", "docs", "page"));
    }
}
