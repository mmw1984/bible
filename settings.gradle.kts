pluginManagement {
    resolutionStrategy {
        eachPlugin {
            // Resolve implementation artifacts directly where possible. Plugin-marker
            // lookups are tiny extra Central/Portal requests, and Central 429s surface
            // locally as a bogus "plugin was not found" failure.
            when (requested.id.id) {
                "com.google.devtools.ksp" ->
                    useModule("com.google.devtools.ksp:symbol-processing-gradle-plugin:${requested.version}")
                "com.google.protobuf" ->
                    useModule("com.google.protobuf:protobuf-gradle-plugin:${requested.version}")
                "app.cash.paparazzi" ->
                    useModule("app.cash.paparazzi:paparazzi-gradle-plugin:${requested.version}")
                "io.gitlab.arturbosch.detekt" ->
                    useModule("io.gitlab.arturbosch.detekt:detekt-gradle-plugin:${requested.version}")
                "com.google.dagger.hilt.android" ->
                    useModule("com.google.dagger:hilt-android-gradle-plugin:${requested.version}")
            }
        }
    }
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        // The GCS mirror is a complete Central mirror without Central's intermittent
        // 429s; the Plugin Portal remains for the few plugin-only artifacts (ktlint).
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    // Modules must never declare their own repositories; the catalog is the single source.
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
    }
}

rootProject.name = "bible-native"

// Dependency direction: app -> feature/* -> core/*. Features never depend on each other.
include(":app")

include(":core:common")
include(":core:database")
include(":core:datastore")
include(":core:datastore-proto")
include(":core:design-system")
include(":core:legacy-migration")
include(":core:model")
include(":core:navigation")
include(":core:network")

include(":feature:aichat")
include(":feature:devotion")
include(":feature:library")
include(":feature:navigation")
include(":feature:reader")
include(":feature:search")
include(":feature:settings")
