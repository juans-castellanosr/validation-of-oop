package co.edu.autonoma.ancientseas.docssite;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

final class SiteOriginAudit {

    private static final Pattern CHECKSUM_LINE = Pattern.compile("([0-9a-f]{64}) [ *](\\S.*)");
    private static final Pattern GENERATED = Pattern.compile("meta/[^/]+\\.json|sitemap[^/]*\\.xml|robots\\.txt");
    private static final Set<String> BUILT_IN_PAGES = Set.of("404.html", "wiki/index.html");
    private static final Pattern WIKI_SOURCE = Pattern.compile("(wiki/[^/]+)/([^/]+)\\.md");
    private static final String SUMMARY = "summary";
    private static final String HOMEPAGE_SOURCE = "homepage.md";
    private static final String PUBLISHED_RESOURCE_ROOT = "assets/";
    private static final String FAVICON = "favicon.ico";

    private SiteOriginAudit() {}

    static Map<String, String> parsePins(List<String> lines) {
        Map<String, String> pins = new LinkedHashMap<>();
        for (String line : lines) {
            if (line.isBlank()) {
                continue;
            }
            Matcher entry = CHECKSUM_LINE.matcher(line);
            if (!entry.matches()) {
                throw new StagingException("malformed checksum line: " + line);
            }
            pins.put(entry.group(2), entry.group(1));
        }
        return pins;
    }

    static List<String> audit(Path site, Path stagedSource, List<Path> jars, String theme, Map<String, String> pins)
            throws IOException {
        Set<String> staged = relativeFiles(stagedSource);
        Set<String> pages = expectedPages(staged);
        Set<String> resources = jarResources(jars);
        String themePrefix = theme + "/";
        List<String> problems = new ArrayList<>();
        for (String path : relativeFiles(site)) {
            if (Files.size(site.resolve(path)) == 0) {
                problems.add("empty file: " + path);
            }
            if (!hasKnownOrigin(path, themePrefix, pages, staged, resources, pins.keySet())) {
                problems.add("unknown origin (unpinned download?): " + path);
            }
        }
        for (Map.Entry<String, String> pin : pins.entrySet()) {
            Path asset = site.resolve(pin.getKey()).normalize();
            if (!asset.startsWith(site) || !Files.isRegularFile(asset)) {
                problems.add("external asset missing: " + pin.getKey());
            } else if (Files.size(asset) == 0) {
                problems.add("external asset empty: " + pin.getKey());
            } else if (!sha256(asset).equals(pin.getValue())) {
                problems.add("external asset checksum mismatch: " + pin.getKey());
            }
        }
        return problems;
    }

    private static boolean hasKnownOrigin(String path, String themePrefix, Set<String> pages, Set<String> staged,
            Set<String> resources, Set<String> pinned) {
        if (pages.contains(path) || GENERATED.matcher(path).matches() || pinned.contains(path)) {
            return true;
        }
        String themeless = path.startsWith(themePrefix) ? path.substring(themePrefix.length()) : path;
        return staged.contains(path) || staged.contains(themeless) || resources.contains(path) || resources.contains(themeless);
    }

    private static Set<String> expectedPages(Set<String> staged) {
        Set<String> pages = new TreeSet<>(BUILT_IN_PAGES);
        if (staged.contains(HOMEPAGE_SOURCE)) {
            pages.add("index.html");
        }
        for (String source : staged) {
            Matcher wiki = WIKI_SOURCE.matcher(source);
            if (wiki.matches()) {
                pages.add(wiki.group(1) + (SUMMARY.equals(wiki.group(2)) ? "" : "/" + wiki.group(2)) + "/index.html");
            }
        }
        return pages;
    }

    private static Set<String> relativeFiles(Path root) throws IOException {
        try (Stream<Path> walk = Files.walk(root)) {
            return walk.filter(Files::isRegularFile)
                    .map(file -> root.relativize(file).toString().replace('\\', '/'))
                    .collect(Collectors.toCollection(TreeSet::new));
        }
    }

    private static Set<String> jarResources(List<Path> jars) throws IOException {
        Set<String> resources = new TreeSet<>();
        for (Path jar : jars) {
            try (ZipFile archive = new ZipFile(jar.toFile())) {
                archive.stream()
                        .filter(entry -> !entry.isDirectory())
                        .map(ZipEntry::getName)
                        .filter(name -> name.startsWith(PUBLISHED_RESOURCE_ROOT) || name.equals(FAVICON))
                        .forEach(name -> {
                    resources.add(name);
                    if (name.endsWith(".scss")) {
                        resources.add(name.substring(0, name.length() - ".scss".length()) + ".css");
                    }
                });
            }
        }
        return resources;
    }

    private static String sha256(Path file) throws IOException {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Every JVM must provide SHA-256", exception);
        }
    }
}
