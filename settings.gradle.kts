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

        // ✅ Mapbox Maven repository
        maven {
            url = uri("https://api.mapbox.com/downloads/v2/releases/maven")
            authentication {
                create<BasicAuthentication>("basic")
            }
            credentials {
                username = "mapbox"
                password = "sk.eyJ1Ijoic2FmZXN0YXJyMjQiLCJhIjoiY20yanoweWN4MGM5azJqcjB4MXB0MHlkbiJ9.hnY2w0LDzF247pXu5qckHQ"
            }
        }

        maven {
            url = uri("https://jitpack.io")
        }
    }
}

rootProject.name = "SafeStarr"
include(":app")


