# Pixscape TeaVM Gradle Plugin

This Gradle plugin loads the Artemis discovery rules shipped in the Pixscape Web JAR. The rules discover game types from bytecode and configure TeaVM before JavaScript and WasmGC compilation. The plugin does nothing in projects without gdx-teavm.

**For local development and release instructions, see [RELEASE.md](RELEASE.md).** The examples use the proposed public coordinates. Until publication, use the [local file repository](RELEASE.md) for plugin resolution.

## Add it to a game

The reference setup uses Java 21, Gradle 9.9.4, Pixscape Runtime 0.5.0, gdx-teavm 1.7.1 and TeaVM 0.17.1. In LiftOff choose Java 21 and TeaVM explicitly. Enable **REQUIRE GL30** for LWJGL3. If the generated root build already applies the plugin, skip the plugin declaration below.

In `settings.gradle`, make the plugin marker and game repositories available before project plugins run.

~~~groovy
pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        mavenCentral()
        maven {
            url = uri('https://jitpack.io')
            content {
                includeModule('com.github.tommyettinger', 'textratypist')
                includeModule('com.github.tommyettinger', 'regexodus')
            }
        }
    }
}
~~~

Set `pixscapeRuntimeVersion=0.5.0` in `gradle.properties`. Keep `games.pixscape:pixscape-runtime:$pixscapeRuntimeVersion` in `core`. In the Web module, keep your game launcher and targets and add the following declarations.

~~~groovy
plugins {
    id 'java'
    id 'com.github.xpenatan.gdx-teavm' version '1.7.1'
    id 'games.pixscape.teavm' version '0.1.0'
}

dependencies {
    implementation project(':core')
    implementation 'com.github.xpenatan.gdx-teavm:backend-web:1.7.1'
    implementation "games.pixscape:pixscape-runtime-teavm:$pixscapeRuntimeVersion"
}

gdxTeaVM {
    assets.from(rootProject.files('assets'))
    classpathAssets('shaders')
    // Keep webDefaults, your main class and named targets here.
}
~~~

Both plugin orders work in the `plugins` block. Apply them before configuring targets. Remove any manual application of `gradle/pixscape-teavm.gradle`. Use trusted repositories because the convention runs at configuration time. Its release number is independent of the plugin version.

The plugin configures in-process compilation on Windows and excludes native Box2D and `gwt-user` on the Web. The game supplies the backend, dependencies, assets, shaders and launcher. Check that `:teavm:discoverArtemis` runs before the first Web compilation. Its reports are under `teavm/build/discovery`.

## Build

Run `.\gradlew.bat build validatePlugins` on Windows or `./gradlew build validatePlugins` on Unix with JDK 21. Functional tests use Gradle TestKit and download the reference backend and game libraries. Ordinary builds need no signing key.

See [release instructions](RELEASE.md) and [Apache License 2.0](LICENSE).
