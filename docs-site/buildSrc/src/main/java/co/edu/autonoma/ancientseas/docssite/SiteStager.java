package co.edu.autonoma.ancientseas.docssite;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

final class SiteStager {

    private static final String ORCHID_ROOT = "src/orchid";
    private static final String README = "README.md";
    private static final String DOCS_DIRECTORY = "docs";
    private static final String SUMMARY_FILE = "summary.md";
    private static final String ASSET_ROOT = "assets/media/";
    private static final String CONTENTS_FILE = "contents.md";
    private static final Pattern WIKI_CONTENTS = Pattern.compile("(wiki/[^/]+)/contents\\.md");
    private static final Pattern WIKI_PAGE = Pattern.compile("wiki/([a-z0-9-]+)/[^/]+\\.md");
    private static final Pattern END_VERBATIM = Pattern.compile("\\{%-?\\s*endverbatim");
    private static final Pattern SUMMARY_ENTRY = Pattern.compile("\\[([^\\]]+)\\]\\(([^)\\s]+)\\)");

    private final Path repoRoot;
    private final Path orchidSource;
    private final PageMappings mappings;
    private final LinkRewriter linkRewriter;

    SiteStager(Path repoRoot, Path orchidSource, Path pagesTsv, String baseUrl, String repoBlobUrl) throws IOException {
        this.repoRoot = repoRoot;
        this.orchidSource = orchidSource;
        this.mappings = PageMappings.read(pagesTsv);
        this.linkRewriter = new LinkRewriter(mappings, baseUrl, repoBlobUrl);
    }

    void stage(Path output) throws IOException {
        requireMappingCoverage();
        copyHandWrittenFiles(output);
        for (PageMapping mapping : mappings.all()) {
            if (mapping.isPage()) {
                stagePage(mapping, output);
            } else if (mapping.isAsset()) {
                stageAsset(mapping, output);
            }
        }
        requireConsistentSummaries(output);
    }

    private void requireMappingCoverage() throws IOException {
        Set<String> unmapped = new HashSet<>();
        try (Stream<Path> files = Files.walk(repoRoot.resolve(DOCS_DIRECTORY))) {
            files.filter(Files::isRegularFile)
                    .map(file -> repoRoot.relativize(file).toString().replace('\\', '/'))
                    .filter(source -> mappings.find(source) == null)
                    .forEach(unmapped::add);
        }
        if (!unmapped.isEmpty()) {
            throw new StagingException("Files under docs/ that are neither mapped nor EXCLUDED in pages.tsv: "
                    + unmapped.stream().sorted().toList());
        }
        if (mappings.find(README) == null) {
            throw new StagingException(README + " is not listed in pages.tsv");
        }
        for (PageMapping mapping : mappings.all()) {
            if (!Files.isRegularFile(repoRoot.resolve(mapping.source()))) {
                throw new StagingException("pages.tsv lists a source that does not exist: " + mapping.source());
            }
        }
    }

