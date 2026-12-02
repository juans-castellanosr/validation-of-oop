package co.edu.autonoma.ancientseas.docssite;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class PageMappings {

    private final Map<String, PageMapping> bySource;

    private PageMappings(Map<String, PageMapping> bySource) {
        this.bySource = bySource;
    }

    static PageMappings read(Path tsv) throws IOException {
        Map<String, PageMapping> bySource = new LinkedHashMap<>();
        Set<String> outputs = new HashSet<>();
        List<String> lines = Files.readAllLines(tsv, StandardCharsets.UTF_8);
        for (int index = 0; index < lines.size(); index++) {
            String line = lines.get(index);
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            String where = tsv.getFileName() + ":" + (index + 1);
            String[] columns = line.split("\t", -1);
            if (columns.length != 3 || columns[0].isBlank() || columns[1].isBlank() || columns[2].isBlank()) {
                throw new StagingException(where + ": expected 'source<TAB>output<TAB>title'");
            }
            PageMapping mapping = new PageMapping(columns[0], columns[1], columns[2]);
            if (mapping.source().startsWith("/") || mapping.source().contains("..") || mapping.source().contains("\\")) {
                throw new StagingException(where + ": source must be a repository-relative path: " + mapping.source());
            }
            if (bySource.put(mapping.source(), mapping) != null) {
                throw new StagingException(where + ": duplicate source " + mapping.source());
            }
            if (!mapping.isExcluded() && !outputs.add(mapping.output())) {
                throw new StagingException(where + ": duplicate output " + mapping.output());
            }
        }
        return new PageMappings(bySource);
    }

    PageMapping find(String source) {
        return bySource.get(source);
    }

    List<PageMapping> all() {
        return new ArrayList<>(bySource.values());
    }
}
