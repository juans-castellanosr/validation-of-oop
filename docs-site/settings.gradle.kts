dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        exclusiveContent {
            forRepository { maven("https://jitpack.io") }
            filter { includeGroup("com.github.orchidhq.Orchid") }
        }
        mavenCentral { content { excludeGroup("com.eden") } }
    }
}

rootProject.name = "orchid-site"

includeBuild("eden-libs") {
    dependencySubstitution {
        substitute(module("com.eden:Clog")).using(project(":clog"))
        substitute(module("com.eden:Clog4j")).using(project(":clog4j"))
        substitute(module("com.eden:Common")).using(project(":common"))
        substitute(module("com.eden:krow")).using(project(":krow"))
    }
}
