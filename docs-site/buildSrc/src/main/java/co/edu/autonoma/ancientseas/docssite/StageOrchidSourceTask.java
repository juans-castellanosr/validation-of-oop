package co.edu.autonoma.ancientseas.docssite;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import javax.inject.Inject;
import org.gradle.api.DefaultTask;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.FileSystemOperations;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputDirectory;
import org.gradle.api.tasks.InputFile;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;

@CacheableTask
public abstract class StageOrchidSourceTask extends DefaultTask {

    @InputFile
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract RegularFileProperty getReadme();

    @InputDirectory
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract DirectoryProperty getDocsDirectory();

    @InputDirectory
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract DirectoryProperty getOrchidSource();

    @InputFile
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract RegularFileProperty getPagesTsv();

    @Input
    public abstract Property<String> getBaseUrl();

    @Input
    public abstract Property<String> getRepositoryBlobUrl();

    @OutputDirectory
    public abstract DirectoryProperty getOutputDirectory();

    @Inject
    protected abstract FileSystemOperations getFileSystem();

    @TaskAction
    void stage() throws IOException {
        Path output = getOutputDirectory().get().getAsFile().toPath();
        getFileSystem().delete(spec -> spec.delete(output));
        Path repoRoot = getReadme().get().getAsFile().toPath().getParent();
        new SiteStager(
                        repoRoot,
                        getOrchidSource().get().getAsFile().toPath(),
                        getPagesTsv().get().getAsFile().toPath(),
                        withTrailingSlash(getBaseUrl().get()),
                        withTrailingSlash(getRepositoryBlobUrl().get()))
                .stage(output);
    }

    private static String withTrailingSlash(String url) {
        URI uri = URI.create(url);
        if (!"https".equals(uri.getScheme()) && !"http".equals(uri.getScheme())) {
            throw new StagingException("Expected an absolute http(s) URL but got: " + url);
        }
        return url.endsWith("/") ? url : url + "/";
    }
}
