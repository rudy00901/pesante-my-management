pluginManagement {
    repositories {
        google()
        // Maven Central이 CI에서 429(요청 너무 많음)로 막힐 때가 있어 구글의 Maven Central 미러를 먼저 씀
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Maven Central이 CI에서 429(요청 너무 많음)로 막힐 때가 있어 구글의 Maven Central 미러를 먼저 씀
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
    }
}
rootProject.name = "PesanteTraining"
include(":app")
