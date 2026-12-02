import co.edu.autonoma.ancientseas.docssite.StabilizeSiteTask
import co.edu.autonoma.ancientseas.docssite.StageOrchidSourceTask
import co.edu.autonoma.ancientseas.docssite.VerifySiteTask
import java.net.URI

plugins {
    `java-base`
}

val orchidVersion = "0.21.1"
val orchidTheme = "Copper"
val siteBaseUrl = providers.gradleProperty("siteBaseUrl").orElse("https://juans-castellanosr.github.io/validation-of-oop/docs/")
val blobUrl = providers.gradleProperty("siteRepositoryBlobUrl")
    .orElse("https://github.com/juans-castellanosr/validation-of-oop/blob/main/")

val orchidRuntime = configurations.create("orchidRuntime") {
    isCanBeConsumed = false
    isCanBeResolved = true
}

dependencies {
    listOf("OrchidCore", "OrchidWiki", "OrchidPages", "OrchidCopper", "OrchidSearch", "OrchidSyntaxHighlighter")
        .forEach { orchidRuntime("com.github.orchidhq.Orchid:$it:$orchidVersion") }
}

val stagedDir = layout.buildDirectory.dir("orchid-src")
val rawOutputDir = layout.buildDirectory.dir("orchid-out")
val siteDir = layout.buildDirectory.dir("site")
val repositoryRoot = layout.projectDirectory.dir("..")

val siteStage = tasks.register<StageOrchidSourceTask>("siteStage") {
    group = "documentation"
    description = "Assembles Orchid's source tree from docs-site/src/orchid plus the repository README.md and docs/."
    readme = repositoryRoot.file("README.md")
    docsDirectory = repositoryRoot.dir("docs")
    orchidSource = layout.projectDirectory.dir("src/orchid")
    pagesTsv = layout.projectDirectory.file("pages.tsv")
    baseUrl = siteBaseUrl
    repositoryBlobUrl = blobUrl
    outputDirectory = stagedDir
}

val orchidBuild = tasks.register<JavaExec>("orchidBuild") {
    group = "documentation"
    description = "Runs Orchid on the staged source tree."
    classpath = orchidRuntime
    mainClass = "com.eden.orchid.Orchid"
    javaLauncher = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(17) }
    inputs.dir(siteStage.flatMap { it.outputDirectory })
    outputs.dir(rawOutputDir)
    val tmpDir = layout.buildDirectory.dir("orchid-tmp")
    // Guice 4.2.3 (cglib) calls ClassLoader.defineClass reflectively, which JDK 17 forbids unless java.lang is opened.
    jvmArgs("--add-opens=java.base/java.lang=ALL-UNNAMED")
    systemProperty("java.io.tmpdir", tmpDir.get().asFile.absolutePath)
    doFirst {
        delete(rawOutputDir)
        tmpDir.get().asFile.mkdirs()
        providers.environmentVariable("HTTPS_PROXY").orNull?.takeIf { it.isNotBlank() }?.let { proxy ->
            val uri = URI(proxy)
            if (uri.userInfo != null) {
                logger.warn("HTTPS_PROXY carries credentials, which Orchid's HTTP client cannot send; use a relay without them.")
            }
            listOf("http", "https").forEach { scheme ->
                systemProperty("$scheme.proxyHost", uri.host)
                systemProperty("$scheme.proxyPort", if (uri.port > 0) uri.port else 80)
            }
        }
    }
    // Orchid exits 0 after a failed download and leaves an empty file, so this check is the only failure signal.
    doLast {
        val empty = fileTree(rawOutputDir).filter { it.length() == 0L }.files
        if (empty.isNotEmpty()) {
            throw GradleException("Orchid wrote empty files (failed downloads?): " +
                empty.map { it.relativeTo(rawOutputDir.get().asFile) }.sorted())
        }
    }
    argumentProviders.add(CommandLineArgumentProvider {
        listOf(
            "--task", "build",
            "--src", stagedDir.get().asFile.absolutePath,
            "--dest", rawOutputDir.get().asFile.absolutePath,
            "--baseUrl", siteBaseUrl.get(),
            "--theme", orchidTheme,
            "--environment", "prod",
        )
    })
}

val stabilizeSite = tasks.register<StabilizeSiteTask>("stabilizeSite") {
    group = "documentation"
    description = "Copies Orchid's output to build/site with the run-dependent theme directory name removed."
    orchidOutput = rawOutputDir
    themeName = orchidTheme
    siteDirectory = siteDir
    dependsOn(orchidBuild)
}

val verifySite = tasks.register<VerifySiteTask>("verifySite") {
    group = "documentation"
    description = "Rejects empty files and files of unknown origin, and checks the build-time downloads against verify/external-assets.sha256."
    siteDirectory = stabilizeSite.flatMap { it.siteDirectory }
    stagedSource = siteStage.flatMap { it.outputDirectory }
    orchidRuntime.from(configurations.getByName("orchidRuntime").filter { it.name.startsWith("Orchid") })
    themeName = orchidTheme
    externalAssetChecksums = layout.projectDirectory.file("verify/external-assets.sha256")
}

tasks.register("siteBuild") {
    group = "documentation"
    description = "Builds the complete documentation site into build/site."
    dependsOn(verifySite)
}
