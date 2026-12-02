package co.edu.autonoma.ancientseas.docssite;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import javax.inject.Inject;
import org.gradle.api.DefaultTask;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.FileSystemOperations;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputDirectory;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;

public abstract class StabilizeSiteTask extends DefaultTask {

    private static final Set<String> TEXT_EXTENSIONS = Set.of("html", "json", "xml", "css", "js", "txt", "svg", "peb");

    @InputDirectory
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract DirectoryProperty getOrchidOutput();

    @Input
    public abstract Property<String> getThemeName();

    @OutputDirectory
    public abstract DirectoryProperty getSiteDirectory();

    @Inject
    protected abstract FileSystemOperations getFileSystem();

    @TaskAction
    void stabilize() throws IOException {
        Path source = getOrchidOutput().get().getAsFile().toPath();
        Path target = getSiteDirectory().get().getAsFile().toPath();
        getFileSystem().delete(spec -> spec.delete(target));
        String theme = getThemeName().get();
        String hash = themeHash(source.resolve(theme));
        String unstable = "/" + theme + "/" + hash + "/";
        String stable = "/" + theme + "/";
        List<Path> files;
        try (Stream<Path> walk = Files.walk(source)) {
            files = walk.filter(Files::isRegularFile).toList();
        }
        for (Path file : files) {
            Path destination = target.resolve(source.relativize(file).toString().replace(unstable.substring(1), stable.substring(1)));
            Files.createDirectories(destination.getParent());
            if (isText(file)) {
                String content = Files.readString(file, StandardCharsets.UTF_8).replace(unstable, stable);
                if (content.contains("/" + theme + "/" + hash)) {
                    throw new StagingException("Theme hash " + hash + " is referenced in an unexpected form in " + source.relativize(file));
                }
                Files.writeString(destination, content, StandardCharsets.UTF_8);
            } else {
                Files.copy(file, destination);
            }
        }
    }

    private static String themeHash(Path themeRoot) throws IOException {
        try (Stream<Path> children = Files.list(themeRoot)) {
            List<Path> directories = children.filter(Files::isDirectory).toList();
            if (directories.size() != 1) {
                throw new StagingException("Expected exactly one hashed directory under " + themeRoot + " but found " + directories);
            }
            return directories.get(0).getFileName().toString();
        }
    }

    private static boolean isText(Path file) {
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot >= 0 && TEXT_EXTENSIONS.contains(name.substring(dot + 1));
    }
}
