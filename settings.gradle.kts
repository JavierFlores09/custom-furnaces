pluginManagement {
  repositories {
    maven {
      url = uri("https://maven.pkg.github.com/JavierFlores09/zip-bundler")
      credentials {
        username = providers.gradleProperty("githubPackagesUsername").orNull
        password = providers.gradleProperty("githubPackagesToken").orNull
      }
    }
    gradlePluginPortal()
    maven("https://repo.papermc.io/repository/maven-public/")
  }
}

plugins {
  id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "custom-furnaces"
