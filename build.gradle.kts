import io.papermc.paperweight.userdev.ReobfArtifactConfiguration
import xyz.jpenilla.resourcefactory.bukkit.Permission

plugins {
  java
  id("com.gradleup.shadow") version "9.3.1"
  id("me.javierflores.zipbundler.resource-pack-convention") version "0.1.0"
  id("io.papermc.paperweight.userdev") version "2.0.0-beta.21"
  id("xyz.jpenilla.run-paper") version "3.0.2"
  id("xyz.jpenilla.resource-factory-paper-convention") version "1.3.1"
}

group = "me.javierflores"
version = "1.0.0-SNAPSHOT"
description = "Custom furnaces, or well just a macerator right now"

repositories {
  mavenCentral()
  maven {
    url = uri("https://maven.pkg.github.com/JavierFlores09/zip-bundler")
    credentials {
      username = providers.gradleProperty("githubPackagesUsername").orNull
      password = providers.gradleProperty("githubPackagesToken").orNull
    }
  }
}

dependencies {
  paperweight.paperDevBundle("26.2.build.+")
  implementation("de.bsommerfeld.jshepherd:core:4.1.0")
  implementation("de.bsommerfeld.jshepherd:toml:4.1.0") {
    isTransitive = false
  }
  implementation("me.javierflores:zipbundler-runtime:0.1.0")
}

java {
  toolchain.languageVersion = JavaLanguageVersion.of(25)
}

paperPluginYaml {
  main = "me.javierflores.customfurnaces.CustomFurnacesPlugin"
  bootstrapper = "me.javierflores.customfurnaces.CustomFurnacesBootstrap"
  apiVersion = "26.2"
  authors.add("JavierFlores09")
  permissions.register("customfurnaces.command.reload") {
    description = "Allows reloading the Custom Furnaces configuration"
    default = Permission.Default.OP
  }
}

tasks.shadowJar {
  archiveClassifier = ""
  mergeServiceFiles()
  relocate("de.bsommerfeld.jshepherd", "me.javierflores.customfurnaces.libs.jshepherd")
}

tasks.jar {
  enabled = false
  dependsOn(tasks.shadowJar)
}

tasks.runServer {
  minecraftVersion("26.2")
}