    private void copyHandWrittenFiles(Path output) throws IOException {
        try (Stream<Path> files = Files.walk(orchidSource)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                String relative = orchidSource.relativize(file).toString().replace('\\', '/');
                Matcher contents = WIKI_CONTENTS.matcher(relative);
                boolean isContents = contents.matches();
                Path target = output.resolve(isContents ? contents.group(1) + "/" + SUMMARY_FILE : relative);
                Files.createDirectories(target.getParent());
                if (relative.endsWith(".md") && !isContents) {
                    String origin = ORCHID_ROOT + "/" + relative;
                    String markdown = Files.readString(file, StandardCharsets.UTF_8);
                    write(target, linkRewriter.rewrite(markdown, "", origin, sectionPages(file, relative)));
                } else {
                    Files.copy(file, target);
                }
            }
        }
    }

    private Map<String, String> sectionPages(Path file, String relative) throws IOException {
        Matcher location = WIKI_PAGE.matcher(relative);
        if (!location.matches()) {
            return Map.of();
        }
        String section = location.group(1);
        Map<String, String> pages = new HashMap<>();
        try (Stream<Path> siblings = Files.list(file.getParent())) {
            siblings.map(sibling -> sibling.getFileName().toString())
                    .filter(name -> name.endsWith(".md") && !name.equals(CONTENTS_FILE))
                    .forEach(name -> pages.put(name, "wiki/" + section + "/" + name.substring(0, name.length() - ".md".length())));
        }
        for (PageMapping mapping : mappings.all()) {
            if (mapping.isPage()) {
                Matcher page = mapping.pageOutput();
                if (page.group(1).equals(section)) {
                    pages.put(page.group(2) + ".md", mapping.pageUrlPath());
                }
            }
        }
        return pages;
    }

    private void stagePage(PageMapping mapping, Path output) throws IOException {
        Matcher location = mapping.pageOutput();
        Path target = output.resolve("wiki/" + location.group(1) + "/" + location.group(2) + ".md");
        requireFreshTarget(target, mapping);
        String body = Files.readString(repoRoot.resolve(mapping.source()), StandardCharsets.UTF_8);
        if (END_VERBATIM.matcher(body).find()) {
            throw new StagingException(mapping.source() + " contains a Pebble endverbatim tag");
        }
        String directory = parentOf(mapping.source());
        String rewritten = linkRewriter.rewrite(body, directory, mapping.source());
        // Orchid runs Pebble over every page, so the verbatim fence keeps the repository text literal.
        write(target, "---\ntitle: " + yamlQuote(mapping.title()) + "\n---\n{% verbatim %}\n" + rewritten + "\n{% endverbatim %}\n");
    }

    private void stageAsset(PageMapping mapping, Path output) throws IOException {
        Path target = output.resolve(mapping.output()).normalize();
        if (!target.startsWith(output.resolve(ASSET_ROOT).normalize())) {
            throw new StagingException("Asset output of '" + mapping.source() + "' must be under " + ASSET_ROOT + ": " + mapping.output());
        }
        requireFreshTarget(target, mapping);
        Files.createDirectories(target.getParent());
        Files.copy(repoRoot.resolve(mapping.source()), target);
    }

    private static void requireFreshTarget(Path target, PageMapping mapping) throws IOException {
        if (Files.exists(target)) {
            throw new StagingException("Output of '" + mapping.source() + "' collides with a hand-written file: " + target);
        }
        Files.createDirectories(target.getParent());
    }

    private void requireConsistentSummaries(Path output) throws IOException {
        Path wiki = output.resolve("wiki");
        if (!Files.isDirectory(wiki)) {
            throw new StagingException("No wiki sections were staged");
        }
        try (Stream<Path> sections = Files.list(wiki)) {
            for (Path section : sections.filter(Files::isDirectory).toList()) {
                requireConsistentSummary(output, section);
            }
        }
    }

    private void requireConsistentSummary(Path output, Path section) throws IOException {
        Path summary = section.resolve(SUMMARY_FILE);
        if (!Files.isRegularFile(summary)) {
            throw new StagingException("Wiki section without " + SUMMARY_FILE + ": " + output.relativize(section));
        }
        Set<String> listed = new HashSet<>();
        Matcher entry = SUMMARY_ENTRY.matcher(Files.readString(summary, StandardCharsets.UTF_8));
        while (entry.find()) {
            String file = entry.group(2);
            if (!Files.isRegularFile(section.resolve(file))) {
                throw new StagingException(output.relativize(summary) + " links to a missing page: " + file);
            }
            listed.add(file);
            requireMatchingTitle(output, section.resolve(file), entry.group(1));
        }
        try (Stream<Path> pages = Files.list(section)) {
            List<String> orphans = pages.map(page -> page.getFileName().toString())
                    .filter(name -> name.endsWith(".md") && !name.equals(SUMMARY_FILE) && !listed.contains(name))
                    .sorted()
                    .toList();
            if (!orphans.isEmpty()) {
                throw new StagingException(output.relativize(summary) + " does not list: " + orphans);
            }
        }
    }

    private void requireMatchingTitle(Path output, Path page, String summaryTitle) {
        String relative = output.relativize(page).toString().replace('\\', '/');
        String expectedOutput = relative.substring(0, relative.length() - ".md".length()) + "/index.html";
        mappings.all().stream()
                .filter(mapping -> mapping.isPage() && mapping.output().equals(expectedOutput))
                .filter(mapping -> !mapping.title().equals(summaryTitle))
                .findFirst()
                .ifPresent(mapping -> {
                    throw new StagingException("Title of " + mapping.source() + " is '" + mapping.title()
                            + "' in pages.tsv but '" + summaryTitle + "' in its summary.md");
                });
    }

    private static String parentOf(String source) {
        Path parent = Path.of(source).getParent();
        return parent == null ? "" : parent.toString().replace('\\', '/');
    }

    private static String yamlQuote(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static void write(Path target, String content) {
        try {
            Files.writeString(target, content, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
