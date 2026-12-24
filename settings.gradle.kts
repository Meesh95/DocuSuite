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

rootProject.name = "DocumentUtility"

include(":app")

// Core modules
include(":core:common")
include(":core:error")
include(":core:security")
include(":core:file")
include(":core:design")

// Clean Architecture layers
include(":domain")
include(":data")

// Conversion engine modules
include(":conversion:core")
include(":conversion:image")
include(":conversion:pdf")
include(":conversion:text")
include(":conversion:office")
include(":conversion:archive")

// Feature UI modules
include(":feature:home")
include(":feature:tools")
include(":feature:files")
include(":feature:settings")
include(":feature:pdf")
include(":feature:image")
include(":feature:document")
include(":feature:scanner")
include(":feature:utilities")
