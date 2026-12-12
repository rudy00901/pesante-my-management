pluginManagement {
    repositories {
        // KSP 플러그인은 google()이 아니라 Maven Central에서 찾게
        google {
            content {
                excludeGroupByRegex("com\\.google\\.devtools.*")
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
rootProject.name = "PesanteTraining"
include(":app")
