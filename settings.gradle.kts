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

rootProject.name = "AndleOS"

include(":app")
include(":core:common")
include(":core:designsystem")
include(":core:data")
include(":platform:android")
include(":feature:home")
include(":feature:applibrary")
include(":feature:settings")
include(":feature:widgets")
include(":feature:notifications")
include(":feature:sidedock")
include(":feature:setup")
