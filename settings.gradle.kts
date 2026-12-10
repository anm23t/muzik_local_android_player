pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "muzzzlo"

include(
    ":app",
    ":core:model",
    ":core:database",
    ":core:library",
    ":core:playback",
    ":core:tags",
    ":core:stats",
    ":core:network",
    ":core:designsystem",
    ":feature:library",
    ":feature:player",
    ":feature:playlists",
    ":feature:settings",
    ":feature:stats",
    ":feature:tag-editor",
)
