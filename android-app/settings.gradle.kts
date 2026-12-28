pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS); repositories { google(); mavenCentral() } }
rootProject.name = "VentasGyg"
// Keep the offline reader independent of the store app and its Firebase configuration.
if (providers.gradleProperty("soloLector").orNull == "true") include(":lector") else include(":app")
