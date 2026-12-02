pluginManagement {
    repositories { gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories { mavenCentral() }
}
rootProject.name = "eden-libs"
include("clog", "clog4j", "common", "krow")
