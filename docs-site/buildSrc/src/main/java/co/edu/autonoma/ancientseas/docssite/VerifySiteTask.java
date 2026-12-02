package co.edu.autonoma.ancientseas.docssite;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import org.gradle.api.DefaultTask;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Classpath;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputDirectory;
import org.gradle.api.tasks.InputFile;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;

public abstract class VerifySiteTask extends DefaultTask {

    @InputDirectory
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract DirectoryProperty getSiteDirectory();

    @InputDirectory
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract DirectoryProperty getStagedSource();

    @Classpath
    public abstract ConfigurableFileCollection getOrchidRuntime();

    @Input
    public abstract Property<String> getThemeName();

    @InputFile
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract RegularFileProperty getExternalAssetChecksums();

    @TaskAction
    void verify() throws IOException {
        List<String> pinLines =
                Files.readAllLines(getExternalAssetChecksums().get().getAsFile().toPath(), StandardCharsets.UTF_8);
        List<String> problems = SiteOriginAudit.audit(
                getSiteDirectory().get().getAsFile().toPath(),
                getStagedSource().get().getAsFile().toPath(),
                getOrchidRuntime().getFiles().stream().map(File::toPath).toList(),
                getThemeName().get(),
                SiteOriginAudit.parsePins(pinLines));
        if (!problems.isEmpty()) {
            throw new StagingException("Site verification failed:\n  " + String.join("\n  ", problems));
        }
    }
}
