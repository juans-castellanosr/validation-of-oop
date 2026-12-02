import java.net.URI
import java.security.MessageDigest
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension

plugins {
    id("org.jetbrains.kotlin.jvm") version "2.4.21" apply false
}

@CacheableTask
abstract class FetchSourceArchive : DefaultTask() {
    @get:Input abstract val url: Property<String>
    @get:Input abstract val sha256: Property<String>
    @get:OutputDirectory abstract val sourceDir: DirectoryProperty
    @get:Inject abstract val fileSystem: FileSystemOperations
    @get:Inject abstract val archives: ArchiveOperations

    @TaskAction
    fun fetch() {
        val archive = temporaryDir.resolve("source.tar.gz")
        val connection = URI(url.get()).toURL().openConnection().apply {
            connectTimeout = 30_000
            readTimeout = 60_000
        }
        val digest = MessageDigest.getInstance("SHA-256")
        connection.getInputStream().use { input ->
            archive.outputStream().use { output ->
                val buffer = ByteArray(8192)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                    output.write(buffer, 0, read)
                }
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        if (actual != sha256.get().lowercase()) {
            archive.delete()
            throw GradleException("SHA-256 mismatch for ${url.get()}: expected ${sha256.get()} but got $actual")
        }
        fileSystem.sync {
            from(archives.tarTree(archives.gzip(archive)))
            into(sourceDir)
            includeEmptyDirs = false
            eachFile { relativePath = RelativePath(true, *relativePath.segments.drop(1).toTypedArray()) }
        }
    }
}

class Upstream(val url: String, val sha256: String)
class Library(val upstream: String, val sourceRoot: String)

val upstreams = mapOf(
    "common" to Upstream(
        "https://github.com/copper-leaf/common/archive/9c36d8414e82f0d4a9ec7d649f1ea3bbbf1cba31.tar.gz",
        "15c36525807f45c7d2d3ff573494126409b0d3d8591b5d3e4daef2f720e7ed98",
    ),
    "clog" to Upstream(
        "https://github.com/JavaEden/Clog/archive/44699710f0611b57e1572464daab4876fc0644c7.tar.gz",
        "89997c2a3eeb3d081260248631c005740090d062b3485658cabb0614fd1f4188",
    ),
    "krow" to Upstream(
        "https://github.com/copper-leaf/krow/archive/6fcd84f6e99e284f724ec97fcd6fcfa4da43dede.tar.gz",
        "80633d41a160468779c258d42b1efabdf39d43d405e42ce230b28c16229b01b6",
    ),
)

val libraries = mapOf(
    "clog" to Library("clog", "Clog/src/main/java"),
    "clog4j" to Library("clog", "Clog4j/src/main/java"),
    "common" to Library("common", "Common/src/main/java"),
    "krow" to Library("krow", "krow/src/main/kotlin"),
)

val fetchTasks = upstreams.mapValues { (name, upstream) ->
    tasks.register<FetchSourceArchive>("fetch-$name") {
        url = upstream.url
        sha256 = upstream.sha256
        sourceDir = layout.buildDirectory.dir("upstream/$name")
    }
}

subprojects {
    group = "com.eden"
    val library = libraries.getValue(name)
    val fetch = fetchTasks.getValue(library.upstream)
    val sourceRoot = fetch.flatMap { it.sourceDir.dir(library.sourceRoot) }

    if (name == "krow") {
        apply(plugin = "org.jetbrains.kotlin.jvm")
        extensions.configure<KotlinJvmProjectExtension> {
            jvmToolchain(17)
            sourceSets.named("main") { kotlin.srcDir(sourceRoot) }
            compilerOptions { jvmTarget = JvmTarget.JVM_1_8 }
        }
    } else {
        apply(plugin = "java-library")
        extensions.configure<JavaPluginExtension> {
            toolchain { languageVersion = JavaLanguageVersion.of(17) }
            sourceSets.named("main") { java.srcDir(sourceRoot) }
        }
    }
    tasks.withType<JavaCompile>().configureEach {
        options.release = 8
        options.encoding = "UTF-8"
        dependsOn(fetch)
    }
}
