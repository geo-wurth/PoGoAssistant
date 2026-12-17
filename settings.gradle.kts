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

rootProject.name = "AndroidAssistant"

// Módulos da arquitetura
include(":core-api")
include(":core-runtime")
include(":app")
include(":plugins:plugin-pokemongo")
