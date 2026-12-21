pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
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

rootProject.name = "Dial"
include(":app")

// Aperture-style guideline: use Maven Glasmio modules. Only icons is substituted from local
// source so we can extend SfSymbol enum for missing tab icons; assets are copied locally.
includeBuild("../Glasmio") {
    dependencySubstitution {
        substitute(module("io.github.neoruaa.glasmio:glasmio-icons")).using(project(":glasmio-icons"))
    }
}
