package co.edu.autonoma.ancientseas.docssite;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

record PageMapping(String source, String output, String title) {

    static final String EXCLUDED = "EXCLUDED";
    static final String ASSET_TITLE = "-";

    private static final Pattern PAGE_OUTPUT = Pattern.compile("wiki/([a-z0-9-]+)/([a-z0-9-]+)/index\\.html");

    boolean isExcluded() {
        return EXCLUDED.equals(output);
    }

    boolean isAsset() {
        return !isExcluded() && ASSET_TITLE.equals(title);
    }

    boolean isPage() {
        return !isExcluded() && !isAsset();
    }

    Matcher pageOutput() {
        Matcher matcher = PAGE_OUTPUT.matcher(output);
        if (!matcher.matches()) {
            throw new StagingException(
                    "Page output of '" + source + "' must look like wiki/<section>/<slug>/index.html: " + output);
        }
        return matcher;
    }

    String pageUrlPath() {
        return output.substring(0, output.length() - "/index.html".length());
    }
}
