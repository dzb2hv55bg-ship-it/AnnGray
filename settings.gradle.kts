pluginManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://nexus-external.vkteam.ru/repository/maven/") }
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://nexus-external.vkteam.ru/repository/maven/") }
        maven { url = uri("https://nexus-external.rustore.ru/repository/maven-rustore-exposed") }
    }
}
rootProject.name = "MOMENTO"
include(":app")
