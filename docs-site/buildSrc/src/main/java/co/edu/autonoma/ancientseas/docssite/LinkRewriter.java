package co.edu.autonoma.ancientseas.docssite;

import java.nio.file.Path;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class LinkRewriter {

    private static final Pattern INLINE_LINK = Pattern.compile("\\]\\(([^)\\s]+)(\\s+\"[^\"]*\")?\\)");
    private static final Pattern DEFINITION = Pattern.compile("^(\\s{0,3}\\[[^\\]]+\\]:\\s*)(\\S+)(.*)$");
    private static final Pattern FENCE_OPENER = Pattern.compile("`{3,}|~{3,}");
    private static final Pattern BACKTICK_RUN = Pattern.compile("`+");
    private static final Pattern SCHEME = Pattern.compile("^[a-zA-Z][a-zA-Z0-9+.-]*:.*");

    private final PageMappings mappings;
    private final String baseUrl;
    private final String repoBlobUrl;

    LinkRewriter(PageMappings mappings, String baseUrl, String repoBlobUrl) {
        this.mappings = mappings;
        this.baseUrl = baseUrl;
        this.repoBlobUrl = repoBlobUrl;
    }

    String rewrite(String markdown, String sourceDir, String origin) {
        return rewrite(markdown, sourceDir, origin, Map.of());
    }

    String rewrite(String markdown, String sourceDir, String origin, Map<String, String> sectionPages) {
        String[] lines = markdown.split("\n", -1);
        String fence = null;
        for (int index = 0; index < lines.length; index++) {
            String trimmed = lines[index].strip();
            if (fence != null) {
                if (closesFence(trimmed, fence)) {
                    fence = null;
                }
                continue;
            }
            String candidate = lines[index].stripLeading();
            Matcher opener = FENCE_OPENER.matcher(candidate);
            if (opensFence(candidate, opener)) {
                fence = opener.group();
            } else {
                lines[index] = rewriteLine(lines[index], sourceDir, origin, sectionPages);
            }
        }
        return String.join("\n", lines);
    }

    private static boolean opensFence(String line, Matcher opener) {
        return opener.lookingAt() && (opener.group().charAt(0) != '`' || line.indexOf('`', opener.end()) < 0);
    }

    private static boolean closesFence(String trimmedLine, String fence) {
        return trimmedLine.length() >= fence.length() && trimmedLine.chars().allMatch(character -> character == fence.charAt(0));
    }

    private String rewriteLine(String line, String sourceDir, String origin, Map<String, String> sectionPages) {
        Matcher definition = DEFINITION.matcher(line);
        if (definition.matches()) {
            return definition.group(1) + resolve(definition.group(2), sourceDir, origin, sectionPages) + definition.group(3);
        }
        Matcher inline = INLINE_LINK.matcher(line);
        StringBuilder result = new StringBuilder();
        while (inline.find()) {
            String replacement = isInsideCodeSpan(line, inline.start())
                    ? inline.group()
                    : "](" + resolve(inline.group(1), sourceDir, origin, sectionPages) +(inline.group(2) == null ? "" : inline.group(2)) + ")";
            inline.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        inline.appendTail(result);
        return result.toString();
    }

    private static boolean isInsideCodeSpan(String line, int position) {
        Matcher run = BACKTICK_RUN.matcher(line);
        while (run.find() && run.start() < position) {
            int openerEnd = run.end();
            int closerStart = -1;
            int closerEnd = -1;
            Matcher candidate = BACKTICK_RUN.matcher(line);
            candidate.region(openerEnd, line.length());
            while (candidate.find()) {
                if (candidate.group().length() == run.group().length()) {
                    closerStart = candidate.start();
                    closerEnd = candidate.end();
                    break;
                }
            }
            if (closerStart < 0) {
                return false;
            }
            if (position < closerStart) {
                return true;
            }
            run.region(closerEnd, line.length());
        }
        return false;
    }

    private String resolve(String target, String sourceDir, String origin, Map<String, String> sectionPages) {
        if (target.startsWith("#") || SCHEME.matcher(target).matches()) {
            return target;
        }
        if (target.startsWith("/")) {
            throw new StagingException(origin + ": root-relative link would escape the site base URL: " + target);
        }
        int hash = target.indexOf('#');
        String path = hash < 0 ? target : target.substring(0, hash);
        String fragment = hash < 0 ? "" : target.substring(hash);
        String sectionPage = sectionPages.get(path);
        if (sectionPage != null) {
            return baseUrl + sectionPage + fragment;
        }
        String repoPath = Path.of(sourceDir).resolve(path).normalize().toString().replace('\\', '/');
        if (repoPath.startsWith("..")) {
            throw new StagingException(origin + ": link leaves the repository: " + target);
        }
        PageMapping mapping = mappings.find(repoPath);
        if (mapping == null) {
            throw new StagingException(origin + ": link target is not listed in pages.tsv: " + target + " (" + repoPath + ")");
        }
        if (mapping.isExcluded()) {
            return repoBlobUrl + repoPath + fragment;
        }
        return baseUrl + (mapping.isPage() ? mapping.pageUrlPath() : mapping.output()) + fragment;
    }
}
